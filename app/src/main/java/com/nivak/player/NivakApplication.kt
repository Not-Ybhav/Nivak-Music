package com.nivak.player

import android.app.ActivityManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.nivak.player.data.updates.PeriodicSyncScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                PrintWriter(sw).use { pw ->
                    pw.println("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
                    pw.println("Thread: ${thread.name}")
                    throwable.printStackTrace(pw)
                }
                File(appContext.filesDir, FILE_NAME).writeText(sw.toString().take(6000))
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.filesDir, FILE_NAME).takeIf { it.exists() && it.length() > 0 }?.readText()
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}

@HiltAndroidApp
class NivakApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(this)
        com.nivak.player.util.AppLogger.install(this)
        com.nivak.player.util.AppLogger.recordSessionStart(this)
        createNotificationChannel()
        PeriodicSyncScheduler.schedule(this)
        cleanInstalledUpdateApksAsync()
    }

    private fun cleanInstalledUpdateApksAsync() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                val updatesDir = File(cacheDir, "updates")
                val files = updatesDir.listFiles() ?: return@runCatching
                val installedCode = BuildConfig.VERSION_CODE.toLong()
                for (f in files) {
                    if (!f.isFile) continue
                    val archiveCode = com.nivak.player.data.updates.ApkVerifier.readApkArchiveVersionCode(this@NivakApplication, f)
                    if (archiveCode != null && archiveCode <= installedCode) {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val playbackChannel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm?.createNotificationChannel(playbackChannel)

            val announcementsChannel = NotificationChannel(
                ANNOUNCEMENTS_CHANNEL_ID,
                "Announcements & Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "App announcements and release alerts from Nivak Player"
                setShowBadge(true)
            }
            nm?.createNotificationChannel(announcementsChannel)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val isLowRam = runCatching {
            getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        }.getOrDefault(false)
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isLowRam) 0.14 else 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("artwork_cache"))
                    .maxSizeBytes(if (isLowRam) 48L * 1024 * 1024 else 96L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(isLowRam)
            .crossfade(200)
            .build()
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "nivak_playback_channel"
        const val ANNOUNCEMENTS_CHANNEL_ID = "nivak_announcements_channel"
    }
}
