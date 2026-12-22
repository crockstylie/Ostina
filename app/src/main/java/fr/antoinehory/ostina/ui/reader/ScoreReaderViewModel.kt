package fr.antoinehory.ostina.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostina.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostina.data.engine.verovio.VerovioViewportEngine
import fr.antoinehory.ostina.data.storage.SoundFontEntry
import fr.antoinehory.ostina.data.storage.SoundFontImportResult
import fr.antoinehory.ostina.data.storage.SoundFontStorage
import fr.antoinehory.ostina.data.storage.SoundFontValidationError
import fr.antoinehory.ostina.domain.mixer.FocusModeState
import fr.antoinehory.ostina.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostina.domain.mixer.TrackMixerState
import fr.antoinehory.ostina.domain.model.ImportWarning
import fr.antoinehory.ostina.domain.model.LoopRange
import fr.antoinehory.ostina.domain.model.RehearsalSection
import fr.antoinehory.ostina.domain.model.ScoreDisplayOptions
import fr.antoinehory.ostina.domain.model.ScoreDocument
import fr.antoinehory.ostina.domain.model.ScoreFormat
import fr.antoinehory.ostina.domain.model.ScoreTrackInfo
import fr.antoinehory.ostina.domain.model.SheetThemeMode
import fr.antoinehory.ostina.domain.parser.MuseScoreParser
import fr.antoinehory.ostina.domain.parser.MusicXmlParser
import fr.antoinehory.ostina.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostina.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostina.domain.parser.XmlTextDecoder
import fr.antoinehory.ostina.domain.playback.LoopController
import fr.antoinehory.ostina.domain.playback.LoopState
import fr.antoinehory.ostina.domain.playback.PlaybackStatus
import fr.antoinehory.ostina.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostina.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostina.domain.playback.ScoreViewportEngine
import fr.antoinehory.ostina.domain.playback.SpeedTrainerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** État immuable de l'écran de lecture [ScoreReaderScreen] (Lots 1 & 2). */
data class ScoreReaderUiState(
    val isLoading: Boolean = false,
    val scoreDocument: ScoreDocument? = null,
    val sheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val playbackStatus: PlaybackStatus = PlaybackStatus.IDLE,
    val errorMessage: String? = null,
    val warnings: List<ImportWarning> = emptyList(),
    val showWarningsDialog: Boolean = false,
    // Lot 2 : Mixer acoustique & Focus 1 clic
    val tracks: List<ScoreTrackInfo> = emptyList(),
    val trackMixerStates: List<TrackMixerState> = emptyList(),
    val focusMode: FocusModeState = FocusModeState.None,
    val focusDuckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB,
    val showMixerSheet: Boolean = false,
    // Lot 2 : Tempo, métronome & count-in
    val tempoRatio: Float = 1.0f,
    val metronomeVolume: Float = 0.0f,
    val countInBars: Int = 0,
    // Lot 2 : Boucles A/B & Speed Trainer
    val loopState: LoopState = LoopState(),
    val isLoopSelectMode: Boolean = false,
    val showLoopSheet: Boolean = false,
    // Lot 2 : SoundFonts personnalisées (.sf2)
    val soundFonts: List<SoundFontEntry> = emptyList(),
    val activeSoundFontId: String = SoundFontStorage.BUILT_IN_ID,
    val soundFontMessage: String? = null
) {
    val baseTempoBpm: Int get() = scoreDocument?.defaultTempoBpm ?: 120
    val effectiveTempoBpm: Int get() = (baseTempoBpm * tempoRatio).roundToInt().coerceAtLeast(20)
    val activeLoop: LoopRange? get() = loopState.activeLoop
}

/**
 * ViewModel du lecteur de partition (Lots 1 & 2).
 * 100 % découplé des implémentations moteurs : interagit exclusivement avec
 * [ScoreViewportEngine], [ScoreAudioEngine], [MixerGainCalculator] et [LoopController] (ADR-002).
 */
