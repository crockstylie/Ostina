package fr.antoinehory.ostinati.data.engine.verovio

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.Base64
import android.util.Log
import android.view.ActionMode
import android.view.HapticFeedbackConstants
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewAssetLoader
import fr.antoinehory.ostinati.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.music.MusicXmlTransposeNormalizer
import fr.antoinehory.ostinati.domain.playback.MeasureHitBox
import fr.antoinehory.ostinati.domain.playback.PlaybackStatus
import fr.antoinehory.ostinati.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostinati.domain.playback.ScoreLoadingStage
import fr.antoinehory.ostinati.domain.playback.ScoreRenderRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "OstinatiVerovio"
private const val SYNC_DIAG_TAG = "OstinatiSyncDiag"
private const val VEROVIO_LOCAL_URL = "https://appassets.androidplatform.net/assets/verovio/index.html"

/**
 * Hôte Compose isolé dédié au rendu vectoriel SVG SMuFL **Verovio** (100 % hors-ligne)
 * via [WebViewAssetLoader] (`blockNetworkLoads = true`, zéro permission `INTERNET`).
 *
 * Compare explicitement le contenu XML, le zoom et le thème pour :
 * - basculer Papier ↔ Nuit instantanément en CSS sans re-parser ni regénérer le MIDI ;
 * - ne jamais recharger lors des recompositions Compose ;
 * - interpoler le curseur Limetine à 60 fps (`0 FPS` au repos) sur [ScoreAudioEngine.currentTimeMsAtomic].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VerovioScoreHostView(
    renderRequest: ScoreRenderRequest,
    onLayoutReady: () -> Unit,
    modifier: Modifier = Modifier,
    audioEngine: ScoreAudioEngine? = null,
    viewportEngine: VerovioViewportEngine? = null,
    touchLocked: Boolean = false,
    onMeasureTapped: ((Int) -> Unit)? = null,
    onLoopRangeSelected: ((Int, Int) -> Unit)? = null,
    onTrackHeaderLongPressed: ((Int) -> Unit)? = null,
    midiPostProcessor: ((ByteArray) -> ByteArray)? = null
) {
    val scope = rememberCoroutineScope()
    val currentOnLayoutReady by rememberUpdatedState(onLayoutReady)
    val currentOnMeasureTapped by rememberUpdatedState(onMeasureTapped)
    val currentOnLoopRangeSelected by rememberUpdatedState(onLoopRangeSelected)
    val currentOnTrackHeaderLongPressed by rememberUpdatedState(onTrackHeaderLongPressed)
    val currentMidiPostProcessor by rememberUpdatedState(midiPostProcessor)
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }

    var lastRenderedXmlHash by remember { mutableStateOf(0) }
    var lastRenderedDisplayXmlHash by remember { mutableStateOf(0) }
    var lastRenderedZoom by remember { mutableStateOf(1.0f) }
    var lastAppliedTheme by remember { mutableStateOf<SheetThemeMode?>(null) }
    var lastAppliedAccentArgb by remember { mutableStateOf<Int?>(null) }
    var activeRenderGen by remember { mutableStateOf(0L) }

    val playbackState = audioEngine?.playbackState?.collectAsStateWithLifecycle()?.value
        ?: PlaybackStatus.IDLE

    // 1. Atomic Verovio engraving (MIDI + timemap + SVG + optional display filter) with renderGen anti-race
    LaunchedEffect(pageReady, renderRequest.musicXml, renderRequest.revision) {
        val wv = webViewRef ?: return@LaunchedEffect
        val xml = renderRequest.musicXml
        if (xml == null) {
            lastRenderedXmlHash = 0
            lastRenderedDisplayXmlHash = 0
            activeRenderGen = renderRequest.revision
            return@LaunchedEffect
        }
        if (!pageReady) return@LaunchedEffect

        val xmlHash = xml.hashCode()
        val zoom = renderRequest.displayOptions.zoomScale
        val themeStr = if (renderRequest.displayOptions.sheetTheme == SheetThemeMode.NIGHT) "NIGHT" else "PAPER"

        if (xmlHash != lastRenderedXmlHash) {
            lastRenderedXmlHash = xmlHash
            lastRenderedDisplayXmlHash = renderRequest.displayMusicXml?.hashCode() ?: 0
            lastRenderedZoom = zoom
            lastAppliedTheme = renderRequest.displayOptions.sheetTheme
            val gen = if (renderRequest.revision > 0L) renderRequest.revision else (activeRenderGen + 1L)
            activeRenderGen = gen
            // Normalise les changements de <transpose> après mesure 1 et <sound transpose> ignorés par Verovio 6.5.0
            val normalizedXml = MusicXmlTransposeNormalizer.normalize(xml)
            val b64 = Base64.encodeToString(normalizedXml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val db64 = renderRequest.displayMusicXml?.let { displayXml ->
                val normalizedDisplay = MusicXmlTransposeNormalizer.normalize(displayXml)
                Base64.encodeToString(normalizedDisplay.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }.orEmpty()
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.renderMusicXml('$b64','$themeStr',$zoom,$gen,'$db64');",
                null
            )
        }
    }

    // 1b. Selective part/staff SVG-only filter without interrupting AAudio or losing Focus 1 clic
    LaunchedEffect(pageReady, renderRequest.displayMusicXml) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady || lastRenderedXmlHash == 0) return@LaunchedEffect
        val displayXml = renderRequest.displayMusicXml
        val hash = displayXml?.hashCode() ?: 0
        if (hash != lastRenderedDisplayXmlHash) {
            lastRenderedDisplayXmlHash = hash
            val db64 = displayXml?.let {
                val normalizedDisplay = MusicXmlTransposeNormalizer.normalize(it)
                Base64.encodeToString(normalizedDisplay.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }.orEmpty()
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.setDisplayXml('$db64');",
                null
            )
        }
    }

    // 1c. Manual zoom (60%..180%): SVG-only relayout without reloading MIDI or cutting audio
    LaunchedEffect(pageReady, renderRequest.displayOptions.zoomScale) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady || lastRenderedXmlHash == 0) return@LaunchedEffect
        val zoom = renderRequest.displayOptions.zoomScale
        if (kotlin.math.abs(zoom - lastRenderedZoom) > 0.01f) {
            lastRenderedZoom = zoom
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.setZoom($zoom);",
                null
            )
        }
    }

    // 2. Instant CSS theme & accent color toggle without re-parsing or regenerating MIDI (Lot 9.5)
    LaunchedEffect(pageReady, renderRequest.displayOptions.sheetTheme) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val theme = renderRequest.displayOptions.sheetTheme
        val bg = if (theme == SheetThemeMode.NIGHT) Color.parseColor("#0B0D10") else Color.parseColor("#FAFBF8")
        wv.setBackgroundColor(bg)
        if (lastAppliedTheme != theme) {
            lastAppliedTheme = theme
            val themeStr = if (theme == SheetThemeMode.NIGHT) "NIGHT" else "PAPER"
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.setTheme('$themeStr');",
                null
            )
        }
    }

    LaunchedEffect(pageReady, renderRequest.displayOptions.accentArgb) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val argb = renderRequest.displayOptions.accentArgb
        if (lastAppliedAccentArgb != argb) {
            lastAppliedAccentArgb = argb
            val r = Color.red(argb)
            val g = Color.green(argb)
            val b = Color.blue(argb)
            val hex = String.format("#%02X%02X%02X", r, g, b)
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.setAccentColor('$hex',$r,$g,$b);",
                null
            )
        }
    }

    LaunchedEffect(pageReady, touchLocked) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        wv.evaluateJavascript(
            "window.OstinatiVerovio && window.OstinatiVerovio.setTouchLocked($touchLocked);",
            null
        )
    }

    // 2b. Highlight active A/B loop range in Limetine without re-engraving
    LaunchedEffect(pageReady, renderRequest.highlightedLoop, renderRequest.revision) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val loop = renderRequest.highlightedLoop
        val start = loop?.startMeasureIndex ?: -1
        val end = loop?.endMeasureIndex ?: -1
        wv.evaluateJavascript(
            "window.OstinatiVerovio && window.OstinatiVerovio.setLoopRange($start,$end);",
            null
        )
    }

    // 3. Note-by-note cursor sync cadenced by withFrameNanos (~33 Hz max, delta >= 16ms), ZERO calls when paused
    LaunchedEffect(pageReady, playbackState) {
        val wv = webViewRef ?: return@LaunchedEffect
        val audio = audioEngine ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect

        if (playbackState == PlaybackStatus.PLAYING) {
            var lastSentTimeMs = Long.MIN_VALUE
            var lastFrameNs = 0L
            while (true) {
                withFrameNanos { frameNs ->
                    // Throttle ~33 Hz (30 ms) to avoid JS bridge spam and frame drops
                    if (lastFrameNs == 0L || (frameNs - lastFrameNs) >= 30_000_000L) {
                        val timeMs = audio.currentTimeMsAtomic.get()
                        if (lastSentTimeMs == Long.MIN_VALUE || kotlin.math.abs(timeMs - lastSentTimeMs) >= 16L) {
                            lastSentTimeMs = timeMs
                            lastFrameNs = frameNs
                            wv.evaluateJavascript(
                                "window.OstinatiVerovio && window.OstinatiVerovio.syncTime($timeMs,true);",
                                null
                            )
                        }
                    }
                }
            }
        } else if (playbackState == PlaybackStatus.READY && audio.currentTimeMsAtomic.get() == 0L) {
            wv.evaluateJavascript("window.OstinatiVerovio && window.OstinatiVerovio.hideCursor();", null)
        }
    }

    // 3b. Explicit scroll commands (e.g. rewind to start at end of score)
    val scrollCommand = viewportEngine?.scrollCommand?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pageReady, scrollCommand) {
        val wv = webViewRef ?: return@LaunchedEffect
        val cmd = scrollCommand ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        if (cmd.measureIndex == 0) {
            val behavior = if (cmd.smooth) "smooth" else "auto"
            wv.evaluateJavascript(
                "window.scrollTo({ top: 0, behavior: '$behavior' });" +
                    "window.OstinatiVerovio && window.OstinatiVerovio.hideCursor();",
                null
            )
        } else {
            wv.evaluateJavascript(
                "window.OstinatiVerovio && window.OstinatiVerovio.scrollToMeasure(${cmd.measureIndex}, ${cmd.smooth});",
                null
            )
        }
    }

    // 3c. Cursor sync command active even when paused / READY / ENDED (Lot 9.2 Tap-to-Seek)
    val cursorSyncCommand = viewportEngine?.cursorSyncCommand?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pageReady, cursorSyncCommand) {
        val wv = webViewRef ?: return@LaunchedEffect
        val cmd = cursorSyncCommand ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        wv.evaluateJavascript(
            "window.OstinatiVerovio && window.OstinatiVerovio.syncTime(${cmd.timeMs},${cmd.autoScroll});",
            null
        )
    }

    // 4. Temporary 1 Hz sync diagnostic log (OstinatiSyncDiag) during playback only
    LaunchedEffect(pageReady, playbackState) {
        val wv = webViewRef ?: return@LaunchedEffect
        val audio = audioEngine ?: return@LaunchedEffect
        val viewport = viewportEngine ?: return@LaunchedEffect
        if (!pageReady || playbackState != PlaybackStatus.PLAYING) return@LaunchedEffect

        while (true) {
            delay(1000.milliseconds)
            val audioTimeMs = audio.currentTimeMsAtomic.get()
            val tsf = audio as? TsfNativeAudioEngine
            val midiDurMs = tsf?.durationMs?.value ?: 0L
            val latencyMs = tsf?.outputLatencyMs ?: 0
            val ktTimemapDurMs = viewport.timemapDurationMs.value
            wv.evaluateJavascript("window.OstinatiVerovio && window.OstinatiVerovio.getSyncDiag();") { raw ->
                val obj = runCatching {
                    val unquoted = if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                        org.json.JSONTokener(raw).nextValue().toString()
                    } else {
                        raw.orEmpty()
                    }
                    JSONObject(unquoted)
                }.getOrNull()
                val tmDur = obj?.optLong("timemapDurationMs", ktTimemapDurMs) ?: ktTimemapDurMs
                val idx = obj?.optInt("matchedEntryIndex", -1) ?: -1
                val mId = obj?.optString("measureId", "").orEmpty()
                val cx = obj?.optInt("cursorX", 0) ?: 0
                val cy = obj?.optInt("cursorY", 0) ?: 0
                Log.i(
                    SYNC_DIAG_TAG,
                    "audioTimeMs=$audioTimeMs midiDurationMs=$midiDurMs timemapDurationMs=$tmDur " +
                        "latencyMs=$latencyMs matchedEntryIndex=$idx measureId=$mId cursorX=$cx cursorY=$cy"
                )
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                .build()

            ScoreWebView(context).apply {
                setOnLongClickListener { true }
                // Must stay AFTER setOnLongClickListener, which internally flips isLongClickable to true
                isLongClickable = false
                isHapticFeedbackEnabled = false
                setBackgroundColor(
                    if (renderRequest.displayOptions.sheetTheme == SheetThemeMode.NIGHT) {
                        Color.parseColor("#0B0D10")
                    } else {
                        Color.parseColor("#FAFBF8")
                    }
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setSupportZoom(false)
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        pageReady = true
                    }
                }

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onEngineReady() {
                            Log.i(TAG, "Verovio WASM engine initialized offline")
                            viewportEngine?.updateLoadingStage(ScoreLoadingStage.ENGRAVING_PAGES)
                        }

                        @JavascriptInterface
                        fun onLoadingStage(stage: String, detail: String) {
                            val mapped = when (stage.uppercase()) {
                                "READING_FILE" -> ScoreLoadingStage.READING_FILE
                                "INITIALIZING_ENGINE" -> ScoreLoadingStage.INITIALIZING_ENGINE
                                "ENGRAVING_PAGES" -> ScoreLoadingStage.ENGRAVING_PAGES
                                "PREPARING_AUDIO" -> ScoreLoadingStage.PREPARING_AUDIO
                                "READY" -> ScoreLoadingStage.READY
                                else -> null
                            } ?: return
                            if (detail.isNotBlank()) {
                                Log.d(TAG, "Verovio loading stage=$mapped detail=$detail")
                            }
                            viewportEngine?.updateLoadingStage(mapped)
                        }

                        @JavascriptInterface
                        fun onScoreRendered(
                            renderGen: Long,
                            midiBase64: String,
                            timemapJson: String,
                            measureBoxesJson: String
                        ) {
                            // Ignore stale responses from cancelled/superseded score loads (Lot 9.1)
                            if (renderGen != 0L && activeRenderGen != 0L && renderGen != activeRenderGen) {
                                Log.d(TAG, "Ignoring stale onScoreRendered gen=$renderGen (active=$activeRenderGen)")
                                return
                            }
                            scope.launch(Dispatchers.Default) {
                                viewportEngine?.updateLoadingStage(ScoreLoadingStage.PREPARING_AUDIO)
                                // 1. Parse timemap & measure hitboxes
                                viewportEngine?.updateTimemapFromJson(timemapJson)
                                val boxes = parseMeasureBoxes(measureBoxesJson)

                                // 2. Feed exact MIDI from the SAME Verovio instance to native TSF engine
                                //    (optionally post-processed for articulations & short bagpipe grace notes — Lot 10.3)
                                if (midiBase64.isNotBlank() && audioEngine != null) {
                                    runCatching {
                                        Base64.decode(midiBase64, Base64.DEFAULT)
                                    }.onSuccess { rawMidiBytes ->
                                        val processedMidi = currentMidiPostProcessor?.let { pp ->
                                            runCatching { pp(rawMidiBytes) }.getOrDefault(rawMidiBytes)
                                        } ?: rawMidiBytes
                                        audioEngine.loadMidi(processedMidi)
                                            .onFailure { err ->
                                                Log.e(TAG, "Native MIDI load failed", err)
                                            }
                                    }.onFailure { err ->
                                        Log.e(TAG, "MIDI Base64 decode failed", err)
                                    }
                                }

                                if (renderGen != 0L && activeRenderGen != 0L && renderGen != activeRenderGen) {
                                    return@launch
                                }
                                viewportEngine?.markLayoutReady(boxes)

                                launch(Dispatchers.Main) {
                                    currentOnLayoutReady()
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onRelayoutStarted() {
                            viewportEngine?.beginRelayout()
                        }

                        @JavascriptInterface
                        fun onRelayoutComplete() {
                            viewportEngine?.markLayoutReady(viewportEngine.measureBounds.value)
                        }

                        @JavascriptInterface
                        fun onHapticTick() {
                            post {
                                performHapticFeedback(
                                    HapticFeedbackConstants.LONG_PRESS,
                                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                                )
                            }
                        }

                        @JavascriptInterface
                        fun onLoopRangeSelected(startMeasureIndex: Int, endMeasureIndex: Int) {
                            val cb = currentOnLoopRangeSelected
                            if (cb != null) {
                                post { cb(startMeasureIndex, endMeasureIndex) }
                            }
                        }

                        @JavascriptInterface
                        fun onTrackHeaderLongPressed(visibleStaffIndex: Int) {
                            val cb = currentOnTrackHeaderLongPressed
                            if (cb != null) {
                                post { cb(visibleStaffIndex) }
                            }
                        }

                        @JavascriptInterface
                        fun onMeasureTapped(measureIndex: Int) {
                            val cb = currentOnMeasureTapped
                            if (cb != null) {
                                post { cb(measureIndex) }
                                return
                            }
                            val viewport = viewportEngine ?: return
                            val audio = audioEngine ?: return
                            val targetMs = viewport.measureStartTimeMs(measureIndex)
                            audio.seekToTimeMs(targetMs)
                            post {
                                evaluateJavascript(
                                    "window.OstinatiVerovio && window.OstinatiVerovio.syncTime($targetMs,true);",
                                    null
                                )
                            }
                            Log.d(TAG, "Tap-to-Seek measure=$measureIndex -> ${targetMs}ms")
                        }

                        @JavascriptInterface
                        fun onRenderError(message: String) {
                            Log.e(TAG, "Verovio render error: $message")
                        }
                    },
                    "OstinatiBridge"
                )

                webViewRef = this
                val initialTheme = if (renderRequest.displayOptions.sheetTheme == SheetThemeMode.NIGHT) {
                    "NIGHT"
                } else {
                    "PAPER"
                }
                loadUrl("$VEROVIO_LOCAL_URL?theme=$initialTheme")
            }
        },
        update = {
            // Intentionally minimal: all state transitions are driven by keyed LaunchedEffects above
        },
        onRelease = { wv ->
            wv.removeJavascriptInterface("OstinatiBridge")
            wv.stopLoading()
            // Force Chromium à libérer immédiatement le DOM SVG & le heap WASM du gros conducteur précédent
            wv.loadUrl("about:blank")
            wv.clearHistory()
            wv.destroy()
            webViewRef = null
        }
    )
}

private fun parseMeasureBoxes(json: String): List<MeasureHitBox> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            MeasureHitBox(
                measureIndex = o.optInt("measureIndex", i),
                left = o.optDouble("left", 0.0).toFloat(),
                top = o.optDouble("top", 0.0).toFloat(),
                right = o.optDouble("right", 0.0).toFloat(),
                bottom = o.optDouble("bottom", 0.0).toFloat()
            )
        }
    }.getOrElse { emptyList() }
}

/**
 * WebView dédiée au rendu SVG Verovio avec sélection de texte native et ActionMode désactivés
 * afin que l'appui long (sélection de boucle / mixeur rapide piste) ne soit jamais intercepté
 * par les chevrons de sélection Android ni annulé par un `touchcancel`.
 */
private class ScoreWebView(context: Context) : WebView(context) {
    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? = null
    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? = null
    override fun performLongClick(): Boolean = true
    override fun performLongClick(x: Float, y: Float): Boolean = true
}
