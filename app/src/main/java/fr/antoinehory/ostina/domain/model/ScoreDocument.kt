package fr.antoinehory.ostina.domain.model

/** Format source d'une partition importée dans Ostina. */
enum class ScoreFormat(val extension: String) {
    MUSIC_XML("musicxml"),
    MXL("mxl"),
    MSCX("mscx"),
    MSCZ("mscz");

    companion object {
        fun fromFileName(fileName: String): ScoreFormat? {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "xml", "musicxml" -> MUSIC_XML
                "mxl" -> MXL
                "mscx" -> MSCX
                "mscz" -> MSCZ
                else -> null
            }
        }
    }
}

/** Avertissement non-bloquant journalisé lors de l'import d'un fichier complexe. */
data class ImportWarning(
    val code: String,
    val message: String,
    val measureIndex: Int? = null
)

/** Métadonnées d'une piste / voix de la partition. */
data class ScoreTrackInfo(
    val partId: String,
    val name: String,
    val shortName: String = name,
    val midiProgram: Int = 0,
    val midiChannel: Int = 1,
    val clefSign: String = "G",
    val clefLine: Int = 2,
    val isPercussion: Boolean = false,
    val staffCount: Int = 1
)

/** Repère de section (ex. A, B, Refrain) permettant une boucle en 1 tap. */
data class RehearsalSection(
    val label: String,
    val startMeasureIndex: Int,
    val endMeasureIndex: Int
)

/** Hauteur musicale exacte préservant l'enharmonie (Do# vs Réb). */
data class PitchValue(
    val step: Char, // C, D, E, F, G, A, B
    val alter: Int = 0, // -2..+2
    val octave: Int
)

/** Événement rythmique dans une voix (note/accord ou silence). */
sealed interface ScoreEvent {
    val durationTicks: Int
    val noteType: String // whole, half, quarter, eighth, 16th, 32nd, 64th
    val dots: Int

    data class NoteGroup(
        val pitches: List<PitchValue>,
        override val durationTicks: Int,
        override val noteType: String = "quarter",
        override val dots: Int = 0,
        val tieStart: Boolean = false,
        val tieStop: Boolean = false
    ) : ScoreEvent

    data class Rest(
        override val durationTicks: Int,
        override val noteType: String = "quarter",
        override val dots: Int = 0,
        val isFullMeasure: Boolean = false
    ) : ScoreEvent
}

/** Mesure d'une partie instrumentale. */
data class ScoreMeasure(
    val number: Int, // Index 1-based affiché
    val divisions: Int = 4,
    val keyFifths: Int? = null,
    val timeBeats: Int? = null,
    val timeBeatType: Int? = null,
    val tempoBpm: Int? = null,
    val startRepeat: Boolean = false,
    val endRepeat: Boolean = false,
    val endingStartNumber: String? = null, // ex. "1", "2", "1, 2"
    val endingStopType: String? = null,    // "stop" ou "discontinue"
    val endingText: String? = null,        // ex. "1.", "2."
    val rehearsalMark: String? = null,
    val voices: Map<Int, List<ScoreEvent>> = emptyMap()
)

/** Partie instrumentale complète. */
data class ScorePart(
    val info: ScoreTrackInfo,
    val measures: List<ScoreMeasure>
)

/** Modèle domaine canonique et pur Kotlin d'une partition musicale. */
data class ScoreDocument(
    val title: String,
    val composer: String = "",
    val sourceFormat: ScoreFormat = ScoreFormat.MUSIC_XML,
    val defaultTempoBpm: Int = 120,
    val parts: List<ScorePart> = emptyList(),
    val sections: List<RehearsalSection> = emptyList(),
    val warnings: List<ImportWarning> = emptyList()
) {
    val tracks: List<ScoreTrackInfo> get() = parts.map { it.info }
    val measureCount: Int get() = parts.maxOfOrNull { it.measures.size } ?: 0
}

/** Plage de boucle entre deux mesures (index 0-based inclusifs). */
data class LoopRange(
    val startMeasureIndex: Int,
    val endMeasureIndex: Int,
    val label: String? = null
) {
    init {
        require(startMeasureIndex >= 0) { "startMeasureIndex must be >= 0" }
        require(endMeasureIndex >= startMeasureIndex) { "endMeasureIndex must be >= startMeasureIndex" }
    }
}

/** Thème de rendu de la partition, indépendant du thème de l'interface UI. */
enum class SheetThemeMode {
    PAPER,
    NIGHT
}

/** Options d'affichage transmises au moteur de gravure. */
data class ScoreDisplayOptions(
    val sheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val accentArgb: Int = 0xFFB4E619.toInt(),
    val zoomScale: Float = 1.0f
)

/** Résultat structuré d'un import de partition. */
sealed interface ScoreImportResult {
    data class Success(
        val document: ScoreDocument,
        val canonicalMusicXml: String?,
        val rawBytes: ByteArray? = null,
        val rawExtension: String? = null
    ) : ScoreImportResult

    data class Failure(
        val code: String,
        val message: String,
        val cause: Throwable? = null
    ) : ScoreImportResult
}
