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
import fr.antoinehory.ostina.domain.music.EnharmonicPreference
import fr.antoinehory.ostina.domain.music.InstrumentCatalog
import fr.antoinehory.ostina.domain.music.InstrumentProfile
import fr.antoinehory.ostina.domain.music.MusicXmlPartFilter
import fr.antoinehory.ostina.domain.music.MusicXmlTransposer
import fr.antoinehory.ostina.domain.music.PitchMath
import fr.antoinehory.ostina.domain.music.TessituraAnalyzer
import fr.antoinehory.ostina.domain.music.TessituraReport
import fr.antoinehory.ostina.domain.music.TransposeMode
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

/** Onglet actif dans la feuille de transposition [TransposeSheet]. */
enum class TransposeTab { INSTRUMENT, GLOBAL }

/** État immuable de la transposition organologique & tessiture (Lot 3, ADR-016). */
data class TransposeUiState(
    val activeTab: TransposeTab = TransposeTab.INSTRUMENT,
    val selectedPartId: String? = null,
    val sourceInstrument: InstrumentProfile = InstrumentCatalog.CONCERT_PIANO,
    val targetInstrument: InstrumentProfile = InstrumentCatalog.CONCERT_PIANO,
    val octaveShift: Int = 0,
    val globalSemitones: Int = 0,
    val enharmonicPreference: EnharmonicPreference = EnharmonicPreference.AUTO,
    val searchQuery: String = "",
    val favoriteInstrumentIds: Set<String> = emptySet(),
    val previewSourceKeyFifths: Int = 0,
    val previewTargetKeyFifths: Int = 0,
    val previewDeltaSemitones: Int = 0,
    val previewTessitura: TessituraReport? = null,
    val isActive: Boolean = false
)

