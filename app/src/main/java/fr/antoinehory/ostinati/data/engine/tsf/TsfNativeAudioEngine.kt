package fr.antoinehory.ostinati.data.engine.tsf

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import fr.antoinehory.ostinati.domain.playback.AudioTrackDescriptor
import fr.antoinehory.ostinati.domain.playback.PlaybackStatus
import fr.antoinehory.ostinati.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostinati.domain.playback.TrackAudioCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds

/**
 * Implémentation V1 de [ScoreAudioEngine] adossée au moteur C/C++ natif
 * **TinySoundFont (`tsf.h`) + parseur SMF `MTrk` + AAudio** (`libostinati_audio.so`,
 * aligné **16 Ko Google Play** via `-Wl,-z,max-page-size=16384`).
 *
 * Respecte ADR-003 : le callback audio temps réel C++ est l'unique maître de l'horloge musicale.
 * Routage **1 piste musicale `MTrk` → 1 canal virtuel `tsf.h`** (indexation strictement **0-based**),
 * headroom `-15 dB`, soft-clipper transparent (`0.75..0.98`), flux AAudio paresseux et cycle de vie
 * complet (`AudioFocus` + `ACTION_AUDIO_BECOMING_NOISY`).
 */
class TsfNativeAudioEngine : ScoreAudioEngine {

    override val currentTickAtomic: AtomicLong = AtomicLong(0L)
    override val currentTimeMsAtomic: AtomicLong = AtomicLong(0L)

    private val _playbackState = MutableStateFlow(PlaybackStatus.IDLE)
    override val playbackState: StateFlow<PlaybackStatus> = _playbackState.asStateFlow()

    private val _durationTicks = MutableStateFlow(0L)
    override val durationTicks: StateFlow<Long> = _durationTicks.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _musicalTrackCount = MutableStateFlow(0)
    val musicalTrackCount: StateFlow<Int> = _musicalTrackCount.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<AudioTrackDescriptor>>(emptyList())
    override val audioTracks: StateFlow<List<AudioTrackDescriptor>> = _audioTracks.asStateFlow()

    val outputLatencyMs: Int
        get() = if (nativeHandle != 0L) TsfNativeBridge.nativeGetOutputLatencyMs(nativeHandle) else 0

    override val estimatedOutputLatencyMs: Int
        get() = outputLatencyMs

    private val audioSyncOffsetMs = java.util.concurrent.atomic.AtomicInteger(0)

    override fun setAudioSyncOffsetMs(offsetMs: Int) {
        audioSyncOffsetMs.set(offsetMs.coerceIn(-250, 250))
    }

