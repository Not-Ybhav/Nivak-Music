package com.nivak.player.player.audio.pass

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.nivak.player.domain.model.AudioPassMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@UnstableApi
class AudioPass(context: Context, private val outputs: AudioOutputs) {

    sealed interface Status {
        data object Off : Status
        data object Waiting : Status
        data class Playing(
            val mode: AudioPassMode,
            val device: String,
            val sampleRate: Int,
            val bits: Int,
            val sourceBits: Int,
            val lossless: Boolean,
            val exact: Boolean,
        ) : Status
        data class Fell(val mode: AudioPassMode, val sampleRate: Int, val sourceBits: Int) : Status
    }

    data class DacVolume(val minDb: Double, val maxDb: Double, val currentDb: Double)

    enum class Skip { Busy, Format, Lossy, Decoded16, FellBefore, NoDac, NoUsbAccess, DacCantPlay }

    private val audio = context.getSystemService(AudioManager::class.java)
    internal val usb = UsbDacAccess(context) { bump() }

    private val _status = MutableStateFlow<Status>(Status.Off)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _skip = MutableStateFlow<Skip?>(null)
    val skip: StateFlow<Skip?> = _skip.asStateFlow()

    private val _dacVolume = MutableStateFlow<DacVolume?>(null)
    val dacVolume: StateFlow<DacVolume?> = _dacVolume.asStateFlow()

    val usbPermitted: StateFlow<Boolean?> get() = usb.permitted

    @Volatile private var enabled = false
    @Volatile var mode: AudioPassMode = AudioPassMode.Default
        private set
    @Volatile private var blocked = true
    @Volatile private var allowFixedVolume = false

    @Volatile var generation = 0
        private set

    private var owner: Any? = null
    private var active: PassTransport? = null
    private val failed = HashSet<String>()

    fun start() = usb.start()

    fun release() {
        usb.stop()
    }

    @Synchronized
    fun update(enabled: Boolean, mode: AudioPassMode, blocked: Boolean, allowFixedVolume: Boolean) {
        if (enabled == this.enabled && mode == this.mode && blocked == this.blocked && allowFixedVolume == this.allowFixedVolume) return
        if (mode != this.mode || allowFixedVolume != this.allowFixedVolume) failed.clear()
        _skip.value = null
        this.enabled = enabled
        this.mode = mode
        this.blocked = blocked
        this.allowFixedVolume = allowFixedVolume
        if (engaged && mode == AudioPassMode.DIRECT_USB) usb.requestPermission()
        if (owner == null) _status.value = if (engaged) Status.Waiting else Status.Off
        bump()
    }

    fun requestUsbPermission() = usb.requestPermission()

    private fun bump() {
        generation++
    }

    val engaged: Boolean get() = enabled && mode.exclusive && Build.VERSION.SDK_INT >= mode.minSdk && !blocked

    private val takesLossy: Boolean get() = mode == AudioPassMode.DIRECT_USB

    fun wantsFloat(source: Format?): Boolean =
        engaged && (takesLossy || isLossless(source)) && AudioDecoderPolicy.shouldRequestFloat(source)

    @Synchronized
    internal fun canTake(format: Format, source: Format?, requester: Any): Boolean {
        if (!engaged) return false
        val skip = skipFor(format, source, requester)
        _skip.value = skip
        return skip == null
    }

    private fun skipFor(format: Format, source: Format?, requester: Any): Skip? {
        if (owner != null && owner !== requester) return Skip.Busy
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW || format.channelCount !in 1..2 || format.sampleRate <= 0) return Skip.Format
        if (format.pcmEncoding !in PassPcm.Encodings) return Skip.Format
        if (!takesLossy && !isLossless(source)) return Skip.Lossy
        val bits = PassPcm.sourceBits(format.pcmEncoding, source)
        if (format.pcmEncoding == C.ENCODING_PCM_16BIT && bits > 16) return Skip.Decoded16
        if (key(format.sampleRate, format.channelCount, bits) in failed) return Skip.FellBefore
        val rate = format.sampleRate
        val channels = format.channelCount
        val am = audio ?: return Skip.NoDac
        return when (mode) {
            AudioPassMode.SONG_RATE -> Skip.Format
            AudioPassMode.BIT_PERFECT -> {
                val output = usbOutput() ?: return Skip.NoDac
                Skip.DacCantPlay.takeIf {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || MixerPass.pick(am, output, rate, channels, bits) == null
                }
            }
            // Without native yumapass JNI, fall back gracefully to Android 14 bit-perfect MixerPass when available
            AudioPassMode.DIRECT_USB,
            AudioPassMode.EXCLUSIVE_USB,
            AudioPassMode.EXCLUSIVE_DAC -> {
                val output = usbOutput() ?: return Skip.NoDac
                Skip.DacCantPlay.takeIf {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || MixerPass.pick(am, output, rate, channels, bits) == null
                }
            }
        }
    }

    @Synchronized
    internal fun open(format: Format, source: Format?, requester: Any): PassTransport {
        if (owner != null && owner !== requester) throw PassFailure("another player holds the output")
        val am = audio ?: throw PassFailure("no audio service")
        val rate = format.sampleRate
        val channels = format.channelCount
        val bits = PassPcm.sourceBits(format.pcmEncoding, source)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            throw PassFailure("bit-perfect mixer requires Android 14+")
        }
        val device = usbOutput() ?: throw PassFailure("no usb dac")
        outputs.releaseMixer()
        val transport = MixerPass.open(am, device, rate, channels, bits)
        owner = requester
        active = transport
        return transport
    }

    @Synchronized
    internal fun release(requester: Any) {
        if (owner !== requester) return
        owner = null
        active = null
        _dacVolume.value = null
        _status.value = if (engaged) Status.Waiting else Status.Off
    }

    @Synchronized
    internal fun failed(format: Format, source: Format?, why: String) {
        val bits = PassPcm.sourceBits(format.pcmEncoding, source)
        failed += key(format.sampleRate, format.channelCount, bits)
        _status.value = Status.Fell(mode, format.sampleRate, bits)
    }

    internal fun playing(transport: PassTransport, sourceBits: Int, source: Format?, exact: Boolean) {
        _status.value = Status.Playing(mode, transport.deviceName, transport.sampleRate, transport.bits, sourceBits, isLossless(source), exact)
    }

    fun holdsNormal(): Boolean = false

    fun setDacVolume(db: Double) {
        // Software/UAC2 hardware volume control requires native USB ioctl; kept as safe no-op.
    }

    private fun usbOutput(): AudioDeviceInfo? =
        audio?.let(UsbDacReader::usbOutput)

    private fun isLossless(source: Format?): Boolean = when (source?.sampleMimeType) {
        MimeTypes.AUDIO_FLAC, MimeTypes.AUDIO_ALAC, MimeTypes.AUDIO_RAW -> true
        else -> false
    }

    private fun key(rate: Int, channels: Int, bits: Int) = "$rate:$channels:$bits"
}
