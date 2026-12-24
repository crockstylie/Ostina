package fr.antoinehory.ostinati.domain.model

/** Format source d'une partition importée dans Ostinati. */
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

/** Spécification d'un élément de batterie/percussion (table `<Instrument><Drum>` MuseScore ou GM). */
data class DrumInstrumentSpec(
    val midiPitch: Int,
    val line: Int = 0,
    val head: String = "normal",
    val stemDirection: String = "auto",
    val name: String = "Drum",
    val displayStep: Char = 'B',
    val displayOctave: Int = 4
)

/** Données visuelles et MIDI d'une note de percussion non-hauteur (`<unpitched>`). */
data class UnpitchedSpec(
    val displayStep: Char,
    val displayOctave: Int,
    val notehead: String? = null,
    val midiUnpitched: Int,
    val instrumentId: String? = null,
    val stemDirection: String? = null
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
    val clefOctaveChange: Int = 0,
    val isPercussion: Boolean = false,
    val staffCount: Int = 1,
    val staffLines: Int = 5,
    val transposeChromatic: Int = 0,
    val transposeDiatonic: Int = 0,
    val drumInstruments: List<DrumInstrumentSpec> = emptyList(),
    /** Identifiant organologique MusicXML/MuseScore (ex. `drum.rototom`, `pitched-percussion.xylophone`). */
    val instrumentSoundId: String? = null,
    /** Indice explicite de piste audio 0-based dans le moteur MIDI (`null` si piste sans flux audio). */
    val audioTrackIndex: Int? = null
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

/** Note individuelle dans un accord / groupe de notes (porte ses propres liaisons de prolongation). */
data class ScoreNote(
    val pitch: PitchValue,
    val tieStart: Boolean = false,
    val tieStop: Boolean = false,
    val unpitched: UnpitchedSpec? = null
)

/** Marque de liaison d'expression / phrasé (Slur, niveaux 1..6). */
data class SlurMark(
    val type: String, // "start" | "stop"
    val number: Int = 1
)

/** Type de petite note (Grace note) à durée rythmique nulle (`0` tick). */
enum class GraceType(val slash: Boolean) {
    /** Petite note barrée brève jouée juste avant le temps. */
    ACCIACCATURA(slash = true),
    /** Appoggiature appuyée sur le temps. */
    APPOGGIATURA(slash = false),
    /** Ornement bref non barré (ex. `<grace32/>`/`<grace16/>` de cornemuse), gravé sans slash mais joué avant le temps. */
    GRACE_SHORT(slash = false),
    GRACE(slash = false)
}

/** Ratio de n-olet (ex. triolet: actual=3, normal=2). */
data class TupletInfo(
    val actualNotes: Int,
    val normalNotes: Int,
    val normalType: String? = null
)

/** Borne visuelle `<notations><tuplet type="start|stop" number="..."/>`. */
data class TupletMark(
    val type: String, // "start" | "stop"
    val number: Int = 1
)

/** Direction musicale (nuance, soufflet, repère Segno/Coda/Fine, saut D.C./D.S.). */
data class MeasureDirection(
    val dynamic: String? = null,
    val wedgeType: String? = null,     // "crescendo" | "diminuendo" | "stop"
    val markerType: String? = null,    // "segno" | "coda" | "fine" | "tocoda"
    val jumpText: String? = null,
    val jumpSoundAttr: String? = null, // "dacapo" | "dalsegno" | "fine" | "tocoda"
    val beforeEventIndex: Int = 0
)

/** Événement rythmique dans une voix (note/accord ou silence). */
sealed interface ScoreEvent {
    val durationTicks: Int
    val noteType: String // whole, half, quarter, eighth, 16th, 32nd, 64th, 128th
    val dots: Int
    val tuplet: TupletInfo?
    val tupletMarks: List<TupletMark>
    val hasFermata: Boolean

    data class NoteGroup(
        val notes: List<ScoreNote>,
        override val durationTicks: Int,
        override val noteType: String = "quarter",
        override val dots: Int = 0,
        val graceType: GraceType? = null,
        override val tuplet: TupletInfo? = null,
        override val tupletMarks: List<TupletMark> = emptyList(),
        val slurs: List<SlurMark> = emptyList(),
        val articulations: List<String> = emptyList(),
        val ornaments: List<String> = emptyList(),
        override val hasFermata: Boolean = false,
        val tremolo: Int? = null,
        val glissandoType: String? = null
    ) : ScoreEvent {
        /** Compatibilité ascendante : liste des hauteurs de l'accord. */
        val pitches: List<PitchValue> get() = notes.map { it.pitch }
        /** Compatibilité ascendante : vrai si au moins une note de l'accord démarre une liaison. */
        val tieStart: Boolean get() = notes.any { it.tieStart }
        /** Compatibilité ascendante : vrai si au moins une note de l'accord termine une liaison. */
        val tieStop: Boolean get() = notes.any { it.tieStop }

        constructor(
            pitches: List<PitchValue>,
            durationTicks: Int,
            noteType: String = "quarter",
            dots: Int = 0,
            tieStart: Boolean = false,
            tieStop: Boolean = false
        ) : this(
            notes = pitches.map { ScoreNote(it, tieStart = tieStart, tieStop = tieStop) },
            durationTicks = durationTicks,
            noteType = noteType,
            dots = dots
        )
    }

    data class Rest(
        override val durationTicks: Int,
        override val noteType: String = "quarter",
        override val dots: Int = 0,
        val isFullMeasure: Boolean = false,
        val isSpacer: Boolean = false,
        override val tuplet: TupletInfo? = null,
        override val tupletMarks: List<TupletMark> = emptyList(),
        override val hasFermata: Boolean = false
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
    val barStyleRight: String? = null,     // ex. "light-heavy", "light-light"
    val rehearsalMark: String? = null,
    val directions: List<MeasureDirection> = emptyList(),
    val voices: Map<Int, List<ScoreEvent>> = emptyMap(),
    val clefSign: String? = null,
    val clefLine: Int? = null,
    val clefOctaveChange: Int? = null,
    val transposeChromatic: Int? = null,
    val transposeDiatonic: Int? = null,
    val actualDurationTicks: Int? = null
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

/** Mode d'affichage des noms d'instruments en tête de portée (Lot 9.4). */
enum class StaffLabelsMode {
    ALL_SYSTEMS,
    FIRST_SYSTEM_ONLY,
    HIDDEN
}

/** Options d'affichage transmises au moteur de gravure. */
data class ScoreDisplayOptions(
    val sheetTheme: SheetThemeMode = SheetThemeMode.PAPER,
    val accentArgb: Int = 0xFFB4E619.toInt(),
    val zoomScale: Float = 1.0f,
    val staffLabelsMode: StaffLabelsMode = StaffLabelsMode.ALL_SYSTEMS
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