    override fun setMetronomeSounds(accentKey: Int, beatKey: Int) {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSetMetronomeSounds(nativeHandle, accentKey, beatKey)
        }
    }

    override fun previewMetronomeSound(soundKey: Int) {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativePreviewMetronomeSound(nativeHandle, soundKey)
        }
    }

    override fun startStandaloneMetronome(bpm: Int, beatsPerBar: Int, beatUnit: Int, subdivision: Int, volume01: Float) {
        if (nativeHandle == 0L) return
        stopClockPolling()
        requestAudioFocusIfNeeded()
        TsfNativeBridge.nativeStartStandaloneMetronome(nativeHandle, bpm, beatsPerBar, beatUnit, subdivision, volume01)
    }

    override fun updateStandaloneMetronome(bpm: Int, beatsPerBar: Int, beatUnit: Int, subdivision: Int, volume01: Float) {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeUpdateStandaloneMetronome(nativeHandle, bpm, beatsPerBar, beatUnit, subdivision, volume01)
        }
    }

    override fun setStandaloneBeatMode(beatIndex: Int, mode: Int) {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSetStandaloneBeatMode(nativeHandle, beatIndex, mode)
        }
    }

    override fun stopStandaloneMetronome() {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeStopStandaloneMetronome(nativeHandle)
        }
        if (_playbackState.value != PlaybackStatus.PLAYING) {
            abandonAudioFocus()
        }
    }

    override val currentStandaloneBeat: Int
        get() = if (nativeHandle != 0L) TsfNativeBridge.nativeGetCurrentStandaloneBeat(nativeHandle) else 0

    override val currentStandaloneSubBeat: Int
        get() = if (nativeHandle != 0L) TsfNativeBridge.nativeGetCurrentStandaloneSubBeat(nativeHandle) else 0

    override val isStandaloneMetronomeRunning: Boolean
        get() = if (nativeHandle != 0L) TsfNativeBridge.nativeIsStandaloneMetronomeRunning(nativeHandle) else false

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var clockPollJob: Job? = null
    private var diagJob: Job? = null

    private var nativeHandle: Long = if (TsfNativeBridge.isAvailable) {
        TsfNativeBridge.nativeCreate()
    } else {
        0L
    }

    private val soundFontLoaded = AtomicBoolean(false)
    private val midiLoaded = AtomicBoolean(false)

    // AudioFocus & noisy-output (casque débranché) lifecycle
    private var appContext: Context? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (_playbackState.value == PlaybackStatus.PLAYING) {
                    pause()
                }
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                _playbackState.value == PlaybackStatus.PLAYING
            ) {
                pause()
            }
        }
    }

    /**
     * Attache le contexte applicatif pour gérer :
     * 1. Le chargement asynchrone de `assets/soundfonts/TimGM6mb.sf2`.
     * 2. L'`AudioFocus` Android (`AUDIOFOCUS_GAIN`).
     * 3. Le `BroadcastReceiver` `ACTION_AUDIO_BECOMING_NOISY` (casque débranché).
     */
    fun attachContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (audioManager == null) {
            audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
        }
        if (!noisyReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    ctx,
                    becomingNoisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                noisyReceiverRegistered = true
            }
        }
        ensureDefaultSoundFontLoaded(ctx)
    }

    /**
     * Charge automatiquement la SoundFont General MIDI libre embarquée (`assets/soundfonts/TimGM6mb.sf2`)
     * en arrière-plan sur [Dispatchers.IO] si aucune banque n'est encore active.
     */
    fun ensureDefaultSoundFontLoaded(context: Context) {
        if (soundFontLoaded.get() || nativeHandle == 0L) return
        val appCtx = context.applicationContext
        engineScope.launch(Dispatchers.IO) {
            if (soundFontLoaded.get()) return@launch
            runCatching {
                appCtx.assets.open(DEFAULT_SOUNDFONT_ASSET).use { it.readBytes() }
            }.onSuccess { bytes ->
                loadSoundFont(bytes)
            }
        }
    }

    override fun loadSoundFont(sf2Bytes: ByteArray): Result<Unit> = runCatching {
        require(sf2Bytes.size >= 12) { "SoundFont file too small" }
        val isRiff = sf2Bytes[0] == 'R'.code.toByte() &&
            sf2Bytes[1] == 'I'.code.toByte() &&
            sf2Bytes[2] == 'F'.code.toByte() &&
            sf2Bytes[3] == 'F'.code.toByte()
        val isSfbk = sf2Bytes[8] == 's'.code.toByte() &&
            sf2Bytes[9] == 'f'.code.toByte() &&
            sf2Bytes[10] == 'b'.code.toByte() &&
            sf2Bytes[11] == 'k'.code.toByte()
        require(isRiff && isSfbk) { "Invalid SF2 header (expected RIFF....sfbk)" }

        if (nativeHandle != 0L) {
            val ok = TsfNativeBridge.nativeLoadSoundFont(nativeHandle, sf2Bytes)
            check(ok) { "Native TinySoundFont failed to parse SF2" }
        }
        soundFontLoaded.set(true)
        if (_playbackState.value == PlaybackStatus.IDLE) {
            _playbackState.value = PlaybackStatus.READY
        }
    }

    override fun loadMidi(midiBytes: ByteArray): Result<Unit> = runCatching {
        require(midiBytes.size >= 14) { "MIDI file too small" }
        val isMThd = midiBytes[0] == 'M'.code.toByte() &&
            midiBytes[1] == 'T'.code.toByte() &&
            midiBytes[2] == 'h'.code.toByte() &&
            midiBytes[3] == 'd'.code.toByte()
        require(isMThd) { "Invalid Standard MIDI header (expected MThd)" }

        if (nativeHandle != 0L) {
            val ok = TsfNativeBridge.nativeLoadMidi(nativeHandle, midiBytes)
            check(ok) { "Native SMF track parser failed to parse MIDI" }
            _durationMs.value = TsfNativeBridge.nativeGetDurationMs(nativeHandle)
            _durationTicks.value = TsfNativeBridge.nativeGetDurationTicks(nativeHandle)
            val count = TsfNativeBridge.nativeGetTrackCount(nativeHandle)
            _musicalTrackCount.value = count
            val names = TsfNativeBridge.nativeGetTrackNames(nativeHandle)
            val drums = TsfNativeBridge.nativeGetTrackIsDrum(nativeHandle)
            _audioTracks.value = List(count) { idx ->
                AudioTrackDescriptor(
                    trackIndex = idx,
                    midiTrackName = names.getOrNull(idx).orEmpty(),
                    isDrum = drums.getOrNull(idx) == true
                )
            }
        }
        midiLoaded.set(true)
        currentTickAtomic.set(0L)
        currentTimeMsAtomic.set(0L)
        if (_playbackState.value == PlaybackStatus.IDLE) {
            _playbackState.value = PlaybackStatus.READY
        }
    }

    suspend fun loadMidiAsync(midiBytes: ByteArray): Result<Unit> = withContext(Dispatchers.Default) {
        loadMidi(midiBytes)
    }

    override fun play() {
        if (!requestAudioFocusIfNeeded()) {
            Log.w(DIAG_TAG, "AudioFocus denied; playback skipped")
            return
        }
        if (_playbackState.value == PlaybackStatus.ENDED) {
            seekToTimeMs(0L)
        }
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativePlay(nativeHandle)
        }
        _playbackState.value = PlaybackStatus.PLAYING
        startClockPolling()
        startDiagLogging()
    }

    override fun pause() {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativePause(nativeHandle)
        }
        stopClockPolling()
        stopDiagLogging()
        abandonAudioFocus()
        syncClockFromNative()
        if (_playbackState.value == PlaybackStatus.PLAYING) {
            _playbackState.value = PlaybackStatus.PAUSED
        }
    }

    override fun stop() {
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeStop(nativeHandle)
        }
        stopClockPolling()
        stopDiagLogging()
        abandonAudioFocus()
        currentTickAtomic.set(0L)
        currentTimeMsAtomic.set(0L)
        _playbackState.value = PlaybackStatus.READY
    }

    override fun seekToTick(tick: Long) {
        val clamped = tick.coerceAtLeast(0L)
        currentTickAtomic.set(clamped)
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSeekToTick(nativeHandle, clamped)
        }
    }

    override fun seekToTimeMs(timeMs: Long) {
        val clamped = timeMs.coerceAtLeast(0L)
        currentTimeMsAtomic.set(clamped)
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSeekToTimeMs(nativeHandle, clamped)
            currentTickAtomic.set(TsfNativeBridge.nativeGetCurrentTick(nativeHandle))
        } else {
            currentTickAtomic.set(clamped)
        }
        if (_playbackState.value == PlaybackStatus.ENDED) {
            _playbackState.value = if (clamped <= 0L) PlaybackStatus.READY else PlaybackStatus.PAUSED
        }
    }

    override fun setTempoRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.25f, 2.0f)
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSetTempoRatio(nativeHandle, clamped)
        }
    }

    override fun setMetronomeVolume(volume01: Float) {
        val clamped = volume01.coerceIn(0.0f, 1.0f)
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSetMetronomeVolume(nativeHandle, clamped)
        }
    }

    override fun setCountInBars(bars: Int) {
        val clamped = bars.coerceIn(0, 2)
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeSetCountInBars(nativeHandle, clamped)
        }
    }

    override fun setLoopTicks(startTick: Long?, endTick: Long?) {
        // La boucle native AAudio/SMF fonctionne directement en millisecondes (`setLoopTimeMs`).
        if (startTick == null || endTick == null || endTick <= startTick) {
            setLoopTimeMs(null, null)
        }
    }

    override fun setLoopTimeMs(startMs: Long?, endMs: Long?) {
        if (nativeHandle == 0L) return
        if (startMs != null && endMs != null && endMs > startMs) {
            TsfNativeBridge.nativeSetLoopTimeMs(nativeHandle, startMs, endMs)
        } else {
            TsfNativeBridge.nativeClearLoop(nativeHandle)
        }
    }

    /** Convention strictement **0-based** : clé = `musicalTrackIndex` (`0 .. musicalTrackCount - 1`). */
    override fun applyTrackGains(effectiveGains: Map<Int, TrackAudioCommand>) {
        if (nativeHandle == 0L) return
        effectiveGains.forEach { (trackIndex, cmd) ->
            TsfNativeBridge.nativeSetTrackMix(
                handle = nativeHandle,
                trackIndex = trackIndex,
                linearGain = cmd.linearGain,
                muted = cmd.muted,
                pan = cmd.pan,
                programOverride = cmd.midiProgramOverride ?: -1
            )
        }
    }

    override fun release() {
        stopClockPolling()
        stopDiagLogging()
        abandonAudioFocus()
        unregisterNoisyReceiver()
        engineScope.cancel()
        if (nativeHandle != 0L) {
            TsfNativeBridge.nativeRelease(nativeHandle)
            nativeHandle = 0L
        }
        appContext = null
        audioManager = null
        audioFocusRequest = null
        soundFontLoaded.set(false)
        midiLoaded.set(false)
        _musicalTrackCount.value = 0
        _audioTracks.value = emptyList()
        _playbackState.value = PlaybackStatus.IDLE
    }

    private fun requestAudioFocusIfNeeded(): Boolean {
        val am = audioManager ?: return true
        val req = audioFocusRequest ?: return true
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        val req = audioFocusRequest ?: return
        runCatching { am.abandonAudioFocusRequest(req) }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { appContext?.unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun startClockPolling() {
        if (clockPollJob?.isActive == true) return
        clockPollJob = engineScope.launch {
            while (isActive) {
                if (nativeHandle != 0L) {
                    syncClockFromNative()
                    if (!TsfNativeBridge.nativeIsPlaying(nativeHandle) &&
                        _playbackState.value == PlaybackStatus.PLAYING
                    ) {
                        val dur = _durationMs.value
                        val cur = currentTimeMsAtomic.get()
                        val reachedEnd = dur > 0L && cur >= (dur - 250L).coerceAtLeast(0L)
                        TsfNativeBridge.nativePause(nativeHandle)
                        stopDiagLogging()
                        abandonAudioFocus()
                        _playbackState.value = if (reachedEnd) PlaybackStatus.ENDED else PlaybackStatus.READY
                        break
                    }
                }
                delay(20.milliseconds)
            }
        }
    }

    private fun stopClockPolling() {
        clockPollJob?.cancel()
        clockPollJob = null
    }

    private fun startDiagLogging() {
        if (diagJob?.isActive == true || nativeHandle == 0L) return
        diagJob = engineScope.launch {
            while (isActive) {
                delay(1000.milliseconds)
                val h = nativeHandle
                if (h == 0L) break
                val peak = TsfNativeBridge.nativeConsumeMaxPeakBeforeLimiter(h)
                val voices = TsfNativeBridge.nativeGetActiveVoices(h)
                val xruns = TsfNativeBridge.nativeGetXRunCount(h)
                Log.i(
                    DIAG_TAG,
                    String.format(
                        Locale.US,
                        "maxPeakBeforeLimiter=%.3f activeVoices=%d xRunCount=%d tracks=%d",
                        peak,
                        voices,
                        xruns,
                        _musicalTrackCount.value
                    )
                )
            }
        }
    }

    private fun stopDiagLogging() {
        diagJob?.cancel()
        diagJob = null
    }

    private fun syncClockFromNative() {
        if (nativeHandle == 0L) return
        val rawMs = TsfNativeBridge.nativeGetCurrentTimeMs(nativeHandle)
        val offset = audioSyncOffsetMs.get().toLong()
        currentTimeMsAtomic.set((rawMs + offset).coerceAtLeast(0L))
        currentTickAtomic.set(TsfNativeBridge.nativeGetCurrentTick(nativeHandle))
    }

    companion object {
        const val DEFAULT_SOUNDFONT_ASSET = "soundfonts/TimGM6mb.sf2"
        const val DIAG_TAG = "OstinatiAudioDiag"
    }
}
