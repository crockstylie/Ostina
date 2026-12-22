package fr.antoinehory.ostina.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.antoinehory.ostina.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostina.data.engine.verovio.VerovioViewportEngine
import fr.antoinehory.ostina.domain.model.ImportWarning
import fr.antoinehory.ostina.domain.model.ScoreDisplayOptions
import fr.antoinehory.ostina.domain.model.ScoreDocument
import fr.antoinehory.ostina.domain.model.ScoreFormat
import fr.antoinehory.ostina.domain.model.SheetThemeMode
import fr.antoinehory.ostina.domain.parser.MuseScoreParser
import fr.antoinehory.ostina.domain.parser.MusicXmlParser
import fr.antoinehory.ostina.domain.parser.MusicXmlSerializer
import fr.antoinehory.ostina.domain.parser.ScoreArchiveExtractor
import fr.antoinehory.ostina.domain.parser.XmlTextDecoder
import fr.antoinehory.ostina.domain.playback.PlaybackStatus
import fr.antoinehory.ostina.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostina.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostina.domain.playback.ScoreViewportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** État immuable de l'écran de lecture [ScoreReaderScreen]. */
data class ScoreReaderUiState(
    val isLoading: Boolean = false,
    val scoreDocument: ScoreDocument? = null,
    val sheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val playbackStatus: PlaybackStatus = PlaybackStatus.IDLE,
    val errorMessage: String? = null,
    val warnings: List<ImportWarning> = emptyList(),
    val showWarningsDialog: Boolean = false
)

/**
 * ViewModel du lecteur de partition (Lot 1).
 * 100 % découplé des implémentations moteurs : interagit exclusivement avec
 * [ScoreViewportEngine] & [ScoreAudioEngine] (ADR-002).
 */
class ScoreReaderViewModel(
    val viewportEngine: ScoreViewportEngine = VerovioViewportEngine(),
    val audioEngine: ScoreAudioEngine = TsfNativeAudioEngine()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScoreReaderUiState())
    val uiState: StateFlow<ScoreReaderUiState> = _uiState.asStateFlow()

    val renderRequest: StateFlow<ScoreRenderRequest>
        get() = viewportEngine.renderRequest

    init {
        viewModelScope.launch {
            audioEngine.playbackState.collect { engineStatus ->
                if (_uiState.value.scoreDocument != null && engineStatus != PlaybackStatus.IDLE) {
                    _uiState.update { it.copy(playbackStatus = engineStatus) }
                }
            }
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
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        scoreDocument = doc,
                        warnings = doc.warnings,
                        playbackStatus = PlaybackStatus.READY,
                        errorMessage = null
                    )
                }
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
        _uiState.update { it.copy(playbackStatus = PlaybackStatus.READY) }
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
        audioEngine.release()
    }
}
