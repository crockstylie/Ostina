package fr.antoinehory.ostinati.data.engine.verovio

import fr.antoinehory.ostinati.domain.model.LoopRange
import fr.antoinehory.ostinati.domain.model.ScoreDisplayOptions
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.playback.MeasureHitBox
import fr.antoinehory.ostinati.domain.playback.ScoreLoadingStage
import fr.antoinehory.ostinati.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostinati.domain.playback.ScoreTimemapEntry
import fr.antoinehory.ostinati.domain.playback.ScoreViewportEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * Implémentation V1 de [ScoreViewportEngine] adossée à **Verovio** (LGPLv3, 100 % offline).
 *
 * Produit à partir du MusicXML canonique :
 * 1. La gravure vectorielle SVG SMuFL (Bravura / Leipzig) adaptée à la largeur du pupitre.
 * 2. Le flux MIDI standard (`renderToMIDI`) transmis à `TsfNativeAudioEngine`.
 * 3. La table temporelle exacte (`renderToTimemap`) reliant chaque mesure et note SVG à sa milliseconde.
 */
class VerovioViewportEngine : ScoreViewportEngine {

    private val _renderRequest = MutableStateFlow(ScoreRenderRequest())
    override val renderRequest: StateFlow<ScoreRenderRequest> = _renderRequest.asStateFlow()

    private val _layoutReady = MutableStateFlow(false)
    override val layoutReady: StateFlow<Boolean> = _layoutReady.asStateFlow()

    private val _loadingStage = MutableStateFlow(ScoreLoadingStage.IDLE)
    override val loadingStage: StateFlow<ScoreLoadingStage> = _loadingStage.asStateFlow()

    private val _measureBounds = MutableStateFlow<List<MeasureHitBox>>(emptyList())
    override val measureBounds: StateFlow<List<MeasureHitBox>> = _measureBounds.asStateFlow()

    private val _timemap = MutableStateFlow<List<ScoreTimemapEntry>>(emptyList())
    val timemap: StateFlow<List<ScoreTimemapEntry>> = _timemap.asStateFlow()

    /** Index ordonné des débuts de mesures en ms (pour interpolation curseur 60 fps & Tap-to-Seek). */
    private val _measureStartTimesMs = MutableStateFlow<List<Double>>(emptyList())
    val measureStartTimesMs: StateFlow<List<Double>> = _measureStartTimesMs.asStateFlow()

    private val _timemapDurationMs = MutableStateFlow(0L)
    val timemapDurationMs: StateFlow<Long> = _timemapDurationMs.asStateFlow()

    data class ScrollCommand(
        val measureIndex: Int,
        val smooth: Boolean,
        val nonce: Long
    )

    data class CursorSyncCommand(
        val timeMs: Long,
        val autoScroll: Boolean,
        val nonce: Long
    )

    private val _scrollCommand = MutableStateFlow<ScrollCommand?>(null)
    val scrollCommand: StateFlow<ScrollCommand?> = _scrollCommand.asStateFlow()
    private var scrollNonce = 0L

    private val _cursorSyncCommand = MutableStateFlow<CursorSyncCommand?>(null)
    val cursorSyncCommand: StateFlow<CursorSyncCommand?> = _cursorSyncCommand.asStateFlow()
    private var cursorSyncNonce = 0L

    private var revisionCounter = 0L
    val currentRevision: Long get() = revisionCounter

    override fun resetForLoading() {
        _layoutReady.value = false
        _loadingStage.value = ScoreLoadingStage.READING_FILE
        _timemap.value = emptyList()
        _measureStartTimesMs.value = emptyList()
        _timemapDurationMs.value = 0L
        _measureBounds.value = emptyList()
        _cursorSyncCommand.value = null
        _scrollCommand.value = null
        _renderRequest.value = ScoreRenderRequest(
            musicXml = null,
            displayMusicXml = null,
            displayOptions = _renderRequest.value.displayOptions,
            highlightedLoop = null,
            revision = ++revisionCounter
        )
    }

    override fun beginRelayout() {
        _layoutReady.value = false
        _loadingStage.value = ScoreLoadingStage.ENGRAVING_PAGES
    }

    override fun syncCursorToTime(timeMs: Long, autoScroll: Boolean) {
        _cursorSyncCommand.value = CursorSyncCommand(
            timeMs = timeMs.coerceAtLeast(0L),
            autoScroll = autoScroll,
            nonce = ++cursorSyncNonce
        )
    }

    override fun loadMusicXml(xml: String, displayOptions: ScoreDisplayOptions) {
        _layoutReady.value = false
        _loadingStage.value = ScoreLoadingStage.INITIALIZING_ENGINE
        _timemap.value = emptyList()
        _measureStartTimesMs.value = emptyList()
        _timemapDurationMs.value = 0L
        _renderRequest.value = ScoreRenderRequest(
            musicXml = xml,
            displayMusicXml = null,
            displayOptions = displayOptions,
            revision = ++revisionCounter
        )
    }

    /**
     * Charge une nouvelle partition et son éventuel `displayMusicXml` filtré en une seule
     * requête atomique (évite un double rendu SVG inutile au montage).
     */
    fun loadMusicXml(xml: String, displayOptions: ScoreDisplayOptions, displayMusicXml: String?) {
        _layoutReady.value = false
        _loadingStage.value = ScoreLoadingStage.INITIALIZING_ENGINE
        _timemap.value = emptyList()
        _measureStartTimesMs.value = emptyList()
        _timemapDurationMs.value = 0L
        _renderRequest.value = ScoreRenderRequest(
            musicXml = xml,
            displayMusicXml = displayMusicXml,
            displayOptions = displayOptions,
            revision = ++revisionCounter
        )
    }

