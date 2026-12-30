package com.nivak.player.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.nivak.player.BuildConfig
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Opt-in persistent app activity & crash logger for Nivak Player.
 *
 * - OFF by default.
 * - Automatically disables itself 24 hours after being enabled.
 * - Writes activity events, song/playback errors, and uncaught crashes to `filesDir/logs/nivak_app.log`.
 * - Capped at [MAX_LOG_BYTES] (rotates by keeping the newest half) so storage stays bounded.
 */
object AppLogger {
    const val AUTO_OFF_DURATION_MS: Long = 24L * 60L * 60L * 1000L
    private const val MAX_LOG_BYTES: Long = 5L * 1024L * 1024L
    private const val PREFS_NAME = "nivak_app_logs_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ENABLED_AT_MS = "enabled_at_ms"
    private const val KEY_LOG_TREE_URI = "log_tree_uri"
    private const val KEY_LOG_FOLDER_LABEL = "log_folder_label"
    private const val LOG_DIR = "logs"
    private const val LOG_FILE_NAME = "nivak_app.log"

    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nivak-app-logger").apply { isDaemon = true }
    }
    private val fileLock = Any()
    private val timestampFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val exportNameFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun currentLogFileName(): String {
        val dateStr = exportNameFormat.get()?.format(Date()) ?: "today"
        return "Nivak-$dateStr-logs.txt"
    }

    fun setLogFolderUri(context: Context, treeUri: Uri?): String {
        val ctx = context.applicationContext
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (treeUri == null) {
            prefs.edit().remove(KEY_LOG_TREE_URI).remove(KEY_LOG_FOLDER_LABEL).apply()
            return ""
        }
        val label = runCatching {
            DocumentFile.fromTreeUri(ctx, treeUri)?.name
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Selected folder"
        prefs.edit()
            .putString(KEY_LOG_TREE_URI, treeUri.toString())
            .putString(KEY_LOG_FOLDER_LABEL, label)
            .apply()
        return label
    }

    fun getLogFolderLabel(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LOG_FOLDER_LABEL, "").orEmpty()
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeCached: Boolean = false

    @Volatile
    private var enabledAtCachedMs: Long = 0L

    @Volatile
    private var crashHandlerInstalled: Boolean = false

    data class ExportResult(
        val success: Boolean,
        val fileName: String = "",
        val message: String
    )

    fun install(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        refreshStateFromPrefs(ctx)
        if (!crashHandlerInstalled) {
            crashHandlerInstalled = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    if (isActive(ctx)) {
                        val sw = StringWriter()
                        PrintWriter(sw).use { pw ->
                            pw.println("CRASH on thread=${thread.name}")
                            pw.println("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                            pw.println("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                            throwable.printStackTrace(pw)
                        }
                        appendLineSync(ctx, "CRASH", "UncaughtException", sw.toString().trimEnd())
                    }
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun recordSessionStart(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!isActive(ctx)) return
        val abis = Build.SUPPORTED_ABIS?.joinToString(",") ?: "unknown"
        val banner = buildString {
            append("=== SESSION START ")
            append("v").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(") ")
            append("| ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
            append(" | Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")")
            append(" | ABIs=").append(abis)
            append(" ===")
        }
        log("App", banner)
    }

    fun isActive(context: Context? = appContext): Boolean {
        val ctx = context?.applicationContext ?: return activeCached
        return refreshStateFromPrefs(ctx)
    }

    fun remainingMs(context: Context): Long {
        val ctx = context.applicationContext
        if (!refreshStateFromPrefs(ctx)) return 0L
        val elapsed = (System.currentTimeMillis() - enabledAtCachedMs).coerceAtLeast(0L)
        return (AUTO_OFF_DURATION_MS - elapsed).coerceAtLeast(0L)
    }

    fun setEnabled(context: Context, enabled: Boolean): Long {
        val ctx = context.applicationContext
        appContext = ctx
        val now = System.currentTimeMillis()
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (enabled) {
            prefs.edit()
                .putBoolean(KEY_ENABLED, true)
                .putLong(KEY_ENABLED_AT_MS, now)
                .commit()
            activeCached = true
            enabledAtCachedMs = now
            val abis = Build.SUPPORTED_ABIS?.joinToString(",") ?: "unknown"
            val initMsg = "App logging enabled (auto-off in 24h) | v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | ${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) ABIs=$abis"
            appendLineSync(ctx, "INFO", "AppLogs", initMsg)
            now
        } else {
            if (activeCached) {
                appendLineAsync(ctx, "INFO", "AppLogs", "App logging disabled by user")
            }
            prefs.edit()
                .putBoolean(KEY_ENABLED, false)
                .putLong(KEY_ENABLED_AT_MS, 0L)
                .commit()
            activeCached = false
            enabledAtCachedMs = 0L
            0L
        }
    }

    fun log(tag: String, message: String, level: String = "INFO") {
        val ctx = appContext ?: return
        if (!isActive(ctx)) return
        appendLineAsync(ctx, level, tag, message)
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val ctx = appContext ?: return
        if (!isActive(ctx)) return
        val full = if (throwable != null) {
            val detail = throwable.message?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName
            "$message | $detail"
        } else {
            message
        }
        appendLineAsync(ctx, "ERROR", tag, full)
    }

    fun hasLogFile(context: Context): Boolean {
        val f = logFile(context.applicationContext)
        return f.exists() && f.length() > 0L
    }

    fun exportToDownloads(context: Context): ExportResult {
        val ctx = context.applicationContext
        val src = logFile(ctx)
        if (!src.exists() || src.length() == 0L) {
            return ExportResult(
                success = false,
                message = if (isActive(ctx)) "No app logs recorded yet" else "No app logs found. Turn on App logs in Profile first."
            )
        }
        val exportName = currentLogFileName()
        val bytes = runCatching {
            synchronized(fileLock) { src.readBytes() }
        }.getOrElse { err ->
            return ExportResult(false, message = "Could not read log file: ${err.message}")
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, exportName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = ctx.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create file in Downloads")
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                File(dir, exportName).writeBytes(bytes)
            }
            ExportResult(
                success = true,
                fileName = exportName,
                message = "Saved $exportName to Downloads"
            )
        }.getOrElse { err ->
            ExportResult(
                success = false,
                message = "Failed to download logs: ${err.message ?: err.javaClass.simpleName}"
            )
        }
    }

    private fun refreshStateFromPrefs(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val enabledAt = prefs.getLong(KEY_ENABLED_AT_MS, 0L)
        if (!enabled || enabledAt <= 0L) {
            activeCached = false
            enabledAtCachedMs = 0L
            return false
        }
        val elapsed = System.currentTimeMillis() - enabledAt
        if (elapsed >= AUTO_OFF_DURATION_MS) {
            appendLineAsync(ctx, "INFO", "AppLogs", "24h window elapsed — auto-disabling app logs")
            prefs.edit()
                .putBoolean(KEY_ENABLED, false)
                .putLong(KEY_ENABLED_AT_MS, 0L)
                .apply()
            activeCached = false
            enabledAtCachedMs = 0L
            return false
        }
        activeCached = true
        enabledAtCachedMs = enabledAt
        return true
    }

    private fun logFile(ctx: Context): File {
        val dir = File(ctx.filesDir, LOG_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, LOG_FILE_NAME)
    }

    private fun appendLineAsync(ctx: Context, level: String, tag: String, message: String) {
        val formatted = formatLine(level, tag, message)
        runCatching {
            writeExecutor.execute {
                writeFormattedSync(ctx, formatted)
            }
        }
    }

    private fun appendLineSync(ctx: Context, level: String, tag: String, message: String) {
        writeFormattedSync(ctx, formatLine(level, tag, message))
    }

    private fun formatLine(level: String, tag: String, message: String): String {
        val ts = timestampFormat.get()?.format(Date()) ?: ""
        return "[$ts] [$level] [$tag] $message\n"
    }

    private fun writeFormattedSync(ctx: Context, line: String) {
        runCatching {
            synchronized(fileLock) {
                val file = logFile(ctx)
                if (file.exists() && file.length() > MAX_LOG_BYTES) {
                    val content = file.readText(Charsets.UTF_8)
                    val trimmed = content.takeLast((MAX_LOG_BYTES / 2L).toInt())
                    val firstNewline = trimmed.indexOf('\n')
                    val clean = if (firstNewline >= 0) trimmed.substring(firstNewline + 1) else trimmed
                    file.writeText(
                        "[LOG ROTATED — older entries trimmed]\n$clean",
                        Charsets.UTF_8
                    )
                }
                FileWriter(file, true).use { fw ->
                    fw.write(line)
                    fw.flush()
                }
                // Mirror into user-selected folder as Nivak-YYYY-MM-DD-logs.txt when configured
                val treeStr = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_LOG_TREE_URI, null)
                if (!treeStr.isNullOrBlank()) {
                    runCatching {
                        val treeUri = Uri.parse(treeStr)
                        val folder = DocumentFile.fromTreeUri(ctx, treeUri)
                        if (folder != null && folder.canWrite()) {
                            val name = currentLogFileName()
                            val target = folder.findFile(name)
                                ?: folder.findFile("$name.txt")
                                ?: folder.createFile("text/plain", name)
                            if (target != null) {
                                val appended = runCatching {
                                    ctx.contentResolver.openOutputStream(target.uri, "wa")?.use { out ->
                                        out.write(line.toByteArray(Charsets.UTF_8))
                                        out.flush()
                                        true
                                    } ?: false
                                }.getOrDefault(false)
                                if (!appended) {
                                    // SAF "w" mode works across Android 8-16 providers (never use "wt" which throws IllegalArgumentException)
                                    val fullBytes = file.readBytes()
                                    val wroteW = runCatching {
                                        ctx.contentResolver.openOutputStream(target.uri, "w")?.use { out ->
                                            out.write(fullBytes)
                                            out.flush()
                                            true
                                        } ?: false
                                    }.getOrDefault(false)
                                    if (!wroteW) {
                                        runCatching {
                                            ctx.contentResolver.openOutputStream(target.uri)?.use { out ->
                                                out.write(fullBytes)
                                                out.flush()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
