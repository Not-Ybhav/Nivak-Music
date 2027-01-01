package com.nivak.player.ui.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nivak.player.data.canvas.SpotifyCanvasRepository
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.LyricsRepository
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsSource
import com.nivak.player.player.PlaybackController
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.player.rememberSmoothPositionMs
import com.nivak.player.ui.theme.NivakTheme
import com.nivak.player.ui.theme.rememberArtworkPalette4
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Dedicated lock-screen player window drawn over the system keyguard (`showWhenLocked`),
 * isolated in its own singleInstance task with `excludeFromRecents="true"` so closing or
 * backing out never exposes Nivak's library or other apps underneath while the phone is locked.
 */
@AndroidEntryPoint
class LockScreenActivity : ComponentActivity() {

    @Inject lateinit var playbackController: PlaybackController
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var lyricsRepository: LyricsRepository
    @Inject lateinit var spotifyCanvasRepository: SpotifyCanvasRepository

    private var unlockCancels by mutableIntStateOf(0)
    private var torchOn by mutableStateOf(false)
    private var torchCamera: String? = null
    private val cameraManager by lazy { getSystemService(CAMERA_SERVICE) as? CameraManager }
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCamera) torchOn = enabled
        }
    }

    private var receiverRegistered = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                LockScreenController.onUserPresent()
                finishQuietly()
            }
        }
    }

    private fun applyLockWindowFlags(showWhenLocked: Boolean = true) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(showWhenLocked)
        }
        @Suppress("DEPRECATION")
        if (showWhenLocked) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyLockWindowFlags()
        super.onCreate(savedInstanceState)
        LockScreenController.attachActivity(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        window.setBackgroundDrawableResource(android.R.color.black)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }

        // Only abort during creation if screen is ALREADY awake/interactive AND unlocked;
        // when launched on SCREEN_OFF, keyguardLocked() may flip true slightly after SCREEN_OFF.
        if (isUnlockedInteractiveNow()) {
            finishQuietly()
            return
        }

        ContextCompat.registerReceiver(
            this,
            unlockReceiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true

        torchCamera = findTorchCamera()
        if (torchCamera != null) {
            runCatching {
                cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            }
        }

        setContent {
            val loadedSettings by settingsDataStore.settings.collectAsState(initial = LockScreenController.lastKnownSettings)
            val settings = loadedSettings ?: AppSettings(lockScreenPlayer = true)
            val spotifyHasCookie by spotifyCanvasRepository.hasCookieFlow.collectAsState(
                initial = spotifyCanvasRepository.isReadyToQuerySync()
            )
            val playbackState by playbackController.uiState.collectAsState()
            val posState by playbackController.positionState.collectAsState()
            val scope = rememberCoroutineScope()

            LaunchedEffect(loadedSettings) {
                if (loadedSettings != null) {
                    LockScreenController.lastKnownSettings = loadedSettings
                    if (loadedSettings?.lockScreenPlayer == false) {
                        finishQuietly()
                    }
                }
            }

            DisposableEffect(settings.lockScreenKeepAwake) {
                if (settings.lockScreenKeepAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }

            BackHandler { dismissToSystemLockScreen() }

            val song = playbackState.currentSong
            var lyrics by remember(song?.id) {
                mutableStateOf(LyricsData(source = LyricsSource.NONE, isLoading = song != null))
            }
            var lyricsRefreshNonce by remember(song?.id) { mutableIntStateOf(0) }
            LaunchedEffect(song?.id, lyricsRefreshNonce) {
                if (song == null) {
                    lyrics = LyricsData(source = LyricsSource.NONE)
                    return@LaunchedEffect
                }
                lyrics = lyrics.copy(isLoading = true)
                val loaded = runCatching {
                    lyricsRepository.loadLyrics(song, forceOnlineRefresh = lyricsRefreshNonce > 0)
                }.getOrDefault(LyricsData(source = LyricsSource.NONE))
                lyrics = loaded
            }

            var isSeeking by remember { mutableStateOf(false) }
            var seekFrac by remember { mutableStateOf(0f) }
            val smoothPosMs = rememberSmoothPositionMs(
                songId = song?.id ?: -1L,
                positionMs = posState.positionMs,
                durationMs = posState.durationMs.takeIf { it > 0L } ?: playbackState.durationMs,
                positionUpdatedAtMs = posState.positionUpdatedAtMs,
                isPlaying = playbackState.isPlaying,
                isSeeking = isSeeking
            )

            val activePalette = rememberArtworkPalette4(
                artworkUri = if (settings.dynamicSongTheme) song?.artworkUri else null,
                fallbackColors = song?.let { fallbackGradientColors("${it.title}-${it.artist}") }.orEmpty(),
                isDark = true
            )

            NivakTheme(
                themeMode = AppThemeMode.DARK,
                pureBlack = settings.pureBlackDark,
                colorProfile = settings.colorProfile,
                dynamicColor = settings.dynamicSongTheme && !song?.artworkUri.isNullOrBlank(),
                songPalette = activePalette,
                hapticsEnabled = settings.hapticsEnabled,
                reducedEffects = settings.reducedEffects
            ) {
                LockScreenPlayer(
                    playbackState = playbackState,
                    smoothPositionMs = smoothPosMs,
                    isSeeking = isSeeking,
                    seekSliderFraction = seekFrac,
                    lyrics = lyrics,
                    settings = settings,
                    spotifyHasCookie = spotifyHasCookie,
                    unlockCancels = unlockCancels,
                    torchAvailable = torchCamera != null,
                    torchOn = torchOn,
                    onSeekChange = { frac ->
                        isSeeking = true
                        seekFrac = frac
                    },
                    onSeekFinish = { durationMs ->
                        val target = (seekFrac * durationMs.coerceAtLeast(1L)).toLong()
                        isSeeking = false
                        playbackController.seekTo(target)
                    },
                    onSeekDirect = { ms -> playbackController.seekTo(ms) },
                    onToggleLike = { song?.let { playbackController.toggleLikeSong(it.id) } },
                    onPrevious = { playbackController.skipPrevious() },
                    onPlayPause = { playbackController.togglePlayPause() },
                    onNext = { playbackController.skipNext() },
                    onRefreshLyrics = { lyricsRefreshNonce++ },
                    onAdjustLyricsOffsetMs = { delta ->
                        scope.launch {
                            val next = (settings.lyricsOffsetMs + delta).coerceIn(-5000, 5000)
                            settingsDataStore.setLyricsOffsetMs(next)
                        }
                    },
                    onUnlock = ::requestUnlock,
                    onCancelUnlock = { unlockCancels++ },
                    onToggleTorch = ::toggleTorch,
                    onOpenApp = ::openApp,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockWindowFlags()
        if (!keyguardLocked()) {
            LockScreenController.onUserPresent()
            finishQuietly()
        }
    }

    override fun onStart() {
        super.onStart()
        LockScreenController.isVisible = true
        if (!keyguardLocked()) {
            LockScreenController.onUserPresent()
            finishQuietly()
        }
    }

    override fun onResume() {
        super.onResume()
        LockScreenController.isVisible = true
        LockScreenController.isResumedOnTop = true
        applyLockWindowFlags()
        if (!keyguardLocked()) {
            LockScreenController.onUserPresent()
            finishQuietly()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !keyguardLocked()) {
            LockScreenController.onUserPresent()
            finishQuietly()
        }
    }

    override fun onPause() {
        LockScreenController.isResumedOnTop = false
        super.onPause()
    }

    override fun onStop() {
        LockScreenController.isResumedOnTop = false
        LockScreenController.isVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        LockScreenController.detachActivity(this)
        LockScreenController.isResumedOnTop = false
        LockScreenController.isVisible = false
        if (receiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            receiverRegistered = false
        }
        if (torchCamera != null) {
            runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        }
        super.onDestroy()
    }

    private fun keyguardLocked(): Boolean =
        (getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true

    private fun isUnlockedInteractiveNow(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        val interactive = pm?.isInteractive ?: true
        return interactive && !keyguardLocked()
    }

    private fun requestUnlock() = requestUnlock(then = null)

    private fun openApp() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            ?: return
        requestUnlock(then = { runCatching { startActivity(launch) } })
    }

    /**
     * Keeps the lock screen window above the system lockscreen (never kicking out to the phone's
     * default lock screen) and lets the system dim & present fingerprint/biometric verification.
     */
    private fun requestUnlock(then: (() -> Unit)?) {
        val keyguard = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1 || keyguard == null || !keyguard.isKeyguardLocked) {
            then?.invoke()
            LockScreenController.onUserPresent()
            finishQuietly()
            return
        }

        applyLockWindowFlags(showWhenLocked = true)
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    LockScreenController.onUserPresent()
                    then?.invoke()
                    finishQuietly()
                }

                override fun onDismissCancelled() {
                    if (!keyguardLocked()) {
                        LockScreenController.onUserPresent()
                        finishQuietly()
                    } else {
                        unlockCancels++
                    }
                }

                override fun onDismissError() {
                    // Stay on the dimmed Nivak lock screen rather than jumping to the default lock screen
                    // so under-display / side fingerprint remains ready without losing player view.
                    if (!keyguardLocked()) {
                        LockScreenController.onUserPresent()
                        then?.invoke()
                        finishQuietly()
                    }
                }
            },
        )
    }

    private fun dismissToSystemLockScreen() {
        LockScreenController.dismissedWhileLocked = true
        finishQuietly()
    }

    private fun findTorchCamera(): String? = runCatching {
        val manager = cameraManager ?: return null
        manager.cameraIdList.firstOrNull { id ->
            val traits = manager.getCameraCharacteristics(id)
            traits.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                traits.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()

    private fun toggleTorch() {
        val id = torchCamera ?: return
        runCatching { cameraManager?.setTorchMode(id, !torchOn) }
    }

    private fun finishQuietly() {
        if (isFinishing || isDestroyed) return
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
