package com.nivak.player.data.scrobbling

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.min
import kotlin.math.pow

private val PRIMARY_ARTIST_SEPARATOR = Regex("""\s*,\s*|\s+&\s+|\s+＆\s+""")

/**
 * Returns the primary credited artist when separating featured/joint artists,
 * while preserving names without separators such as "AC/DC".
 */
internal fun String.primaryArtist(): String =
    split(PRIMARY_ARTIST_SEPARATOR, limit = 2).first().trim().ifBlank { this }

enum class ScrobbleProvider {
    LASTFM
}

data class PendingScrobble(
    val provider: ScrobbleProvider,
    val account: String,
    val artist: String,
    val track: String,
    val album: String? = null,
    val durationSeconds: Int? = null,
    val timestampSeconds: Long = 0L,
    val attempts: Int = 0,
    val nextAttemptAtMs: Long = 0L,
    val lastError: String? = null
) {
    val key: String
        get() = listOf(provider.name, account, artist, track, timestampSeconds.toString())
            .joinToString("\u0000")

    fun toJson(): JSONObject = JSONObject().apply {
        put("provider", provider.name)
        put("account", account)
        put("artist", artist)
        put("track", track)
        album?.let { put("album", it) }
        durationSeconds?.let { put("durationSeconds", it) }
        put("timestampSeconds", timestampSeconds)
        put("attempts", attempts)
        put("nextAttemptAtMs", nextAttemptAtMs)
        lastError?.let { put("lastError", it) }
    }

    companion object {
        fun fromJson(obj: JSONObject): PendingScrobble? {
            val provName = obj.optString("provider", "")
            val prov = runCatching { ScrobbleProvider.valueOf(provName) }.getOrNull() ?: return null
            val account = obj.optString("account", "")
            val artist = obj.optString("artist", "")
            val track = obj.optString("track", "")
            if (account.isBlank() || artist.isBlank() || track.isBlank()) return null
            return PendingScrobble(
                provider = prov,
                account = account,
                artist = artist,
                track = track,
                album = obj.optString("album", "").takeIf { it.isNotBlank() },
                durationSeconds = if (obj.has("durationSeconds")) obj.optInt("durationSeconds") else null,
                timestampSeconds = obj.optLong("timestampSeconds", 0L),
                attempts = obj.optInt("attempts", 0),
                nextAttemptAtMs = obj.optLong("nextAttemptAtMs", 0L),
                lastError = obj.optString("lastError", "").takeIf { it.isNotBlank() }
            )
        }
    }
}

sealed interface ScrobbleDelivery {
    data object Sent : ScrobbleDelivery
    data class Transient(val reason: String, val retryAfterMs: Long? = null) : ScrobbleDelivery
    data class Permanent(val reason: String) : ScrobbleDelivery
}

interface ScrobbleStore {
    fun read(): String?
    fun write(text: String)
}

data class DrainResult(
    val sent: Int,
    val dropped: Int,
    val retrying: Int,
    val remaining: Int
)

/**
 * Bounded, durable disk outbox for scrobble submissions with deduplication and exponential backoff.
 */
