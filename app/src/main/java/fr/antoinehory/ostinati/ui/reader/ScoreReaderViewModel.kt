package fr.antoinehory.ostinati.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostinati.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostinati.data.engine.verovio.VerovioViewportEngine
import fr.antoinehory.ostinati.data.nearby.NearbySyncState
import fr.antoinehory.ostinati.data.repository.LibraryRepository
import fr.antoinehory.ostinati.data.storage.SoundFontEntry
import fr.antoinehory.ostinati.data.storage.SoundFontImportResult
import fr.antoinehory.ostinati.data.storage.SoundFontStorage
import fr.antoinehory.ostinati.data.storage.SoundFontValidationError
import fr.antoinehory.ostinati.domain.mixer.FocusModeState
import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.mixer.activeTrackIndices
import fr.antoinehory.ostinati.domain.model.ImportWarning
import fr.antoinehory.ostinati.domain.model.LibraryScore
import fr.antoinehory.ostinati.domain.model.LoopRange
import fr.antoinehory.ostinati.domain.model.PracticePreset
import fr.antoinehory.ostinati.domain.model.PracticeStatsTracker
import fr.antoinehory.ostinati.domain.model.RehearsalSection
import fr.antoinehory.ostinati.domain.model.ScoreDisplayOptions
import fr.antoinehory.ostinati.domain.model.ScoreDocument
import fr.antoinehory.ostinati.domain.model.ScoreFormat
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.model.Setlist
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.theme.AccentContrast
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.music.InstrumentCatalog
import fr.antoinehory.ostinati.domain.music.InstrumentProfile
import fr.antoinehory.ostinati.domain.music.MusicXmlPartFilter
import fr.antoinehory.ostinati.domain.music.MusicXmlTransposer
import fr.antoinehory.ostinati.domain.music.PitchMath
import fr.antoinehory.ostinati.domain.music.TessituraAnalyzer
import fr.antoinehory.ostinati.domain.music.TessituraReport
import fr.antoinehory.ostinati.domain.music.TransposeMode
import fr.antoinehory.ostinati.domain.parser.MuseScoreParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlParser
import fr.antoinehory.ostinati.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostinati.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostinati.domain.parser.XmlTextDecoder
import fr.antoinehory.ostinati.domain.playback.LoopController
import fr.antoinehory.ostinati.domain.playback.LoopState
import fr.antoinehory.ostinati.domain.playback.MidiExpressionProcessor
import fr.antoinehory.ostinati.domain.playback.PlaybackStatus
import fr.antoinehory.ostinati.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostinati.domain.playback.ScoreLoadingStage
import fr.antoinehory.ostinati.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostinati.domain.playback.ScoreViewportEngine
import fr.antoinehory.ostinati.domain.playback.SpeedTrainerConfig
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
    val loadingStage: ScoreLoadingStage = ScoreLoadingStage.IDLE,
    val isLayoutReady: Boolean = false,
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
    val hiddenTrackIndices: Set<Int> = emptySet(),
    val autoHideOtherTracksOnFocus: Boolean = false,
    // Lot 4 : Confort pupitre, Room preset & Setlist N+1
    val activeScoreId: String? = null,
    val isTouchLocked: Boolean = false,
    val isFullscreen: Boolean = false,
    val isEcoDimmed: Boolean = false,
    val setlistQueue: List<LibraryScore> = emptyList(),
    val currentSetlistIndex: Int = -1,
    val preloadedNextTitle: String? = null,
    val showSetlistPanel: Boolean = false,
    val currentMeasureIndex: Int = 0,
    // Lot 9.4 & 9.5 : Modale affichage, noms d'instruments, mixeur rapide & couleur accent
    val showDisplaySheet: Boolean = false,
    val defaultStaffLabelsMode: StaffLabelsMode = StaffLabelsMode.ALL_SYSTEMS,
    val staffLabelsModeOverride: StaffLabelsMode? = null,
    val quickMixerTrackIndex: Int? = null,
    val accentColorArgb: Int = AccentContrast.DEFAULT_LIMETINE_ARGB,
    // Lot 10.3 : expression MIDI (articulations / notes piquées)
    val midiArticulationsEnabled: Boolean = true
) {
    val effectiveStaffLabelsMode: StaffLabelsMode
        get() = staffLabelsModeOverride ?: defaultStaffLabelsMode
    val baseTempoBpm: Int get() = scoreDocument?.defaultTempoBpm ?: 120
    val effectiveTempoBpm: Int get() = (baseTempoBpm * tempoRatio).roundToInt().coerceAtLeast(20)
    val activeLoop: LoopRange? get() = loopState.activeLoop
    val hasPrevInSetlist: Boolean get() = setlistQueue.isNotEmpty() && currentSetlistIndex > 0
    val hasNextInSetlist: Boolean get() = setlistQueue.isNotEmpty() && currentSetlistIndex in 0 until setlistQueue.lastIndex
    val allTracksHidden: Boolean get() = tracks.isNotEmpty() && hiddenTrackIndices.size >= tracks.size
}