    /** Met à jour l'étape courante du chargement progressif (remontée depuis `OstinatiBridge`). */
    fun updateLoadingStage(stage: ScoreLoadingStage) {
        _loadingStage.value = stage
    }

    /** Met à jour uniquement le SVG affiché (ex. filtre voix/portées) sans recharger le MIDI ni la timemap. */
    fun setDisplayMusicXml(displayXml: String?) {
        val current = _renderRequest.value
        if (current.displayMusicXml == displayXml) return
        _renderRequest.value = current.copy(
            displayMusicXml = displayXml,
            revision = ++revisionCounter
        )
    }

    override fun setTheme(sheetTheme: SheetThemeMode, accentArgb: Int) {
        val current = _renderRequest.value
        if (current.displayOptions.sheetTheme == sheetTheme &&
            current.displayOptions.accentArgb == accentArgb
        ) return
        _renderRequest.value = current.copy(
            displayOptions = current.displayOptions.copy(
                sheetTheme = sheetTheme,
                accentArgb = accentArgb
            ),
            revision = ++revisionCounter
        )
    }

    override fun setZoom(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 2.5f)
        val current = _renderRequest.value
        if (current.displayOptions.zoomScale == clamped) return
        _renderRequest.value = current.copy(
            displayOptions = current.displayOptions.copy(zoomScale = clamped),
            revision = ++revisionCounter
        )
    }

    override fun setHighlightedLoop(range: LoopRange?) {
        _renderRequest.value = _renderRequest.value.copy(highlightedLoop = range)
    }

    override fun scrollToMeasure(measureIndex: Int, smooth: Boolean) {
        _scrollCommand.value = ScrollCommand(
            measureIndex = measureIndex.coerceAtLeast(0),
            smooth = smooth,
            nonce = ++scrollNonce
        )
    }

    override fun updateCursorTick(tick: Long) {
        // Le curseur 60 fps lit directement ScoreAudioEngine.currentTimeMsAtomic.
    }

    override fun markLayoutReady(bounds: List<MeasureHitBox>) {
        _measureBounds.value = bounds
        _layoutReady.value = true
        _loadingStage.value = ScoreLoadingStage.READY
    }

    fun updateTimemapFromJson(timemapJson: String) {
        val parsed = parseTimemapJson(timemapJson)
        _timemap.value = parsed.entries
        _measureStartTimesMs.value = parsed.measureStartTimesMs
        _timemapDurationMs.value = parsed.entries.maxOfOrNull { it.timeMs }?.toLong()?.coerceAtLeast(0L) ?: 0L
    }

    fun measureStartTimeMs(measureIndex: Int): Long {
        val starts = _measureStartTimesMs.value
        if (starts.isEmpty()) return 0L
        val safeIdx = measureIndex.coerceIn(0, starts.lastIndex)
        return starts[safeIdx].toLong().coerceAtLeast(0L)
    }

    /**
     * Retourne `(measureIndex, progress01)` pour une position en millisecondes.
     * Complexité O(log M) par recherche binaire pour garantir 60 fps fluides même sur de grandes partitions.
     */
    fun locateCursor(timeMs: Double, totalDurationMs: Double): Pair<Int, Float> {
        val starts = _measureStartTimesMs.value
        if (starts.isEmpty()) return -1 to 0f

        var lo = 0
        var hi = starts.lastIndex
        var idx = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (starts[mid] <= timeMs) {
                idx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        val mStart = starts[idx]
        val mEnd = if (idx < starts.lastIndex) {
            starts[idx + 1]
        } else {
            maxOf(totalDurationMs, mStart + 2000.0)
        }
        val span = (mEnd - mStart).coerceAtLeast(1.0)
        val progress = ((timeMs - mStart) / span).toFloat().coerceIn(0f, 1f)
        return idx to progress
    }

    private data class ParsedTimemap(
        val entries: List<ScoreTimemapEntry>,
        val measureStartTimesMs: List<Double>
    )

    private fun parseTimemapJson(json: String): ParsedTimemap {
        if (json.isBlank()) return ParsedTimemap(emptyList(), emptyList())
        return runCatching {
            val arr = JSONArray(json)
            val entries = ArrayList<ScoreTimemapEntry>(arr.length())
            val measureStarts = ArrayList<Double>()
            val measureIdToPrintedIdx = LinkedHashMap<String, Int>()
            val rendSuffix = Regex("-rend\\d+$")
            var currentMeasureIdx = -1

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val tstamp = obj.optDouble("tstamp", 0.0)
                val rawMeasureOn = obj.optString("measureOn", "")
                if (rawMeasureOn.isNotEmpty()) {
                    val baseId = rawMeasureOn.replace(rendSuffix, "")
                    val existingIdx = measureIdToPrintedIdx[baseId]
                    if (existingIdx != null) {
                        currentMeasureIdx = existingIdx
                    } else {
                        val printedIdx = measureStarts.size
                        measureIdToPrintedIdx[baseId] = printedIdx
                        measureStarts.add(tstamp)
                        currentMeasureIdx = printedIdx
                    }
                }
                val activeIds = mutableListOf<String>()
                val onArr = obj.optJSONArray("on")
                if (onArr != null) {
                    for (j in 0 until onArr.length()) {
                        activeIds.add(onArr.optString(j).replace(rendSuffix, ""))
                    }
                }
                entries.add(
                    ScoreTimemapEntry(
                        timeMs = tstamp,
                        tick = tstamp.toLong(),
                        measureIndex = currentMeasureIdx.coerceAtLeast(0),
                        activeElementIds = activeIds
                    )
                )
            }
            ParsedTimemap(entries, measureStarts)
        }.getOrElse {
            ParsedTimemap(emptyList(), emptyList())
        }
    }
}