class ScoreReaderViewModel(
    val viewportEngine: ScoreViewportEngine = VerovioViewportEngine(),
    val audioEngine: ScoreAudioEngine = TsfNativeAudioEngine()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScoreReaderUiState())
    val uiState: StateFlow<ScoreReaderUiState> = _uiState.asStateFlow()

    val renderRequest: StateFlow<ScoreRenderRequest>
        get() = viewportEngine.renderRequest

    private val loopController = LoopController()
    private var soundFontStorage: SoundFontStorage? = null
    private var speedTrainerWatchJob: Job? = null

    init {
        viewModelScope.launch {
            audioEngine.playbackState.collect { engineStatus ->
                if (_uiState.value.scoreDocument != null && engineStatus != PlaybackStatus.IDLE) {
                    _uiState.update { it.copy(playbackStatus = engineStatus) }
                }
                if (engineStatus == PlaybackStatus.PLAYING) {
                    startSpeedTrainerWatcher()
                } else {
                    stopSpeedTrainerWatcher()
                }
            }
        }
        viewModelScope.launch {
            audioEngine.audioTracks.collect { audioTracks ->
                val currentState = _uiState.value
                val doc = currentState.scoreDocument ?: return@collect
                if (audioTracks.isEmpty()) return@collect

                val resolvedTracks = MixerGainCalculator.resolveMixerTracks(doc.tracks, audioTracks)
                val previousByIndex = currentState.trackMixerStates.associateBy { it.trackIndex }
                val alignedMixerStates = resolvedTracks.mapIndexed { idx, _ ->
                    previousByIndex[idx]?.copy(trackIndex = idx)
                        ?: TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false, pan = 0.0f)
                }
                val safeFocusMode = when (val fm = currentState.focusMode) {
                    FocusModeState.None -> FocusModeState.None
                    is FocusModeState.Focus -> if (fm.trackIndex in alignedMixerStates.indices) fm else FocusModeState.None
                    is FocusModeState.Solo -> if (fm.trackIndex in alignedMixerStates.indices) fm else FocusModeState.None
                }
                _uiState.update {
                    it.copy(
                        tracks = resolvedTracks,
                        trackMixerStates = alignedMixerStates,
                        focusMode = safeFocusMode
                    )
                }
                pushMixerToAudio(alignedMixerStates, safeFocusMode)
            }
        }
    }

    fun attachSoundFontStorage(storage: SoundFontStorage) {
        if (soundFontStorage != null) return
        soundFontStorage = storage
        viewModelScope.launch {
            val list = storage.listSoundFonts()
            _uiState.update { it.copy(soundFonts = list) }
        }
    }

    fun importFileBytes(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val format = ScoreFormat.fromFileName(fileName)
                        ?: sniffScoreFormat(bytes)
                        ?: error("Unsupported format: $fileName")
                    val options = ScoreDisplayOptions(sheetTheme = _uiState.value.sheetTheme)

                    val (doc, canonicalXml) = when (format) {
                        ScoreFormat.MUSIC_XML -> {
                            val xml = XmlTextDecoder.decode(bytes)
                            MusicXmlParser.parse(xml, ScoreFormat.MUSIC_XML) to xml
                        }
                        ScoreFormat.MXL -> {
                            val (_, xml) = ScoreArchiveExtractor
                                .extractMainXml(bytes, setOf("musicxml", "xml"))
                                .getOrThrow()
                            MusicXmlParser.parse(xml, ScoreFormat.MXL) to xml
                        }
                        ScoreFormat.MSCX -> {
                            val mscx = XmlTextDecoder.decode(bytes)
                            val parsed = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCX)
                            parsed to MusicXmlSerializer.serialize(parsed)
                        }
                        ScoreFormat.MSCZ -> {
                            val (_, mscx) = ScoreArchiveExtractor
                                .extractMainXml(bytes, setOf("mscx"))
                                .getOrThrow()
                            val parsed = MuseScoreParser.parseMscx(mscx, ScoreFormat.MSCZ)
                            parsed to MusicXmlSerializer.serialize(parsed)
                        }
                    }

                    viewportEngine.loadMusicXml(canonicalXml, options)
                    doc
                }
            }

            result.onSuccess { doc ->
                val resolvedInitialTracks = MixerGainCalculator.resolveMixerTracks(doc.tracks, emptyList())
                val initialTracks = resolvedInitialTracks.mapIndexed { idx, _ ->
                    TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false, pan = 0.0f)
                }
                val clearedLoop = loopController.clearLoop()
                audioEngine.setLoopTimeMs(null, null)
                audioEngine.setTempoRatio(_uiState.value.tempoRatio)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        scoreDocument = doc,
                        warnings = doc.warnings,
                        tracks = resolvedInitialTracks,
                        trackMixerStates = initialTracks,
                        focusMode = FocusModeState.None,
                        loopState = clearedLoop,
                        isLoopSelectMode = false,
                        playbackStatus = PlaybackStatus.READY,
                        errorMessage = null
                    )
                }
                pushMixerToAudio(initialTracks, FocusModeState.None)
            }.onFailure { err ->
                Log.e("OstinaImport", "Import failed for $fileName", err)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Import failed"
                    )
                }
            }
        }
    }

    private fun sniffScoreFormat(bytes: ByteArray): ScoreFormat? {
        if (bytes.size >= 4 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() &&
            bytes[3] == 4.toByte()
        ) {
            return if (ScoreArchiveExtractor.extractMainXml(bytes, setOf("mscx")).isSuccess) {
                ScoreFormat.MSCZ
            } else {
                ScoreFormat.MXL
            }
        }
        val head = XmlTextDecoder.decode(bytes.copyOfRange(0, minOf(bytes.size, 2048)))
        return when {
            head.contains("<museScore", ignoreCase = true) -> ScoreFormat.MSCX
            head.contains("<score-partwise", ignoreCase = true) ||
                head.contains("<score-timewise", ignoreCase = true) -> ScoreFormat.MUSIC_XML
            else -> null
        }
    }

    fun toggleSheetTheme() {
        val next = if (_uiState.value.sheetTheme == SheetThemeMode.PAPER) {
            SheetThemeMode.NIGHT
        } else {
            SheetThemeMode.PAPER
        }
        _uiState.update { it.copy(sheetTheme = next) }
        viewportEngine.setTheme(next, 0xFFB4E619.toInt())
    }

    fun togglePlayPause() {
        if (_uiState.value.playbackStatus == PlaybackStatus.PLAYING) {
            audioEngine.pause()
            _uiState.update { it.copy(playbackStatus = PlaybackStatus.PAUSED) }
        } else {
            audioEngine.play()
            _uiState.update { it.copy(playbackStatus = PlaybackStatus.PLAYING) }
        }
    }

    fun stopPlayback() {
        audioEngine.stop()
        viewportEngine.updateCursorTick(0L)
        val resetLoop = loopController.resetSpeedTrainer()
        if (resetLoop.speedTrainer.enabled) {
            audioEngine.setTempoRatio(resetLoop.currentTempoRatio)
        }
        _uiState.update {
            it.copy(
                playbackStatus = PlaybackStatus.READY,
                loopState = resetLoop,
                tempoRatio = resetLoop.currentTempoRatio
            )
        }
    }

    // -------------------------------------------------------------------------
    // Tempo, métronome & count-in
    // -------------------------------------------------------------------------

    fun setTempoRatio(ratio: Float) {
        val clamped = LoopController.roundTempoRatio(
            ratio.coerceIn(LoopController.MIN_TEMPO_RATIO, LoopController.MAX_TEMPO_RATIO)
        )
        val nextLoop = loopController.setManualTempoRatio(clamped)
        audioEngine.setTempoRatio(clamped)
        _uiState.update { it.copy(tempoRatio = clamped, loopState = nextLoop) }
    }

    fun setTargetBpm(targetBpm: Int) {
        val base = _uiState.value.baseTempoBpm.coerceAtLeast(20)
        setTempoRatio(targetBpm.toFloat() / base.toFloat())
    }

    fun setMetronomeVolume(volume01: Float) {
        val clamped = volume01.coerceIn(0.0f, 1.0f)
        audioEngine.setMetronomeVolume(clamped)
        _uiState.update { it.copy(metronomeVolume = clamped) }
    }

    fun setCountInBars(bars: Int) {
        val clamped = bars.coerceIn(0, 2)
        audioEngine.setCountInBars(clamped)
        _uiState.update { it.copy(countInBars = clamped) }
    }

    // -------------------------------------------------------------------------
    // Mixer acoustique & Focus 1 clic (ADR-004)
    // -------------------------------------------------------------------------

    fun setShowMixerSheet(show: Boolean) {
        _uiState.update { it.copy(showMixerSheet = show) }
    }

    fun onTrackSliderChanged(trackIndex: Int, slider01: Float) {
        val updated = _uiState.value.trackMixerStates.map {
            if (it.trackIndex == trackIndex) {
                it.copy(slider01 = slider01.coerceIn(0.0f, 1.0f), muted = slider01 <= MixerGainCalculator.MUTE_SLIDER_THRESHOLD)
            } else it
        }
        _uiState.update { it.copy(trackMixerStates = updated) }
        pushMixerToAudio(updated, _uiState.value.focusMode)
    }

    fun onTrackMuteToggled(trackIndex: Int) {
        val updated = _uiState.value.trackMixerStates.map {
            if (it.trackIndex == trackIndex) it.copy(muted = !it.muted) else it
        }
        _uiState.update { it.copy(trackMixerStates = updated) }
        pushMixerToAudio(updated, _uiState.value.focusMode)
    }

    fun onTrackPanChanged(trackIndex: Int, pan: Float) {
        val updated = _uiState.value.trackMixerStates.map {
            if (it.trackIndex == trackIndex) it.copy(pan = pan.coerceIn(-1.0f, 1.0f)) else it
        }
        _uiState.update { it.copy(trackMixerStates = updated) }
        pushMixerToAudio(updated, _uiState.value.focusMode)
    }

    fun onTrackProgramChanged(trackIndex: Int, midiProgram: Int?) {
        val updated = _uiState.value.trackMixerStates.map {
            if (it.trackIndex == trackIndex) it.copy(midiProgramOverride = midiProgram?.coerceIn(0, 127)) else it
        }
        _uiState.update { it.copy(trackMixerStates = updated) }
        pushMixerToAudio(updated, _uiState.value.focusMode)
    }

    /** Cycle tactile 1 clic sur le bouton Focus Limetine : `Focus → Solo → Normal`. */
    fun onTrackFocusTapped(trackIndex: Int) {
        val nextFocus = MixerGainCalculator.nextFocusState(
            current = _uiState.value.focusMode,
            tappedTrackIndex = trackIndex,
            duckDb = _uiState.value.focusDuckDb
        )
        _uiState.update { it.copy(focusMode = nextFocus) }
        pushMixerToAudio(_uiState.value.trackMixerStates, nextFocus)
    }

    fun onTrackSoloToggled(trackIndex: Int) {
        val nextFocus = MixerGainCalculator.toggleSoloState(_uiState.value.focusMode, trackIndex)
        _uiState.update { it.copy(focusMode = nextFocus) }
        pushMixerToAudio(_uiState.value.trackMixerStates, nextFocus)
    }

    fun setFocusDuckDb(duckDb: Float) {
        val clamped = duckDb.coerceIn(
            MixerGainCalculator.MIN_FOCUS_DUCK_DB,
            MixerGainCalculator.MAX_FOCUS_DUCK_DB
        )
        val currentFocus = _uiState.value.focusMode
        val updatedFocus = if (currentFocus is FocusModeState.Focus) {
            currentFocus.copy(duckDb = clamped)
        } else {
            currentFocus
        }
        _uiState.update { it.copy(focusDuckDb = clamped, focusMode = updatedFocus) }
        pushMixerToAudio(_uiState.value.trackMixerStates, updatedFocus)
    }

    fun resetMixer() {
        val reset = _uiState.value.trackMixerStates.map {
            it.copy(slider01 = 1.0f, muted = false, pan = 0.0f, midiProgramOverride = null)
        }
        _uiState.update { it.copy(trackMixerStates = reset, focusMode = FocusModeState.None) }
        pushMixerToAudio(reset, FocusModeState.None)
    }

    private fun pushMixerToAudio(tracks: List<TrackMixerState>, focus: FocusModeState) {
        val effective = MixerGainCalculator.computeEffectiveGains(tracks, focus)
        audioEngine.applyTrackGains(effective)
    }

    // -------------------------------------------------------------------------
    // Boucles A/B, repères & Speed Trainer
    // -------------------------------------------------------------------------

    fun setShowLoopSheet(show: Boolean) {
        _uiState.update { it.copy(showLoopSheet = show) }
    }

    fun toggleLoopSelectMode() {
        val nextMode = !_uiState.value.isLoopSelectMode
        _uiState.update { it.copy(isLoopSelectMode = nextMode) }
    }

    fun onMeasureTapped(measureIndex: Int) {
        val doc = _uiState.value.scoreDocument ?: return
        if (_uiState.value.isLoopSelectMode) {
            val prevPending = loopController.state.pendingStartMeasure
            val next = loopController.onMeasureTap(measureIndex, doc.measureCount)
            val completed = prevPending != null && next.activeLoop != null
            applyLoopState(next, disableSelectMode = completed)
        } else {
            val targetMs = (viewportEngine as? VerovioViewportEngine)?.measureStartTimeMs(measureIndex) ?: 0L
            audioEngine.seekToTimeMs(targetMs)
        }
    }

    fun setLoopMeasures(startMeasureIndex: Int, endMeasureIndex: Int) {
        val total = _uiState.value.scoreDocument?.measureCount ?: return
        val next = loopController.setLoopMeasures(startMeasureIndex, endMeasureIndex, totalMeasures = total)
        applyLoopState(next)
    }

    fun selectLoopSection(section: RehearsalSection) {
        val total = _uiState.value.scoreDocument?.measureCount
        val next = loopController.selectSection(section, total)
        applyLoopState(next)
    }

    fun selectWholeScoreLoop() {
        val total = _uiState.value.scoreDocument?.measureCount ?: return
        val next = loopController.selectWholeScore(total)
        applyLoopState(next)
    }

    fun clearLoop() {
        val next = loopController.clearLoop()
        applyLoopState(next, disableSelectMode = true)
    }

    fun saveActiveLoop(name: String) {
        val next = loopController.saveActiveLoop(id = UUID.randomUUID().toString().take(8), name = name)
        _uiState.update { it.copy(loopState = next) }
    }

    fun activateNamedLoop(id: String) {
        val next = loopController.activateNamedLoop(id)
        applyLoopState(next)
    }

    fun removeNamedLoop(id: String) {
        val next = loopController.removeNamedLoop(id)
        _uiState.update { it.copy(loopState = next) }
    }

    fun configureSpeedTrainer(config: SpeedTrainerConfig) {
        val next = loopController.configureSpeedTrainer(config)
        audioEngine.setTempoRatio(next.currentTempoRatio)
        _uiState.update { it.copy(loopState = next, tempoRatio = next.currentTempoRatio) }
    }

    private fun applyLoopState(next: LoopState, disableSelectMode: Boolean = false) {
        val active = next.activeLoop
        viewportEngine.setHighlightedLoop(active)
        val viewport = viewportEngine as? VerovioViewportEngine
        if (active != null && viewport != null) {
            val startMs = viewport.measureStartTimeMs(active.startMeasureIndex)
            val endMs = resolveLoopEndTimeMs(viewport, active.endMeasureIndex)
            if (endMs > startMs) {
                audioEngine.setLoopTimeMs(startMs, endMs)
            } else {
                audioEngine.setLoopTimeMs(null, null)
            }
        } else {
            audioEngine.setLoopTimeMs(null, null)
        }
        _uiState.update {
            it.copy(
                loopState = next,
                isLoopSelectMode = if (disableSelectMode) false else it.isLoopSelectMode
            )
        }
    }

    private fun resolveLoopEndTimeMs(viewport: VerovioViewportEngine, endMeasureIndex: Int): Long {
        val starts = viewport.measureStartTimesMs.value
        if (starts.isEmpty()) return 0L
        return if (endMeasureIndex + 1 < starts.size) {
            starts[endMeasureIndex + 1].toLong()
        } else {
            maxOf(viewport.timemapDurationMs.value, starts.last().toLong() + 2000L)
        }
    }

    private fun startSpeedTrainerWatcher() {
        if (speedTrainerWatchJob?.isActive == true) return
        speedTrainerWatchJob = viewModelScope.launch {
            var lastTimeMs = audioEngine.currentTimeMsAtomic.get()
            while (isActive) {
                delay(120.milliseconds)
                val nowMs = audioEngine.currentTimeMsAtomic.get()
                val loopState = loopController.state
                if (loopState.isLoopEnabled && loopState.speedTrainer.enabled && nowMs + 250L < lastTimeMs) {
                    val nextRatio = loopController.onLoopIterationCompleted()
                    if (nextRatio != _uiState.value.tempoRatio) {
                        audioEngine.setTempoRatio(nextRatio)
                    }
                    _uiState.update {
                        it.copy(
                            loopState = loopController.state,
                            tempoRatio = nextRatio
                        )
                    }
                }
                lastTimeMs = nowMs
            }
        }
    }

    private fun stopSpeedTrainerWatcher() {
        speedTrainerWatchJob?.cancel()
        speedTrainerWatchJob = null
    }

    // -------------------------------------------------------------------------
    // Gestion des SoundFonts personnalisées (.sf2)
    // -------------------------------------------------------------------------

    fun importSoundFont(displayName: String, bytes: ByteArray) {
        val storage = soundFontStorage ?: return
        viewModelScope.launch {
            when (val res = storage.importSoundFont(displayName, bytes)) {
                is SoundFontImportResult.Success -> {
                    audioEngine.loadSoundFont(res.bytes)
                    val list = storage.listSoundFonts()
                    _uiState.update {
                        it.copy(
                            soundFonts = list,
                            activeSoundFontId = res.entry.id,
                            soundFontMessage = res.entry.displayName
                        )
                    }
                    pushMixerToAudio(_uiState.value.trackMixerStates, _uiState.value.focusMode)
                }
                is SoundFontImportResult.Failure -> {
                    val msg = when (res.error) {
                        SoundFontValidationError.FileTooSmall -> "Invalid SF2 file (too small)"
                        is SoundFontValidationError.FileTooLarge -> "SF2 file exceeds limit"
                        SoundFontValidationError.InvalidRiffHeader -> "Invalid SF2 header (RIFF/sfbk expected)"
                        is SoundFontValidationError.IoFailure -> res.error.message
                    }
                    _uiState.update { it.copy(errorMessage = msg) }
                }
            }
        }
    }

    fun selectSoundFont(entryId: String) {
        val storage = soundFontStorage ?: return
        viewModelScope.launch {
            storage.loadSoundFontBytes(entryId)
                .onSuccess { bytes ->
                    audioEngine.loadSoundFont(bytes)
                    _uiState.update { it.copy(activeSoundFontId = entryId) }
                    pushMixerToAudio(_uiState.value.trackMixerStates, _uiState.value.focusMode)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Failed to load SoundFont") }
                }
        }
    }

    fun deleteCustomSoundFont(entryId: String) {
        val storage = soundFontStorage ?: return
        viewModelScope.launch {
            val deleted = storage.deleteCustomSoundFont(entryId)
            if (deleted) {
                val list = storage.listSoundFonts()
                val needsFallback = _uiState.value.activeSoundFontId == entryId
                _uiState.update { it.copy(soundFonts = list) }
                if (needsFallback) {
                    selectSoundFont(SoundFontStorage.BUILT_IN_ID)
                }
            }
        }
    }

    fun clearSoundFontMessage() {
        _uiState.update { it.copy(soundFontMessage = null) }
    }

    fun setShowWarningsDialog(show: Boolean) {
        _uiState.update { it.copy(showWarningsDialog = show) }
    }

    fun onViewportLayoutReady() {
        viewportEngine.markLayoutReady()
    }

    /** Coupe proprement la lecture audio lorsque l'application passe en arrière-plan (ON_STOP). */
    fun onBackgrounded() {
        if (_uiState.value.playbackStatus == PlaybackStatus.PLAYING) {
            audioEngine.pause()
            _uiState.update { it.copy(playbackStatus = PlaybackStatus.PAUSED) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSpeedTrainerWatcher()
        audioEngine.release()
    }
}