/** État immuable de l'écran de lecture [ScoreReaderScreen] (Lots 1, 2 & 3). */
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
    val soundFontMessage: String? = null,
    // Lot 3 : Transposition Helper & Tessiture
    val showTransposeSheet: Boolean = false,
    val transposeState: TransposeUiState = TransposeUiState(),
    // Pré-Lot 4 : Zoom manuel compact (60 %..180 %) & visibilité sélective des pistes
    val zoomScale: Float = 1.0f,
    val hiddenTrackIndices: Set<Int> = emptySet()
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
    private var baseCanonicalMusicXml: String? = null
    private var activeFullMusicXml: String? = null
    private var cachedConcertNotesByPartId: Map<String, List<Pair<Int, Int>>> = emptyMap()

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
                    doc to canonicalXml
                }
            }

            result.onSuccess { (doc, canonicalXml) ->
                baseCanonicalMusicXml = canonicalXml
                activeFullMusicXml = canonicalXml
                cachedConcertNotesByPartId = emptyMap()
                val resolvedInitialTracks = MixerGainCalculator.resolveMixerTracks(doc.tracks, emptyList())
                val initialTracks = resolvedInitialTracks.mapIndexed { idx, _ ->
                    TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false, pan = 0.0f)
                }
                val initialTranspose = buildInitialTransposeState(doc, canonicalXml, resolvedInitialTracks, _uiState.value.transposeState.favoriteInstrumentIds)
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
                        hiddenTrackIndices = emptySet(),
                        loopState = clearedLoop,
                        isLoopSelectMode = false,
                        transposeState = initialTranspose,
                        showTransposeSheet = false,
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
    // Zoom manuel compact (60 %..180 %, SVG-only sans coupure audio)
    // -------------------------------------------------------------------------

    fun setZoomScale(scale: Float) {
        val clamped = ((scale * 100f).roundToInt() / 100f).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        if (kotlin.math.abs(clamped - _uiState.value.zoomScale) < 0.01f) return
        _uiState.update { it.copy(zoomScale = clamped) }
        viewportEngine.setZoom(clamped)
    }

    fun zoomIn() = setZoomScale(_uiState.value.zoomScale + ZOOM_STEP)

    fun zoomOut() = setZoomScale(_uiState.value.zoomScale - ZOOM_STEP)

    fun resetZoom() = setZoomScale(1.0f)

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

    fun onTrackVisibilityToggled(trackIndex: Int) {
        val tracks = _uiState.value.tracks
        if (trackIndex !in tracks.indices) return
        val currentHidden = _uiState.value.hiddenTrackIndices
        val nextHidden = if (trackIndex in currentHidden) {
            currentHidden - trackIndex
        } else {
            // Never allow hiding the last visible track
            if (currentHidden.size >= tracks.size - 1) return
            currentHidden + trackIndex
        }
        _uiState.update { it.copy(hiddenTrackIndices = nextHidden) }
        applySelectivePartFilter(nextHidden)
    }

    private fun applySelectivePartFilter(hiddenIndices: Set<Int>) {
        val fullXml = activeFullMusicXml ?: baseCanonicalMusicXml ?: return
        val tracks = _uiState.value.tracks
        val viewport = viewportEngine as? VerovioViewportEngine ?: return

        if (hiddenIndices.isEmpty() || tracks.size <= 1) {
            viewport.setDisplayMusicXml(null)
            return
        }

        viewModelScope.launch(Dispatchers.Default) {
            val filtered = computeFilteredDisplayXml(fullXml, tracks, hiddenIndices)
            viewport.setDisplayMusicXml(if (filtered == fullXml) null else filtered)
        }
    }

    private fun computeFilteredDisplayXml(
        fullXml: String,
        tracks: List<ScoreTrackInfo>,
        hiddenIndices: Set<Int>
    ): String {
        // Group track indices by MusicXML partId to distinguish multi-part scores from multi-staff piano parts
        val partGroups = tracks.indices.groupBy { idx ->
            tracks[idx].partId.ifBlank { "P${idx + 1}" }
        }
        val visiblePartIds = mutableSetOf<String>()
        val visibleStavesByPartId = mutableMapOf<String, Set<Int>>()

        for ((partId, indices) in partGroups) {
            val visibleIndices = indices.filter { it !in hiddenIndices }
            if (visibleIndices.isEmpty()) continue
            visiblePartIds.add(partId)
            if (indices.size > 1 && visibleIndices.size < indices.size) {
                // Multi-staff part (e.g. piano 2 staves): map local track order to 1-based staff numbers
                visibleStavesByPartId[partId] = visibleIndices.map { indices.indexOf(it) + 1 }.toSet()
            }
        }
        return MusicXmlPartFilter.filter(
            xml = fullXml,
            visiblePartIds = visiblePartIds,
            visibleStavesByPartId = visibleStavesByPartId
        )
    }

    fun resetMixer() {
        val reset = _uiState.value.trackMixerStates.map {
            it.copy(slider01 = 1.0f, muted = false, pan = 0.0f, midiProgramOverride = null)
        }
        _uiState.update {
            it.copy(
                trackMixerStates = reset,
                focusMode = FocusModeState.None,
                hiddenTrackIndices = emptySet()
            )
        }
        (viewportEngine as? VerovioViewportEngine)?.setDisplayMusicXml(null)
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
            val safeIdx = measureIndex.coerceIn(0, (doc.measureCount - 1).coerceAtLeast(0))
            val cancelled = prevPending != null && next.pendingStartMeasure == null && prevPending == safeIdx
            val completed = prevPending != null && !cancelled && next.activeLoop != null
            // Re-tapping A deselects A while staying in loop selection mode so user can pick another measure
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
        val pendingA = next.pendingStartMeasure
        val highlightRange = when {
            pendingA != null -> LoopRange(
                startMeasureIndex = pendingA,
                endMeasureIndex = pendingA,
                label = "A"
            )
            else -> active
        }
        viewportEngine.setHighlightedLoop(highlightRange)
        val viewport = viewportEngine as? VerovioViewportEngine
        if (pendingA == null && active != null && viewport != null) {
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

    // -------------------------------------------------------------------------
    // Lot 3 : Transposition Helper Organologique & Tessiture (ADR-016)
    // -------------------------------------------------------------------------

    fun setShowTransposeSheet(show: Boolean) {
        if (show) {
            // Pré-cibler automatiquement la piste en Focus/Solo si active
            val focusedIdx = when (val fm = _uiState.value.focusMode) {
                is FocusModeState.Focus -> fm.trackIndex
                is FocusModeState.Solo -> fm.trackIndex
                FocusModeState.None -> null
            }
            val focusedPartId = focusedIdx?.let { _uiState.value.tracks.getOrNull(it)?.partId }
            val current = _uiState.value.transposeState
            val targetPartId = focusedPartId
                ?.takeIf { id -> _uiState.value.tracks.any { it.partId == id && !it.isPercussion } }
                ?: current.selectedPartId
            if (targetPartId != null && targetPartId != current.selectedPartId) {
                onTransposePartSelected(targetPartId)
            } else {
                refreshTransposePreview(current)
            }
        }
        _uiState.update { it.copy(showTransposeSheet = show) }
    }

    fun onTransposeTabSelected(tab: TransposeTab) {
        val next = _uiState.value.transposeState.copy(activeTab = tab)
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun onTransposePartSelected(partId: String) {
        val baseXml = baseCanonicalMusicXml ?: return
        val doc = _uiState.value.scoreDocument ?: return
        val track = doc.tracks.firstOrNull { it.partId == partId }
            ?: _uiState.value.tracks.firstOrNull { it.partId == partId }
            ?: return
        val transposeChrom = runCatching {
            MusicXmlTransposer.readInitialTransposeChromatic(baseXml, partId)
        }.getOrDefault(0)
        val detected = InstrumentCatalog.autoDetectSourceInstrument(
            partName = track.name,
            clefSign = track.clefSign,
            clefLine = track.clefLine,
            transposeChromatic = transposeChrom,
            midiProgram = track.midiProgram
        )
        val next = _uiState.value.transposeState.copy(
            selectedPartId = partId,
            sourceInstrument = detected,
            targetInstrument = detected,
            octaveShift = 0
        )
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun onTransposeSearchChanged(query: String) {
        _uiState.update { it.copy(transposeState = it.transposeState.copy(searchQuery = query)) }
    }

    fun onTransposeTargetSelected(instrument: InstrumentProfile) {
        val next = _uiState.value.transposeState.copy(targetInstrument = instrument)
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun onToggleFavoriteInstrument(instrumentId: String) {
        _uiState.update { state ->
            val currentFavs = state.transposeState.favoriteInstrumentIds
            val updatedFavs = if (instrumentId in currentFavs) currentFavs - instrumentId else currentFavs + instrumentId
            state.copy(transposeState = state.transposeState.copy(favoriteInstrumentIds = updatedFavs))
        }
    }

    fun onTransposeOctaveShiftChanged(octaveShift: Int) {
        val clamped = octaveShift.coerceIn(-1, 1)
        val next = _uiState.value.transposeState.copy(octaveShift = clamped)
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun onGlobalSemitonesChanged(semitones: Int) {
        val clamped = semitones.coerceIn(-12, 12)
        val next = _uiState.value.transposeState.copy(globalSemitones = clamped)
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun onEnharmonicPreferenceChanged(preference: EnharmonicPreference) {
        val next = _uiState.value.transposeState.copy(enharmonicPreference = preference)
        _uiState.update { it.copy(transposeState = next) }
        refreshTransposePreview(next)
    }

    fun applyTranspose() {
        val baseXml = baseCanonicalMusicXml ?: return
        val ts = _uiState.value.transposeState
        val options = ScoreDisplayOptions(sheetTheme = _uiState.value.sheetTheme)

        val isNoOp = when (ts.activeTab) {
            TransposeTab.INSTRUMENT ->
                ts.targetInstrument.id == ts.sourceInstrument.id && ts.octaveShift == 0
            TransposeTab.GLOBAL -> ts.globalSemitones == 0
        }
        if (isNoOp) {
            resetTranspose()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, showTransposeSheet = false) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val mode = when (ts.activeTab) {
                        TransposeTab.INSTRUMENT -> TransposeMode.Instrument(
                            targetPartId = ts.selectedPartId ?: "",
                            sourceInstrument = ts.sourceInstrument,
                            targetInstrument = ts.targetInstrument,
                            octaveShift = ts.octaveShift
                        )
                        TransposeTab.GLOBAL -> TransposeMode.Global(ts.globalSemitones)
                    }
                    MusicXmlTransposer.transpose(baseXml, mode, ts.enharmonicPreference)
                }
            }
            result.onSuccess { tr ->
                activeFullMusicXml = tr.xml
                val opts = options.copy(zoomScale = _uiState.value.zoomScale)
                viewportEngine.loadMusicXml(tr.xml, opts)
                val hidden = _uiState.value.hiddenTrackIndices
                if (hidden.isNotEmpty()) {
                    applySelectivePartFilter(hidden)
                }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        transposeState = state.transposeState.copy(
                            isActive = true,
                            previewSourceKeyFifths = tr.sourceKeyFifths,
                            previewTargetKeyFifths = tr.targetKeyFifths,
                            previewDeltaSemitones = tr.deltaSemitones,
                            previewTessitura = tr.tessituraReport ?: state.transposeState.previewTessitura
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Transpose failed") }
            }
        }
    }

    fun resetTranspose() {
        val baseXml = baseCanonicalMusicXml ?: return
        activeFullMusicXml = baseXml
        val options = ScoreDisplayOptions(
            sheetTheme = _uiState.value.sheetTheme,
            zoomScale = _uiState.value.zoomScale
        )
        viewportEngine.loadMusicXml(baseXml, options)
        val hidden = _uiState.value.hiddenTrackIndices
        if (hidden.isNotEmpty()) {
            applySelectivePartFilter(hidden)
        }
        val reset = _uiState.value.transposeState.copy(
            targetInstrument = _uiState.value.transposeState.sourceInstrument,
            octaveShift = 0,
            globalSemitones = 0,
            isActive = false
        )
        _uiState.update {
            it.copy(
                showTransposeSheet = false,
                transposeState = reset
            )
        }
        refreshTransposePreview(reset)
    }

    private fun buildInitialTransposeState(
        doc: ScoreDocument,
        canonicalXml: String,
        tracks: List<ScoreTrackInfo>,
        favorites: Set<String>
    ): TransposeUiState {
        val firstMelodic = tracks.firstOrNull { !it.isPercussion } ?: tracks.firstOrNull()
        val partId = firstMelodic?.partId
        val srcKeyFifths = doc.parts.firstOrNull()?.measures?.firstNotNullOfOrNull { it.keyFifths } ?: 0
        val transposeChrom = if (partId != null) {
            runCatching { MusicXmlTransposer.readInitialTransposeChromatic(canonicalXml, partId) }.getOrDefault(0)
        } else 0
        val detected = if (firstMelodic != null) {
            InstrumentCatalog.autoDetectSourceInstrument(
                partName = firstMelodic.name,
                clefSign = firstMelodic.clefSign,
                clefLine = firstMelodic.clefLine,
                transposeChromatic = transposeChrom,
                midiProgram = firstMelodic.midiProgram
            )
        } else {
            InstrumentCatalog.CONCERT_PIANO
        }
        return TransposeUiState(
            selectedPartId = partId,
            sourceInstrument = detected,
            targetInstrument = detected,
            favoriteInstrumentIds = favorites,
            previewSourceKeyFifths = srcKeyFifths,
            previewTargetKeyFifths = srcKeyFifths
        )
    }

    private fun refreshTransposePreview(ts: TransposeUiState) {
        val baseXml = baseCanonicalMusicXml ?: return
        val doc = _uiState.value.scoreDocument ?: return
        val srcKey = doc.parts.firstOrNull { it.info.partId == ts.selectedPartId }
            ?.measures?.firstNotNullOfOrNull { it.keyFifths }
            ?: doc.parts.firstOrNull()?.measures?.firstNotNullOfOrNull { it.keyFifths }
            ?: 0

        val (deltaSt, deltaDiat) = when (ts.activeTab) {
            TransposeTab.INSTRUMENT -> (
                ts.targetInstrument.writtenOffsetSemitones - ts.sourceInstrument.writtenOffsetSemitones + ts.octaveShift * 12
                ) to (
                ts.targetInstrument.writtenOffsetDiatonic - ts.sourceInstrument.writtenOffsetDiatonic + ts.octaveShift * 7
                )
            TransposeTab.GLOBAL -> PitchMath.intervalForSemitones(ts.globalSemitones, ts.enharmonicPreference)
        }
        val rawTargetFifths = srcKey + PitchMath.fifthsDelta(deltaSt, deltaDiat)
        val (normTargetFifths, _) = PitchMath.normalizeKeyFifths(rawTargetFifths, ts.enharmonicPreference)

        viewModelScope.launch(Dispatchers.Default) {
            val report = if (ts.activeTab == TransposeTab.INSTRUMENT && ts.selectedPartId != null) {
                val notes = cachedConcertNotesByPartId[ts.selectedPartId]
                    ?: MusicXmlTransposer.extractConcertNotesForPart(
                        xml = baseXml,
                        partId = ts.selectedPartId,
                        fallbackWrittenOffsetSemitones = ts.sourceInstrument.writtenOffsetSemitones
                    ).also { extracted ->
                        cachedConcertNotesByPartId = cachedConcertNotesByPartId + (ts.selectedPartId to extracted)
                    }
                TessituraAnalyzer.analyze(notes, ts.targetInstrument, ts.octaveShift)
            } else {
                null
            }
            _uiState.update { state ->
                state.copy(
                    transposeState = state.transposeState.copy(
                        previewSourceKeyFifths = srcKey,
                        previewTargetKeyFifths = normTargetFifths,
                        previewDeltaSemitones = deltaSt,
                        previewTessitura = report
                    )
                )
            }
        }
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

    companion object {
        const val MIN_ZOOM_SCALE = 0.60f
        const val MAX_ZOOM_SCALE = 1.80f
        const val ZOOM_STEP = 0.15f
    }
}
