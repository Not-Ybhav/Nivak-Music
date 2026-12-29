package com.nivak.player.data.ytmusic

import okhttp3.Dns
import okhttp3.Interceptor
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Prevents dual-stack IPv4/IPv6 address-family splits between YouTube's `/player`
 * request and `*.googlevideo.com` media fetches.
 *
 * Some mobile carriers (notably 5G/LTE dual-stack modems) route `youtube.com` over IPv6
 * and `googlevideo.com` over IPv4, causing HTTP 403 refusals on every stream URL while
 * unrelated HTTPS traffic (lyrics, canvas, metadata) continues to load normally.
 *
 * Normal dual-stack DNS is preserved by default. Only after a `googlevideo.com` refusal
 * does [beginIpv4Trial] temporarily pin YouTube domains to IPv4 for a retry. If IPv4
 * fails to connect, [connectGuard] immediately restores dual-stack routing.
 */
object YouTubeAddressFamilyGuard {
    private const val TRIAL_COOLDOWN_MS = 20 * 60 * 1000L

    private val ipv4Pinned = AtomicBoolean(false)
    private val trialInProgress = AtomicBoolean(false)
    private val lastFailedTrialAtMs = AtomicLong(0L)

    @Volatile
    private var onEvictConnections: () -> Unit = {}

    private val YOUTUBE_DOMAINS = listOf(
        "googlevideo.com",
        "youtube.com",
        "youtubei.googleapis.com",
        "youtube-nocookie.com"
    )

    fun installConnectionEvictor(evictor: () -> Unit) {
        onEvictConnections = evictor
    }

    fun isYouTubeHost(host: String): Boolean {
        val h = host.lowercase()
        return YOUTUBE_DOMAINS.any { h == it || h.endsWith(".$it") }
    }

    fun isIpv4Pinned(): Boolean = ipv4Pinned.get()

    val dns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            filterAddresses(hostname, Dns.SYSTEM.lookup(hostname))
    }

    internal fun filterAddresses(host: String, addresses: List<InetAddress>): List<InetAddress> {
        if (!isYouTubeHost(host) || !ipv4Pinned.get()) return addresses
        return addresses.filter { it is Inet4Address }.ifEmpty { addresses }
    }

    val connectGuard = Interceptor { chain ->
        try {
            chain.proceed(chain.request())
        } catch (e: ConnectException) {
            revertIfYouTubeHost(chain.request().url.host)
            throw e
        } catch (e: NoRouteToHostException) {
            revertIfYouTubeHost(chain.request().url.host)
            throw e
        }
    }

    /**
     * Begins a single IPv4-only retry if not already pinned and not in cooldown.
     * Returns `true` if the caller should retry the request over IPv4.
     */
    fun beginIpv4Trial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (ipv4Pinned.get()) return false
        val lastFail = lastFailedTrialAtMs.get()
        if (lastFail > 0L && nowMs - lastFail < TRIAL_COOLDOWN_MS) return false
        if (!trialInProgress.compareAndSet(false, true)) return false
        ipv4Pinned.set(true)
        onEvictConnections()
        return true
    }

    fun endIpv4Trial(succeeded: Boolean, nowMs: Long = System.currentTimeMillis()) {
        if (!trialInProgress.compareAndSet(true, false)) return
        if (!succeeded) {
            ipv4Pinned.set(false)
            lastFailedTrialAtMs.set(nowMs)
            onEvictConnections()
        }
    }

    private fun revertIfYouTubeHost(host: String) {
        if (!isYouTubeHost(host)) return
        if (ipv4Pinned.getAndSet(false)) {
            trialInProgress.set(false)
            lastFailedTrialAtMs.set(System.currentTimeMillis())
        }
    }

    internal fun resetForTest() {
        ipv4Pinned.set(false)
        trialInProgress.set(false)
        lastFailedTrialAtMs.set(0L)
        onEvictConnections = {}
    }
}