/**
 * ViewModel du lecteur de partition (Lots 1, 2, 3 & 4).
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
    private val statsTracker = PracticeStatsTracker()
    private var soundFontStorage: SoundFontStorage? = null
    private var libraryRepository: LibraryRepository? = null
    private var openScoreJob: Job? = null
    private var jumpToLoopStartOnNextPlay: Boolean = false
    private var speedTrainerWatchJob: Job? = null
    private var presetSaveJob: Job? = null
    private var preloadNextJob: Job? = null
    private var preloadedNext: Pair<String, Pair<ScoreDocument, String>>? = null
    private var baseCanonicalMusicXml: String? = null
    private var activeFullMusicXml: String? = null
    private var cachedConcertNotesByPartId: Map<String, List<Pair<Int, Int>>> = emptyMap()

    init {
        viewModelScope.launch {
            viewportEngine.loadingStage.collect { stage ->
                _uiState.update { it.copy(loadingStage = stage) }
            }
        }
        viewModelScope.launch {
            viewportEngine.layoutReady.collect { ready ->
                _uiState.update { it.copy(isLayoutReady = ready) }
            }
        }
        viewModelScope.launch {
            audioEngine.playbackState.collect { engineStatus ->
                if (_uiState.value.scoreDocument != null && engineStatus != PlaybackStatus.IDLE) {
                    _uiState.update { it.copy(playbackStatus = engineStatus) }
                }
                if (engineStatus == PlaybackStatus.PLAYING) {
                    statsTracker.onPlay(System.currentTimeMillis())
                    startSpeedTrainerWatcher()
                } else {
                    stopSpeedTrainerWatcher()
                    if (engineStatus == PlaybackStatus.PAUSED || engineStatus == PlaybackStatus.READY) {
                        flushStats(reachedEnd = false)
                    } else if (engineStatus == PlaybackStatus.ENDED) {
                        flushStats(reachedEnd = true)
                    }
                }
            }
        }
        viewModelScope.launch {
            audioEngine.audioTracks.collect { audioTracks ->
                val currentState = _uiState.value
                val doc = currentState.scoreDocument ?: return@collect
                if (audioTracks.isEmpty()) return@collect

                val resolvedTracks = MixerGainCalculator.resolveMixerTracks(doc.tracks, audioTracks)
                Log.i(
                    "OstinatiTrackSyncDiag",
                    "docTracks=${doc.tracks.size} resolvedTracks=${resolvedTracks.size} audioTracks=${audioTracks.size}"
                )
                val previousByIndex = currentState.trackMixerStates.associateBy { it.trackIndex }
                val alignedMixerStates = resolvedTracks.mapIndexed { idx, _ ->
                    previousByIndex[idx]?.copy(trackIndex = idx)
                        ?: TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false, pan = 0.0f)
                }
                val validIndices = alignedMixerStates.indices.toSet()
                val safeFocusMode = when (val fm = currentState.focusMode) {
                    FocusModeState.None -> FocusModeState.None
                    is FocusModeState.Focus -> {
                        val kept = fm.trackIndices.intersect(validIndices)
                        if (kept.isEmpty()) FocusModeState.None else fm.copy(trackIndices = kept)
                    }
                    is FocusModeState.Solo -> {
                        val kept = fm.trackIndices.intersect(validIndices)
                        if (kept.isEmpty()) FocusModeState.None else fm.copy(trackIndices = kept)
                    }
                }
                _uiState.update {
                    it.copy(
                        tracks = resolvedTracks,
                        trackMixerStates = alignedMixerStates,
                        focusMode = safeFocusMode
                    )
                }
                pushMixerToAudio(alignedMixerStates, safeFocusMode, resolvedTracks)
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

    fun attachLibraryRepository(repository: LibraryRepository) {
        libraryRepository = repository
    }

    /** Ouvre une partition depuis la bibliothèque Room en restaurant son [PracticePreset]. */
    fun openLibraryScore(score: LibraryScore, clearSetlist: Boolean = true) {
        val repo = libraryRepository ?: return
        if (clearSetlist) {
            preloadNextJob?.cancel()
            preloadedNext = null
        }
        flushStats(reachedEnd = false)
        openScoreJob?.cancel()
        audioEngine.stop()
        viewportEngine.resetForLoading()
        openScoreJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingStage = ScoreLoadingStage.READING_FILE,
                    isLayoutReady = false,
                    errorMessage = null,
                    isEcoDimmed = false,
                    scoreDocument = null
                )
            }
            val preloaded = preloadedNext?.takeIf { it.first == score.id }?.second
            val parsedResult = if (preloaded != null) {
                Result.success(preloaded)
            } else {
                repo.parseStoredScore(score)
            }
            parsedResult.onSuccess { (doc, canonicalXml) ->
                applyLoadedScore(
                    scoreId = score.id,
                    doc = doc,
                    canonicalXml = canonicalXml,
                    preset = score.preset,
                    setlistQueue = if (clearSetlist) emptyList() else _uiState.value.setlistQueue,
                    setlistIndex = if (clearSetlist) -1 else _uiState.value.currentSetlistIndex
                )
                preloadNextInSetlistIfAny()
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Load failed") }
            }
        }
    }

    /**
     * Applique un état de synchronisation pupitre reçu du Chef via Nearby.
     * Si [targetScore] diffère de la partition ouverte, elle est chargée avant de sauter
     * à la mesure, d'appliquer la boucle A/B et d'ajuster le tempo.
     */
    fun applyNearbySync(syncState: NearbySyncState, targetScore: LibraryScore?) {
        val needsOpen = targetScore != null && targetScore.id != _uiState.value.activeScoreId
        if (needsOpen) {
            val repo = libraryRepository ?: return
            flushStats(reachedEnd = false)
            openScoreJob?.cancel()
            audioEngine.stop()
            viewportEngine.resetForLoading()
            openScoreJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        loadingStage = ScoreLoadingStage.READING_FILE,
                        isLayoutReady = false,
                        errorMessage = null,
                        isEcoDimmed = false,
                        scoreDocument = null
                    )
                }
                repo.parseStoredScore(targetScore).onSuccess { (doc, canonicalXml) ->
                    applyLoadedScore(
                        scoreId = targetScore.id,
                        doc = doc,
                        canonicalXml = canonicalXml,
                        preset = targetScore.preset,
                        setlistQueue = emptyList(),
                        setlistIndex = -1
                    )
                    applySyncControls(syncState)
                }.onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Load failed") }
                }
            }
        } else {
            applySyncControls(syncState)
        }
    }

    private fun applySyncControls(syncState: NearbySyncState) {
        if (_uiState.value.scoreDocument == null) return
        setTempoRatio((syncState.tempoPercent / 100f).coerceIn(0.25f, 2.0f))
        val start = syncState.loopStartMeasure
        val end = syncState.loopEndMeasure
        if (start != null && end != null) {
            setLoopMeasures(start, end)
        } else {
            clearLoop()
        }
        val targetMs = (viewportEngine as? VerovioViewportEngine)?.measureStartTimeMs(syncState.measureIndex) ?: 0L
        audioEngine.seekToTimeMs(targetMs)
    }

    /** Lance une Setlist ordonnée sur le pupitre avec préchargement en arrière-plan de N+1. */
    fun openSetlist(setlist: Setlist, startIndex: Int = 0) {
        val queue = setlist.items.map { it.score }
        if (queue.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, queue.lastIndex)
        _uiState.update {
            it.copy(
                setlistQueue = queue,
                currentSetlistIndex = safeIdx,
                preloadedNextTitle = null
            )
        }
        openLibraryScore(queue[safeIdx], clearSetlist = false)
    }

    fun openSetlistAtIndex(index: Int) {
        val queue = _uiState.value.setlistQueue
        if (index !in queue.indices) return
        savePresetNow()
        audioEngine.stop()
        _uiState.update { it.copy(currentSetlistIndex = index) }
        openLibraryScore(queue[index], clearSetlist = false)
    }

    fun openNextInSetlist() {
        if (_uiState.value.hasNextInSetlist) {
            openSetlistAtIndex(_uiState.value.currentSetlistIndex + 1)
        }
    }

    fun openPreviousInSetlist() {
        if (_uiState.value.hasPrevInSetlist) {
            openSetlistAtIndex(_uiState.value.currentSetlistIndex - 1)
        }
    }

    fun toggleSetlistPanel() {
        _uiState.update { it.copy(showSetlistPanel = !it.showSetlistPanel) }
    }

    private fun preloadNextInSetlistIfAny() {
        val state = _uiState.value
        val repo = libraryRepository ?: return
        val nextIdx = state.currentSetlistIndex + 1
        val nextScore = state.setlistQueue.getOrNull(nextIdx) ?: run {
            preloadedNext = null
            _uiState.update { it.copy(preloadedNextTitle = null) }
            return
        }
        if (preloadedNext?.first == nextScore.id) {
            _uiState.update { it.copy(preloadedNextTitle = nextScore.title) }
            return
        }
        preloadNextJob?.cancel()
        preloadNextJob = viewModelScope.launch(Dispatchers.IO) {
            repo.parseStoredScore(nextScore).onSuccess { parsed ->
                preloadedNext = nextScore.id to parsed
                _uiState.update { it.copy(preloadedNextTitle = nextScore.title) }
            }
        }
    }

    private fun applyLoadedScore(
        scoreId: String?,
        doc: ScoreDocument,
        canonicalXml: String,
        preset: PracticePreset,
        setlistQueue: List<LibraryScore>,
        setlistIndex: Int
    ) {
        baseCanonicalMusicXml = canonicalXml
        activeFullMusicXml = canonicalXml
        cachedConcertNotesByPartId = emptyMap()

        val resolvedTracks = MixerGainCalculator.resolveMixerTracks(doc.tracks, emptyList())
        val savedByIdx = preset.trackMixerStates.associateBy { it.trackIndex }
        val initialTracks = resolvedTracks.mapIndexed { idx, _ ->
            savedByIdx[idx]?.copy(trackIndex = idx)
                ?: TrackMixerState(trackIndex = idx, slider01 = 1.0f, muted = false, pan = 0.0f)
        }
        val savedFocusIndices = preset.focusTrackIndices
            .ifEmpty { preset.focusTrackIndex?.let(::listOf).orEmpty() }
            .filter { it in initialTracks.indices }
            .toSet()
        val focusMode = when (preset.focusModeType) {
            "FOCUS" -> if (savedFocusIndices.isNotEmpty()) {
                FocusModeState.Focus(savedFocusIndices, preset.focusDuckDb)
            } else FocusModeState.None
            "SOLO" -> if (savedFocusIndices.isNotEmpty()) {
                FocusModeState.Solo(savedFocusIndices)
            } else FocusModeState.None
            else -> FocusModeState.None
        }
        val safeHidden = preset.hiddenTrackIndices.filter { it in initialTracks.indices }.toSet()
        val effectiveLabels = preset.staffLabelsMode ?: _uiState.value.defaultStaffLabelsMode

        val options = ScoreDisplayOptions(
            sheetTheme = preset.sheetTheme,
            accentArgb = _uiState.value.accentColorArgb,
            zoomScale = preset.zoomScale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE),
            staffLabelsMode = effectiveLabels
        )
        val filteredDisplayXml = if (
            (safeHidden.isNotEmpty() && safeHidden.size < resolvedTracks.size && resolvedTracks.size > 1) ||
            effectiveLabels != StaffLabelsMode.ALL_SYSTEMS
        ) {
            val f = computeFilteredDisplayXml(canonicalXml, resolvedTracks, safeHidden, effectiveLabels)
            if (f == canonicalXml) null else f
        } else null

        val vp = viewportEngine
        if (vp is VerovioViewportEngine) {
            vp.loadMusicXml(canonicalXml, options, filteredDisplayXml)
        } else {
            vp.loadMusicXml(canonicalXml, options)
        }
        statsTracker.startSession(scoreId)

        val initialTranspose = buildInitialTransposeState(
            doc, canonicalXml, resolvedTracks, _uiState.value.transposeState.favoriteInstrumentIds
        )
        loopController.clearLoop()
        loopController.setManualTempoRatio(preset.tempoRatio)
        preset.namedLoops.forEach { nl ->
            loopController.setLoopMeasures(nl.range.startMeasureIndex, nl.range.endMeasureIndex, totalMeasures = doc.measureCount)
            loopController.saveActiveLoop(nl.id, nl.name)
        }
        val loopSt = if (preset.activeLoopStart != null && preset.activeLoopEnd != null) {
            loopController.setLoopMeasures(preset.activeLoopStart, preset.activeLoopEnd, totalMeasures = doc.measureCount)
        } else {
            loopController.clearLoop()
        }

        audioEngine.setTempoRatio(preset.tempoRatio)
        audioEngine.setMetronomeVolume(preset.metronomeVolume)
        audioEngine.setCountInBars(preset.countInBars)

        _uiState.update {
            it.copy(
                isLoading = false,
                activeScoreId = scoreId,
                scoreDocument = doc,
                sheetTheme = preset.sheetTheme,
                warnings = doc.warnings,
                tracks = resolvedTracks,
                trackMixerStates = initialTracks,
                focusMode = focusMode,
                focusDuckDb = preset.focusDuckDb,
                autoHideOtherTracksOnFocus = preset.autoHideOtherTracksOnFocus,
                hiddenTrackIndices = safeHidden,
                zoomScale = preset.zoomScale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE),
                tempoRatio = preset.tempoRatio,
                metronomeVolume = preset.metronomeVolume,
                countInBars = preset.countInBars,
                loopState = loopSt,
                isLoopSelectMode = false,
                transposeState = initialTranspose,
                showTransposeSheet = false,
                showMixerSheet = false,
                showLoopSheet = false,
                playbackStatus = PlaybackStatus.READY,
                errorMessage = null,
                setlistQueue = setlistQueue,
                currentSetlistIndex = setlistIndex,
                currentMeasureIndex = preset.lastMeasureIndex.coerceIn(0, (doc.measureCount - 1).coerceAtLeast(0)),
                staffLabelsModeOverride = preset.staffLabelsMode,
                showDisplaySheet = false,
                quickMixerTrackIndex = null
            )
        }
        pushMixerToAudio(initialTracks, focusMode)
        applyLoopState(loopSt)
    }

    /** Ferme le lecteur en sauvegardant le preset courant et en mettant en pause l'audio. */
    fun closeReader() {
        flushStats(reachedEnd = false)
        statsTracker.clear()
        savePresetNow()
        openScoreJob?.cancel()
        jumpToLoopStartOnNextPlay = false
        audioEngine.pause()
        viewportEngine.resetForLoading()
        _uiState.update {
            it.copy(
                playbackStatus = if (it.scoreDocument != null) PlaybackStatus.PAUSED else PlaybackStatus.IDLE,
                isTouchLocked = false,
                isFullscreen = false,
                isEcoDimmed = false,
                showSetlistPanel = false,
                showDisplaySheet = false,
                quickMixerTrackIndex = null
            )
        }
    }

    private fun flushStats(reachedEnd: Boolean) {
        val repo = libraryRepository ?: return
        val delta = statsTracker.flush(System.currentTimeMillis(), reachedEnd = reachedEnd) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.recordPlayStats(
                scoreId = delta.scoreId,
                incrementPlayCount = delta.incrementPlayCount,
                addedPracticeSec = delta.addedPracticeSec,
                playedAt = delta.timestampMs
            )
        }
    }

    fun updateActiveScoreMetadata(
        title: String,
        composer: String,
        groupTag: String,
        instrumentsSummary: String
    ) {
        val scoreId = _uiState.value.activeScoreId ?: return
        val repo = libraryRepository ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                scoreDocument = state.scoreDocument?.copy(
                    title = cleanTitle,
                    composer = composer.trim()
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateScoreMetadata(scoreId, cleanTitle, composer, groupTag, instrumentsSummary)
        }
    }

    fun setShowDisplaySheet(show: Boolean) {
        _uiState.update { it.copy(showDisplaySheet = show) }
    }

    fun setGlobalStaffLabelsMode(mode: StaffLabelsMode) {
        if (_uiState.value.defaultStaffLabelsMode == mode) return
        _uiState.update { it.copy(defaultStaffLabelsMode = mode) }
        if (_uiState.value.staffLabelsModeOverride == null && _uiState.value.scoreDocument != null) {
            applySelectivePartFilter(_uiState.value.hiddenTrackIndices)
        }
    }

    fun setScoreStaffLabelsMode(mode: StaffLabelsMode?) {
        if (_uiState.value.staffLabelsModeOverride == mode) return
        _uiState.update { it.copy(staffLabelsModeOverride = mode) }
        applySelectivePartFilter(_uiState.value.hiddenTrackIndices)
        schedulePresetSave()
    }

    fun setAccentColorArgb(argb: Int) {
        val opaque = argb or (0xFF shl 24)
        if (_uiState.value.accentColorArgb == opaque) return
        _uiState.update { it.copy(accentColorArgb = opaque) }
        viewportEngine.setTheme(_uiState.value.sheetTheme, opaque)
    }

    fun setMidiArticulationsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(midiArticulationsEnabled = enabled) }
    }

    /**
     * Post-traitement MIDI pur Kotlin (Lot 10.3) appliqué au flux généré par Verovio avant
     * chargement dans `TsfNativeAudioEngine`. Ne décale jamais les `NOTE_ON` des notes principales.
     */
    fun postProcessMidi(rawMidi: ByteArray): ByteArray {
        val state = _uiState.value
        val doc = state.scoreDocument ?: return rawMidi
        return MidiExpressionProcessor.process(
            midiBytes = rawMidi,
            document = doc,
            options = MidiExpressionProcessor.Options(
                articulationsEnabled = state.midiArticulationsEnabled,
                ornamentsEnabled = true,
                tempoRatio = state.tempoRatio
            )
        )
    }

    fun onTrackHeaderLongPressed(visibleStaffIndex: Int) {
        if (_uiState.value.isTouchLocked) return
        val tracks = _uiState.value.tracks
        val hidden = _uiState.value.hiddenTrackIndices
        val visibleTrackIndices = tracks.indices.filter { it !in hidden }
        val resolved = visibleTrackIndices.getOrNull(visibleStaffIndex) ?: return
        _uiState.update { it.copy(quickMixerTrackIndex = resolved) }
    }

    fun dismissTrackQuickMixer() {
        _uiState.update { it.copy(quickMixerTrackIndex = null) }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun setFullscreen(enabled: Boolean) {
        if (_uiState.value.isFullscreen == enabled) return
        _uiState.update { it.copy(isFullscreen = enabled) }
    }

    fun toggleTouchLock() {
        _uiState.update { it.copy(isTouchLocked = !it.isTouchLocked) }
    }

    fun setEcoDimmed(dimmed: Boolean) {
        if (_uiState.value.isEcoDimmed == dimmed) return
        _uiState.update { it.copy(isEcoDimmed = dimmed) }
    }

    fun setAutoHideOtherTracksOnFocus(enabled: Boolean) {
        _uiState.update { it.copy(autoHideOtherTracksOnFocus = enabled) }
        if (enabled) {
            val activeSet = _uiState.value.focusMode.activeTrackIndices()
            if (activeSet.isNotEmpty()) {
                applyFocusVoiceOnlyVisibility(activeSet)
            }
        }
        schedulePresetSave()
    }

    /** Bascule 1 tap `Toutes / Voix en Focus` depuis `MixerSheet`. */
    fun toggleFocusVoiceVisibility(voiceOnly: Boolean) {
        if (!voiceOnly) {
            _uiState.update { it.copy(hiddenTrackIndices = emptySet()) }
            applySelectivePartFilter(emptySet())
        } else {
            val activeSet = _uiState.value.focusMode.activeTrackIndices()
            if (activeSet.isEmpty()) return
            applyFocusVoiceOnlyVisibility(activeSet)
        }
        schedulePresetSave()
    }

    private fun applyFocusVoiceOnlyVisibility(activeTrackIndices: Set<Int>) {
        val tracks = _uiState.value.tracks
        val valid = activeTrackIndices.intersect(tracks.indices.toSet())
        if (tracks.size <= 1 || valid.isEmpty()) return
        val hidden = tracks.indices.filter { it !in valid }.toSet()
        _uiState.update { it.copy(hiddenTrackIndices = hidden) }
        applySelectivePartFilter(hidden)
    }

    private fun buildCurrentPreset(): PracticePreset {
        val s = _uiState.value
        val (focusType, focusIndices) = when (val fm = s.focusMode) {
            is FocusModeState.Focus -> "FOCUS" to fm.trackIndices.sorted()
            is FocusModeState.Solo -> "SOLO" to fm.trackIndices.sorted()
            FocusModeState.None -> "NONE" to emptyList()
        }
        return PracticePreset(
            trackMixerStates = s.trackMixerStates,
            focusModeType = focusType,
            focusTrackIndex = focusIndices.firstOrNull(),
            focusTrackIndices = focusIndices,
            focusDuckDb = s.focusDuckDb,
            autoHideOtherTracksOnFocus = s.autoHideOtherTracksOnFocus,
            hiddenTrackIndices = s.hiddenTrackIndices,
            zoomScale = s.zoomScale,
            tempoRatio = s.tempoRatio,
            metronomeVolume = s.metronomeVolume,
            countInBars = s.countInBars,
            activeLoopStart = s.loopState.activeLoop?.startMeasureIndex,
            activeLoopEnd = s.loopState.activeLoop?.endMeasureIndex,
            namedLoops = s.loopState.namedLoops,
            sheetTheme = s.sheetTheme,
            lastMeasureIndex = s.currentMeasureIndex,
            transposePartId = s.transposeState.selectedPartId,
            transposeTargetInstrumentId = s.transposeState.targetInstrument.id,
            transposeOctaveShift = s.transposeState.octaveShift,
            transposeGlobalSemitones = s.transposeState.globalSemitones,
            transposeEnharmonic = s.transposeState.enharmonicPreference,
            transposeActive = s.transposeState.isActive,
            staffLabelsMode = s.staffLabelsModeOverride
        )
    }

    private fun schedulePresetSave() {
        val scoreId = _uiState.value.activeScoreId ?: return
        val repo = libraryRepository ?: return
        presetSaveJob?.cancel()
        presetSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350.milliseconds)
            repo.savePreset(scoreId, buildCurrentPreset())
        }
    }

    private fun savePresetNow() {
        val scoreId = _uiState.value.activeScoreId ?: return
        val repo = libraryRepository ?: return
        presetSaveJob?.cancel()
        val preset = buildCurrentPreset()
        viewModelScope.launch(Dispatchers.IO) {
            repo.savePreset(scoreId, preset)
        }
    }

    fun importFileBytes(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loadingStage = ScoreLoadingStage.READING_FILE,
                    isLayoutReady = false,
                    errorMessage = null
                )
            }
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
                Log.e("OstinatiImport", "Import failed for $fileName", err)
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
        viewportEngine.setTheme(next, _uiState.value.accentColorArgb)
        schedulePresetSave()
    }

    fun togglePlayPause() {
        when (_uiState.value.playbackStatus) {
            PlaybackStatus.PLAYING -> {
                audioEngine.pause()
                syncCurrentMeasureFromAudio()
                _uiState.update { it.copy(playbackStatus = PlaybackStatus.PAUSED) }
            }
            else -> {
                val activeLoop = loopController.state.activeLoop
                val viewport = viewportEngine as? VerovioViewportEngine
                if (activeLoop != null && viewport != null) {
                    val startMs = viewport.measureStartTimeMs(activeLoop.startMeasureIndex)
                    val endMs = resolveLoopEndTimeMs(viewport, activeLoop.endMeasureIndex)
                    val nowMs = audioEngine.currentTimeMsAtomic.get()
                    val status = _uiState.value.playbackStatus
                    if (jumpToLoopStartOnNextPlay ||
                        status == PlaybackStatus.READY ||
                        status == PlaybackStatus.ENDED ||
                        nowMs < startMs ||
                        (endMs > startMs && nowMs >= endMs - 50L)
                    ) {
                        audioEngine.seekToTimeMs(startMs)
                        viewportEngine.syncCursorToTime(startMs, autoScroll = true)
                        _uiState.update { it.copy(currentMeasureIndex = activeLoop.startMeasureIndex) }
                    }
                    jumpToLoopStartOnNextPlay = false
                    audioEngine.play()
                    _uiState.update { it.copy(playbackStatus = PlaybackStatus.PLAYING) }
                } else if (_uiState.value.playbackStatus == PlaybackStatus.ENDED) {
                    rewindToStart()
                } else {
                    audioEngine.play()
                    _uiState.update { it.copy(playbackStatus = PlaybackStatus.PLAYING) }
                }
            }
        }
    }

    private fun syncCurrentMeasureFromAudio() {
        val doc = _uiState.value.scoreDocument ?: return
        val viewport = viewportEngine as? VerovioViewportEngine ?: return
        val nowMs = audioEngine.currentTimeMsAtomic.get()
        if (nowMs <= 0L) return
        val locatedIdx = viewport.locateCursor(
            timeMs = nowMs.toDouble(),
            totalDurationMs = viewport.timemapDurationMs.value.toDouble()
        ).first
        if (locatedIdx >= 0) {
            val clamped = locatedIdx.coerceIn(0, (doc.measureCount - 1).coerceAtLeast(0))
            _uiState.update { it.copy(currentMeasureIndex = clamped) }
        }
    }

    fun rewindToStart() {
        flushStats(reachedEnd = false)
        statsTracker.onRewind()
        stopPlayback()
        _uiState.update { it.copy(currentMeasureIndex = 0) }
        viewportEngine.scrollToMeasure(0, smooth = true)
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
        schedulePresetSave()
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
        schedulePresetSave()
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

    /** Multi-Focus additif (Lot 10.5) : ajoute/retire la piste du set Focus en conservant son fader relatif. */
    fun onTrackFocusTapped(trackIndex: Int) {
        val nextFocus = MixerGainCalculator.nextFocusState(
            current = _uiState.value.focusMode,
            tappedTrackIndex = trackIndex,
            duckDb = _uiState.value.focusDuckDb
        )
        _uiState.update { it.copy(focusMode = nextFocus) }
        pushMixerToAudio(_uiState.value.trackMixerStates, nextFocus)
        if (_uiState.value.autoHideOtherTracksOnFocus) {
            val activeSet = nextFocus.activeTrackIndices()
            if (activeSet.isEmpty()) {
                _uiState.update { it.copy(hiddenTrackIndices = emptySet()) }
                applySelectivePartFilter(emptySet())
            } else {
                applyFocusVoiceOnlyVisibility(activeSet)
            }
        }
        schedulePresetSave()
    }

    /**
     * Multi-Solo additif & orthogonal au Mute (standard DAW / MuseScore — Lot 10.5) :
     * n'écrase jamais `TrackMixerState.muted`. Désactiver tous les `S` restaure exactement
     * les mutes manuels précédents.
     */
    fun onTrackSoloToggled(trackIndex: Int) {
        val nextFocus = MixerGainCalculator.toggleSoloState(_uiState.value.focusMode, trackIndex)
        _uiState.update { it.copy(focusMode = nextFocus) }
        pushMixerToAudio(_uiState.value.trackMixerStates, nextFocus)
        if (_uiState.value.autoHideOtherTracksOnFocus) {
            val activeSet = nextFocus.activeTrackIndices()
            if (activeSet.isEmpty()) {
                _uiState.update { it.copy(hiddenTrackIndices = emptySet()) }
                applySelectivePartFilter(emptySet())
            } else {
                applyFocusVoiceOnlyVisibility(activeSet)
            }
        }
        schedulePresetSave()
    }

    /** Efface d'un seul tap tout Multi-Focus ou Multi-Solo actif. */
    fun clearFocusOrSolo() {
        _uiState.update { it.copy(focusMode = FocusModeState.None) }
        pushMixerToAudio(_uiState.value.trackMixerStates, FocusModeState.None)
        if (_uiState.value.autoHideOtherTracksOnFocus) {
            _uiState.update { it.copy(hiddenTrackIndices = emptySet()) }
            applySelectivePartFilter(emptySet())
        }
        schedulePresetSave()
    }

    /** Mute ou démute simultanément toutes les pistes sans toucher au Focus/Solo. */
    fun setAllTracksMuted(muted: Boolean) {
        val updated = _uiState.value.trackMixerStates.map { it.copy(muted = muted) }
        _uiState.update { it.copy(trackMixerStates = updated) }
        pushMixerToAudio(updated, _uiState.value.focusMode)
        schedulePresetSave()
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
            currentHidden + trackIndex
        }
        _uiState.update { it.copy(hiddenTrackIndices = nextHidden) }
        applySelectivePartFilter(nextHidden)
        schedulePresetSave()
    }

    /** Affiche ou masque simultanément toutes les pistes de la partition (sans couper l'audio). */
    fun setAllTracksVisible(visible: Boolean) {
        val tracks = _uiState.value.tracks
        if (tracks.isEmpty()) return
        val nextHidden = if (visible) emptySet() else tracks.indices.toSet()
        _uiState.update { it.copy(hiddenTrackIndices = nextHidden) }
        applySelectivePartFilter(nextHidden)
        schedulePresetSave()
    }

    /**
     * Appui long sur l'œil : isole une seule piste visible (ou ré-affiche tout si elle était
     * déjà seule visible).
     */
    fun isolateTrackVisible(trackIndex: Int) {
        val tracks = _uiState.value.tracks
        if (trackIndex !in tracks.indices) return
        val onlyThisVisible = tracks.indices.filter { it != trackIndex }.toSet()
        val nextHidden = if (_uiState.value.hiddenTrackIndices == onlyThisVisible) {
            emptySet()
        } else {
            onlyThisVisible
        }
        _uiState.update { it.copy(hiddenTrackIndices = nextHidden) }
        applySelectivePartFilter(nextHidden)
        schedulePresetSave()
    }

    private fun applySelectivePartFilter(hiddenIndices: Set<Int>) {
        val fullXml = activeFullMusicXml ?: baseCanonicalMusicXml ?: return
        val tracks = _uiState.value.tracks
        val labelsMode = _uiState.value.effectiveStaffLabelsMode
        val viewport = viewportEngine as? VerovioViewportEngine ?: return

        if ((hiddenIndices.isEmpty() || tracks.size <= 1) && labelsMode == StaffLabelsMode.ALL_SYSTEMS) {
            viewport.setDisplayMusicXml(null)
            return
        }
        // Si toutes les pistes sont masquées, l'état vide Compose recouvre la vue sans re-graver un XML vide
        if (tracks.isNotEmpty() && hiddenIndices.size >= tracks.size) {
            return
        }

        viewModelScope.launch(Dispatchers.Default) {
            val filtered = computeFilteredDisplayXml(fullXml, tracks, hiddenIndices, labelsMode)
            viewport.setDisplayMusicXml(if (filtered == fullXml) null else filtered)
        }
    }

    private fun computeFilteredDisplayXml(
        fullXml: String,
        tracks: List<ScoreTrackInfo>,
        hiddenIndices: Set<Int>,
        staffLabelsMode: StaffLabelsMode = StaffLabelsMode.ALL_SYSTEMS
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
            visibleStavesByPartId = visibleStavesByPartId,
            staffLabelsMode = staffLabelsMode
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

    /**
     * Réinitialise tous les réglages de travail de la partition active (boucles, mixeur,
     * instruments GM, visibilité, Focus/Solo, tempo, métronome, décompte, transposition,
     * zoom, surcharge de labels, position → 0) sans toucher aux métadonnées ni aux stats.
     */
    fun resetAllScoreSettings() {
        if (_uiState.value.scoreDocument == null) return
        jumpToLoopStartOnNextPlay = false
        audioEngine.pause()
        audioEngine.stop()
        audioEngine.seekToTimeMs(0L)
        viewportEngine.updateCursorTick(0L)

        val resetTracks = _uiState.value.trackMixerStates.map {
            it.copy(slider01 = 1.0f, muted = false, pan = 0.0f, midiProgramOverride = null)
        }
        val resetLoop = loopController.resetAll()

        audioEngine.setTempoRatio(1.0f)
        audioEngine.setMetronomeVolume(0.0f)
        audioEngine.setCountInBars(0)
        audioEngine.setLoopTimeMs(null, null)
        pushMixerToAudio(resetTracks, FocusModeState.None)

        val wasTransposed = _uiState.value.transposeState.isActive
        val defaultLabels = _uiState.value.defaultStaffLabelsMode
        val resetTranspose = _uiState.value.transposeState.copy(
            targetInstrument = _uiState.value.transposeState.sourceInstrument,
            octaveShift = 0,
            globalSemitones = 0,
            enharmonicPreference = EnharmonicPreference.AUTO,
            isActive = false
        )
        val baseXml = baseCanonicalMusicXml
        if (baseXml != null) {
            activeFullMusicXml = baseXml
            val defaultDisplayXml = if (defaultLabels != StaffLabelsMode.ALL_SYSTEMS) {
                computeFilteredDisplayXml(baseXml, _uiState.value.tracks, emptySet(), defaultLabels)
                    .takeIf { it != baseXml }
            } else {
                null
            }
            if (wasTransposed) {
                val options = ScoreDisplayOptions(
                    sheetTheme = _uiState.value.sheetTheme,
                    accentArgb = _uiState.value.accentColorArgb,
                    zoomScale = 1.0f,
                    staffLabelsMode = defaultLabels
                )
                val vp = viewportEngine
                if (vp is VerovioViewportEngine) {
                    vp.loadMusicXml(baseXml, options, defaultDisplayXml)
                } else {
                    vp.loadMusicXml(baseXml, options)
                }
            } else {
                viewportEngine.setZoom(1.0f)
                (viewportEngine as? VerovioViewportEngine)?.setDisplayMusicXml(defaultDisplayXml)
                viewportEngine.setHighlightedLoop(null)
                viewportEngine.scrollToMeasure(0, smooth = false)
            }
        }

        _uiState.update {
            it.copy(
                trackMixerStates = resetTracks,
                focusMode = FocusModeState.None,
                focusDuckDb = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB,
                autoHideOtherTracksOnFocus = false,
                hiddenTrackIndices = emptySet(),
                zoomScale = 1.0f,
                tempoRatio = 1.0f,
                metronomeVolume = 0.0f,
                countInBars = 0,
                loopState = resetLoop,
                isLoopSelectMode = false,
                transposeState = resetTranspose,
                currentMeasureIndex = 0,
                staffLabelsModeOverride = null,
                playbackStatus = PlaybackStatus.READY,
                showDisplaySheet = false,
                showMixerSheet = false,
                showLoopSheet = false,
                showTransposeSheet = false,
                quickMixerTrackIndex = null
            )
        }
        refreshTransposePreview(resetTranspose)
        savePresetNow()
    }

    private fun pushMixerToAudio(
        tracks: List<TrackMixerState>,
        focus: FocusModeState,
        resolvedTracks: List<ScoreTrackInfo> = _uiState.value.tracks
    ) {
        val visualCommands = MixerGainCalculator.computeEffectiveGains(tracks, focus)
        val audioCommands = if (resolvedTracks.any { it.audioTrackIndex != null }) {
            MixerGainCalculator.remapCommandsToAudioTracks(resolvedTracks, visualCommands)
        } else {
            visualCommands
        }
        audioEngine.applyTrackGains(audioCommands)
    }

    // -------------------------------------------------------------------------
    // Boucles A/B, repères & Speed Trainer
    // -------------------------------------------------------------------------

    fun setShowLoopSheet(show: Boolean) {
        if (show && _uiState.value.playbackStatus == PlaybackStatus.PLAYING) {
            syncCurrentMeasureFromAudio()
        }
        _uiState.update { it.copy(showLoopSheet = show) }
    }

    fun toggleLoopSelectMode() {
        val nextMode = !_uiState.value.isLoopSelectMode
        _uiState.update { it.copy(isLoopSelectMode = nextMode) }
    }

    fun onMeasureTapped(measureIndex: Int) {
        val doc = _uiState.value.scoreDocument ?: return
        val safeIdx = measureIndex.coerceIn(0, (doc.measureCount - 1).coerceAtLeast(0))
        if (_uiState.value.isLoopSelectMode) {
            val prevPending = loopController.state.pendingStartMeasure
            val next = loopController.onMeasureTap(measureIndex, doc.measureCount)
            val cancelled = prevPending != null && next.pendingStartMeasure == null && prevPending == safeIdx
            val completed = prevPending != null && !cancelled && next.activeLoop != null
            // Re-tapping A deselects A while staying in loop selection mode so user can pick another measure
            applyLoopState(next, disableSelectMode = completed)
        } else {
            val targetMs = (viewportEngine as? VerovioViewportEngine)?.measureStartTimeMs(safeIdx) ?: 0L
            jumpToLoopStartOnNextPlay = false
            audioEngine.seekToTimeMs(targetMs)
            viewportEngine.syncCursorToTime(targetMs, autoScroll = false)
            _uiState.update { state ->
                state.copy(
                    currentMeasureIndex = safeIdx,
                    playbackStatus = if (state.playbackStatus == PlaybackStatus.ENDED) {
                        PlaybackStatus.PAUSED
                    } else {
                        state.playbackStatus
                    }
                )
            }
        }
    }

    /** Valide directement une plage de boucle `[startMeasureIndex..endMeasureIndex]` depuis le geste tactile (Lot 9.3). */
    fun onLoopRangeSelected(startMeasureIndex: Int, endMeasureIndex: Int) {
        if (_uiState.value.isTouchLocked) return
        val total = _uiState.value.scoreDocument?.measureCount ?: return
        val start = minOf(startMeasureIndex, endMeasureIndex).coerceIn(0, (total - 1).coerceAtLeast(0))
        val end = maxOf(startMeasureIndex, endMeasureIndex).coerceIn(start, (total - 1).coerceAtLeast(0))
        val next = loopController.setLoopMeasures(start, end, totalMeasures = total)
        applyLoopState(next, disableSelectMode = true)
        schedulePresetSave()
    }

    fun setLoopMeasures(startMeasureIndex: Int, endMeasureIndex: Int) {
        val total = _uiState.value.scoreDocument?.measureCount ?: return
        val next = loopController.setLoopMeasures(startMeasureIndex, endMeasureIndex, totalMeasures = total)
        applyLoopState(next)
        schedulePresetSave()
    }

    fun selectLoopSection(section: RehearsalSection) {
        val total = _uiState.value.scoreDocument?.measureCount
        val next = loopController.selectSection(section, total)
        applyLoopState(next)
        schedulePresetSave()
    }

    fun selectWholeScoreLoop() {
        val total = _uiState.value.scoreDocument?.measureCount ?: return
        val next = loopController.selectWholeScore(total)
        applyLoopState(next)
        schedulePresetSave()
    }

    fun clearLoop() {
        val next = loopController.clearLoop()
        applyLoopState(next, disableSelectMode = true)
        schedulePresetSave()
    }

    fun saveActiveLoop(name: String) {
        val next = loopController.saveActiveLoop(id = UUID.randomUUID().toString().take(8), name = name)
        _uiState.update { it.copy(loopState = next) }
        schedulePresetSave()
    }

    fun activateNamedLoop(id: String) {
        val next = loopController.activateNamedLoop(id)
        applyLoopState(next)
        schedulePresetSave()
    }

    fun removeNamedLoop(id: String) {
        val next = loopController.removeNamedLoop(id)
        _uiState.update { it.copy(loopState = next) }
        schedulePresetSave()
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
            jumpToLoopStartOnNextPlay = true
            val startMs = viewport.measureStartTimeMs(active.startMeasureIndex)
            val endMs = resolveLoopEndTimeMs(viewport, active.endMeasureIndex)
            if (endMs > startMs) {
                audioEngine.setLoopTimeMs(startMs, endMs)
            } else {
                audioEngine.setLoopTimeMs(null, null)
            }
        } else {
            jumpToLoopStartOnNextPlay = false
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
        savePresetNow()
        if (_uiState.value.playbackStatus == PlaybackStatus.PLAYING) {
            audioEngine.pause()
            _uiState.update { it.copy(playbackStatus = PlaybackStatus.PAUSED) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        flushStats(reachedEnd = false)
        statsTracker.clear()
        openScoreJob?.cancel()
        stopSpeedTrainerWatcher()
        audioEngine.release()
    }

    companion object {
        const val MIN_ZOOM_SCALE = 0.60f
        const val MAX_ZOOM_SCALE = 1.80f
        const val ZOOM_STEP = 0.15f
    }
}