class ScrobbleOutbox(
    private val store: ScrobbleStore,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val capacity: Int = DEFAULT_CAPACITY,
    private val baseBackoffMs: Long = DEFAULT_BASE_BACKOFF_MS,
    private val maxBackoffMs: Long = DEFAULT_MAX_BACKOFF_MS,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val jitter: (Long) -> Long = { spread ->
        if (spread <= 0L) 0L else (0L..spread).random()
    }
) {
    private val lock = Any()
    private var loaded = false
    private var events = mutableListOf<PendingScrobble>()

    fun enqueue(event: PendingScrobble): Boolean {
        if (event.account.isBlank() || event.artist.isBlank() || event.track.isBlank()) return false
        synchronized(lock) {
            loadLocked()
            val idx = events.indexOfFirst { it.key == event.key }
            if (idx >= 0) {
                events[idx] = event
            } else {
                events.add(event)
                trimLocked()
            }
            persistLocked()
        }
        return true
    }

    suspend fun drain(
        accounts: Set<String>,
        deliver: suspend (PendingScrobble) -> ScrobbleDelivery
    ): DrainResult {
        if (accounts.isEmpty()) return DrainResult(0, 0, 0, pendingCount())
        val due = synchronized(lock) {
            loadLocked()
            val now = nowMs()
            events.filter { it.account in accounts && it.nextAttemptAtMs <= now }
        }
        if (due.isEmpty()) return DrainResult(0, 0, 0, pendingCount())

        var sent = 0
        var dropped = 0
        var retrying = 0

        for (item in due) {
            val outcome = try {
                deliver(item)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ScrobbleDelivery.Transient(t.message ?: t::class.java.simpleName)
            }

            synchronized(lock) {
                loadLocked()
                val idx = events.indexOfFirst { it.key == item.key }
                if (idx >= 0) {
                    when (outcome) {
                        is ScrobbleDelivery.Sent -> {
                            events.removeAt(idx)
                            sent++
                        }
                        is ScrobbleDelivery.Permanent -> {
                            events.removeAt(idx)
                            dropped++
                        }
                        is ScrobbleDelivery.Transient -> {
                            val nextAttempt = item.attempts + 1
                            if (nextAttempt >= maxAttempts) {
                                events.removeAt(idx)
                                dropped++
                            } else {
                                val waitMs = backoffMs(nextAttempt, outcome.retryAfterMs)
                                events[idx] = events[idx].copy(
                                    attempts = nextAttempt,
                                    nextAttemptAtMs = nowMs() + waitMs,
                                    lastError = outcome.reason
                                )
                                retrying++
                            }
                        }
                    }
                    persistLocked()
                }
            }
        }
        return DrainResult(sent = sent, dropped = dropped, retrying = retrying, remaining = pendingCount())
    }

    fun pendingCount(): Int = synchronized(lock) {
        loadLocked()
        events.size
    }

    fun retainAccounts(activeAccounts: Set<String>): Int =
        removeWhere { it.account !in activeAccounts }

    fun clearProvider(provider: ScrobbleProvider): Int =
        removeWhere { it.provider == provider }

    internal fun backoffMs(attempt: Int, retryAfterMs: Long? = null): Long {
        if (retryAfterMs != null && retryAfterMs > 0L) return min(retryAfterMs, maxBackoffMs)
        val factor = 2.0.pow((attempt - 1).coerceAtLeast(0))
        val window = min(maxBackoffMs, (baseBackoffMs * factor).toLong())
        val spread = min(window / 5, MAX_JITTER_MS)
        return (window + jitter(spread)).coerceAtLeast(0L)
    }

    private fun removeWhere(predicate: (PendingScrobble) -> Boolean): Int = synchronized(lock) {
        loadLocked()
        val before = events.size
        events.removeAll(predicate)
        val removed = before - events.size
        if (removed > 0) persistLocked()
        removed
    }

    private fun trimLocked() {
        val limit = capacity.coerceAtLeast(1)
        if (events.size > limit) {
            events = events.takeLast(limit).toMutableList()
        }
    }

    private fun persistLocked() {
        val array = JSONArray()
        events.forEach { array.put(it.toJson()) }
        val payload = JSONObject().apply {
            put("version", FORMAT_VERSION)
            put("events", array)
        }
        runCatching { store.write(payload.toString()) }
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        val raw = runCatching { store.read() }.getOrNull() ?: return
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val array = root.optJSONArray("events") ?: return
        val unique = LinkedHashMap<String, PendingScrobble>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = PendingScrobble.fromJson(obj) ?: continue
            unique[parsed.key] = parsed
        }
        events = unique.values.toMutableList()
        trimLocked()
    }

    companion object {
        private const val FORMAT_VERSION = 1
        private const val DEFAULT_CAPACITY = 500
        private const val DEFAULT_BASE_BACKOFF_MS = 30_000L
        private const val DEFAULT_MAX_BACKOFF_MS = 6 * 60 * 60 * 1000L
        private const val DEFAULT_MAX_ATTEMPTS = 8
        private const val MAX_JITTER_MS = 60_000L
        private const val FINGERPRINT_BYTES = 8

        fun fingerprint(secret: String): String {
            if (secret.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8))
            return digest.take(FINGERPRINT_BYTES).joinToString("") {
                String.format(Locale.ROOT, "%02x", it)
            }
        }
    }
}
