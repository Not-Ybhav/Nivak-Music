package com.nivak.player.data.scrobbling

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.nivak.player.data.preferences.SettingsDataStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Durable scrobble outbox delivery manager backed by disk-persisted SharedPreferences
 * and Android's JobScheduler (survives process kill, Doze, and commute tunnels).
 */
@Singleton
class ScrobbleRetryManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lastFmClient: LastFmClient,
    private val credentialStore: LastFmCredentialStore,
    private val settingsDataStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outbox: ScrobbleOutbox by lazy {
        ScrobbleOutbox(SharedPreferencesStore(context.applicationContext))
    }

    fun lastFmAccount(usernameHint: String? = null): String {
        val uname = usernameHint?.trim().orEmpty()
        if (uname.isNotEmpty()) return "lastfm:$uname"
        val sk = credentialStore.readSessionKey().orEmpty()
        return if (sk.isBlank()) "" else "lastfm:${ScrobbleOutbox.fingerprint(sk)}"
    }

    suspend fun submitLastFm(
        usernameHint: String,
        artist: String,
        track: String,
        album: String?,
        durationSeconds: Int?,
        timestampSeconds: Long
    ) {
        val account = lastFmAccount(usernameHint)
        if (account.isBlank()) return
        val clampedTs = if (timestampSeconds >= MIN_LISTEN_TIMESTAMP) {
            timestampSeconds
        } else {
            System.currentTimeMillis() / 1000L
        }
        val queued = withContext(Dispatchers.IO) {
            outbox.enqueue(
                PendingScrobble(
                    provider = ScrobbleProvider.LASTFM,
                    account = account,
                    artist = artist,
                    track = track,
                    album = album,
                    durationSeconds = durationSeconds,
                    timestampSeconds = clampedTs
                )
            )
        }
        if (queued) flushAsync() else scheduleJobRetry()
    }

    fun flushAsync() {
        scope.launch { flush() }
    }

    suspend fun flush(): DrainResult {
        val st = settingsDataStore.settings.first()
        lastFmClient.setEndpoint(st.lastfmEndpoint)
        val hasSession = !credentialStore.readSessionKey().isNullOrBlank()
        val lastFmAcc = if (st.lastfmEnabled && st.lastfmScrobbleEnabled && hasSession) {
            lastFmAccount(st.lastfmUsername)
        } else ""

        val accounts = buildSet {
            if (lastFmAcc.isNotBlank()) add(lastFmAcc)
        }
        withContext(Dispatchers.IO) { outbox.retainAccounts(accounts) }
        if (accounts.isEmpty()) return DrainResult(0, 0, 0, outbox.pendingCount())

        val result = outbox.drain(accounts) { event ->
            when (event.provider) {
                ScrobbleProvider.LASTFM -> lastFmClient.scrobble(
                    artist = event.artist,
                    track = event.track,
                    timestampSeconds = event.timestampSeconds,
                    album = event.album,
                    durationSeconds = event.durationSeconds
                ).fold(
                    onSuccess = { ScrobbleDelivery.Sent },
                    onFailure = { classifyLastFm(it) }
                )
            }
        }
        if (result.remaining > 0) scheduleJobRetry()
        return result
    }

    fun clearLastFm() {
        outbox.clearProvider(ScrobbleProvider.LASTFM)
    }

    fun pendingCount(): Int = outbox.pendingCount()

    private fun scheduleJobRetry() {
        runCatching {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            val existing = js.getPendingJob(JOB_ID)
            if (existing != null) return
            val info = JobInfo.Builder(
                JOB_ID,
                ComponentName(context, ScrobbleRetryJobService::class.java)
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            js.schedule(info)
        }
    }

    private class SharedPreferencesStore(context: Context) : ScrobbleStore {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        override fun read(): String? = prefs.getString(PREF_KEY, null)
        override fun write(text: String) {
            prefs.edit().putString(PREF_KEY, text).commit()
        }
    }

    companion object {
        private const val PREFS_NAME = "nivak_scrobble_outbox"
        private const val PREF_KEY = "pending"
        private const val JOB_ID = 44091
        private const val MIN_LISTEN_TIMESTAMP = 1_033_430_400L
        private const val RETRY_AFTER_RATE_LIMIT_MS = 15 * 60 * 1000L

        internal fun classifyLastFm(failure: Throwable): ScrobbleDelivery {
            val code = (failure as? LastFmException)?.code
            val reason = failure.message ?: failure::class.java.simpleName
            return when {
                code == null -> ScrobbleDelivery.Transient(reason)
                code == 29 || code == 429 -> ScrobbleDelivery.Transient("rate limited", RETRY_AFTER_RATE_LIMIT_MS)
                code == 408 || code in 500..599 -> ScrobbleDelivery.Transient(reason)
                code == 8 || code == 11 || code == 16 -> ScrobbleDelivery.Transient(reason)
                code == 4 || code == 9 || code == 10 || code == 13 || code == 26 ->
                    ScrobbleDelivery.Permanent(reason)
                code in 400..499 -> ScrobbleDelivery.Permanent(reason)
                else -> ScrobbleDelivery.Permanent(reason)
            }
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ScrobbleJobEntryPoint {
    fun scrobbleRetryManager(): ScrobbleRetryManager
}

class ScrobbleRetryJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            val needsRetry = runCatching {
                val ep = EntryPointAccessors.fromApplication(applicationContext, ScrobbleJobEntryPoint::class.java)
                val res = ep.scrobbleRetryManager().flush()
                res.remaining > 0
            }.getOrDefault(true)
            jobFinished(params, needsRetry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
