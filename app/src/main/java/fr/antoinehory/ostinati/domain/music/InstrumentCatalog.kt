package fr.antoinehory.ostinati.domain.music

/** Famille organologique utilisée pour le regroupement et la recherche dans TransposeSheet. */
enum class InstrumentFamily {
    BRASS,
    WOODWIND,
    STRINGS,
    KEYBOARD_FRETTED,
    VOICE
}

/**
 * Profil organologique complet d'un instrument (conventions de lecture, transposition
 * écrite ↔ concert, clé par défaut et tessitures en MIDI concert).
 */
data class InstrumentProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val family: InstrumentFamily,
    /** Écart en demi-tons : `writtenMidi - concertMidi`. */
    val writtenOffsetSemitones: Int,
    /** Écart en degrés diatoniques : `writtenDiatonic - concertDiatonic`. */
    val writtenOffsetDiatonic: Int,
    /** Décalage d'armure sur le cercle des quintes (ex. Sib = +2, Mib = +3, Fa = +1). */
    val fifthsOffset: Int,
    val defaultClef: ClefSpec,
    /** Tessiture confortable en MIDI concert (sons réels). */
    val comfortRangeMidi: IntRange,
    /** Tessiture extrême jouable en MIDI concert (au-delà = hors tessiture). */
    val extremeRangeMidi: IntRange,
    /** Programmes MIDI GM (0-based) associés pour l'auto-détection. */
    val midiPrograms: Set<Int> = emptySet(),
    /** Mots-clés FR/EN pour l'auto-détection et la recherche rapide. */
    val keywords: List<String> = emptyList()
)

/**
 * Catalogue organologique pur Kotlin de référence (MUSIC_ENGINES_SPEC.md §2.2, ADR-016).
 */
object InstrumentCatalog {

    val CONCERT_PIANO = InstrumentProfile(
        id = "concert_c",
        displayName = "Piano / Ut (Concert)",
        shortName = "Ut",
        family = InstrumentFamily.KEYBOARD_FRETTED,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 21..108,
        extremeRangeMidi = 21..108,
        midiPrograms = setOf(0, 1, 2, 3, 4, 5, 6, 7),
        keywords = listOf("piano", "concert", "ut", "c")
    )

    val TUBA_C = InstrumentProfile(
        id = "tuba_c",
        displayName = "Tuba en Ut",
        shortName = "Tuba Ut",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 29..58,
        extremeRangeMidi = 24..62,
        midiPrograms = setOf(58),
        keywords = listOf("tuba", "bass tuba", "soubassophone", "sousaphone")
    )

    val TUBA_BB_TREBLE = InstrumentProfile(
        id = "tuba_bb_treble",
        displayName = "Tuba en Sib (Clé de Sol)",
        shortName = "Tuba Sib",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 26,
        writtenOffsetDiatonic = 15,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 27..55,
        extremeRangeMidi = 22..60,
        midiPrograms = setOf(58),
        keywords = listOf("tuba sib", "bb tuba", "tuba b flat", "contrebasse sib")
    )

    val EUPHONIUM_BB_TREBLE = InstrumentProfile(
        id = "euphonium_bb_treble",
        displayName = "Euphonium / Baryton Sib (Clé de Sol)",
        shortName = "Euph Sib",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 14,
        writtenOffsetDiatonic = 8,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 46..70,
        extremeRangeMidi = 38..74,
        midiPrograms = setOf(58, 57),
        keywords = listOf("euphonium", "baryton", "baritone", "saxhorn basse", "tenorhorn")
    )

    val EUPHONIUM_C_BASS = InstrumentProfile(
        id = "euphonium_c_bass",
        displayName = "Euphonium / Baryton (Clé de Fa Ut)",
        shortName = "Euph Ut",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 46..70,
        extremeRangeMidi = 38..74,
        midiPrograms = setOf(58, 57),
        keywords = listOf("euphonium c", "euphonium ut", "baryton ut", "baritone bc")
    )

    val TROMBONE_C = InstrumentProfile(
        id = "trombone_c",
        displayName = "Trombone (Clé de Fa Ut)",
        shortName = "Tbn",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 40..67,
        extremeRangeMidi = 34..72,
        midiPrograms = setOf(57),
        keywords = listOf("trombone", "tbn", "posaune")
    )

    val TRUMPET_BB = InstrumentProfile(
        id = "trumpet_bb",
        displayName = "Trompette / Cornet en Sib",
        shortName = "Tpt Sib",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 2,
        writtenOffsetDiatonic = 1,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 54..82,
        extremeRangeMidi = 52..86,
        midiPrograms = setOf(56, 59),
        keywords = listOf("trompette", "trumpet", "cornet", "bugle", "flugelhorn")
    )

    val TRUMPET_C = InstrumentProfile(
        id = "trumpet_c",
        displayName = "Trompette en Ut",
        shortName = "Tpt Ut",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 55..84,
        extremeRangeMidi = 52..88,
        midiPrograms = setOf(56),
        keywords = listOf("trompette ut", "c trumpet", "trumpet in c")
    )

    val HORN_F = InstrumentProfile(
        id = "horn_f",
        displayName = "Cor d'harmonie en Fa",
        shortName = "Cor Fa",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 7,
        writtenOffsetDiatonic = 4,
        fifthsOffset = 1,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 48..77,
        extremeRangeMidi = 41..81,
        midiPrograms = setOf(60),
        keywords = listOf("cor", "horn", "french horn", "waldhorn")
    )

    val SAXHORN_EB = InstrumentProfile(
        id = "saxhorn_eb",
        displayName = "Saxhorn Alto / Cor en Mib",
        shortName = "Alto Mib",
        family = InstrumentFamily.BRASS,
        writtenOffsetSemitones = 9,
        writtenOffsetDiatonic = 5,
        fifthsOffset = 3,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 51..75,
        extremeRangeMidi = 46..79,
        midiPrograms = setOf(60),
        keywords = listOf("saxhorn", "alto horn", "tenor horn", "cor mib", "eb horn")
    )

    val CLARINET_BB = InstrumentProfile(
        id = "clarinet_bb",
        displayName = "Clarinette en Sib",
        shortName = "Cl Sib",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 2,
        writtenOffsetDiatonic = 1,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 50..89,
        extremeRangeMidi = 50..94,
        midiPrograms = setOf(71),
        keywords = listOf("clarinette", "clarinet", "klarinette")
    )

    val SAX_SOPRANO_BB = InstrumentProfile(
        id = "sax_soprano_bb",
        displayName = "Saxophone Soprano Sib",
        shortName = "Sax S",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 2,
        writtenOffsetDiatonic = 1,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 56..84,
        extremeRangeMidi = 54..88,
        midiPrograms = setOf(64),
        keywords = listOf("soprano sax", "sax soprano", "saxophone soprano")
    )

    val SAX_ALTO_EB = InstrumentProfile(
        id = "sax_alto_eb",
        displayName = "Saxophone Alto Mib",
        shortName = "Sax A",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 9,
        writtenOffsetDiatonic = 5,
        fifthsOffset = 3,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 49..80,
        extremeRangeMidi = 46..84,
        midiPrograms = setOf(65),
        keywords = listOf("alto sax", "sax alto", "saxophone alto")
    )

    val SAX_TENOR_BB = InstrumentProfile(
        id = "sax_tenor_bb",
        displayName = "Saxophone Ténor Sib",
        shortName = "Sax T",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 14,
        writtenOffsetDiatonic = 8,
        fifthsOffset = 2,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 44..75,
        extremeRangeMidi = 42..79,
        midiPrograms = setOf(66),
        keywords = listOf("tenor sax", "sax tenor", "saxophone tenor", "sax ténor")
    )

    val SAX_BARITONE_EB = InstrumentProfile(
        id = "sax_baritone_eb",
        displayName = "Saxophone Baryton Mib",
        shortName = "Sax B",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 21,
        writtenOffsetDiatonic = 12,
        fifthsOffset = 3,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 37..68,
        extremeRangeMidi = 33..72,
        midiPrograms = setOf(67),
        keywords = listOf("baritone sax", "sax baryton", "saxophone baryton")
    )

    val FLUTE_C = InstrumentProfile(
        id = "flute_c",
        displayName = "Flûte traversière (Ut)",
        shortName = "Flûte",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 60..96,
        extremeRangeMidi = 59..98,
        midiPrograms = setOf(73),
        keywords = listOf("flûte", "flute", "querflöte", "traversière")
    )

    val RECORDER_SOPRANO = InstrumentProfile(
        id = "recorder_soprano",
        displayName = "Flûte à bec Soprano (Ut)",
        shortName = "Bec Sop",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = -12,
        writtenOffsetDiatonic = -7,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 72..96,
        extremeRangeMidi = 72..98,
        midiPrograms = setOf(74),
        keywords = listOf("flûte à bec soprano", "soprano recorder", "blockflöte sopran")
    )

    val RECORDER_SOPRANINO = InstrumentProfile(
        id = "recorder_sopranino",
        displayName = "Flûte à bec Sopranino (Fa)",
        shortName = "Bec Sn",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = -12,
        writtenOffsetDiatonic = -7,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 77..101,
        extremeRangeMidi = 77..103,
        midiPrograms = setOf(74),
        keywords = listOf("sopranino", "flûte à bec sopranino")
    )

    val RECORDER_ALTO = InstrumentProfile(
        id = "recorder_alto",
        displayName = "Flûte à bec Alto (Fa)",
        shortName = "Bec Alto",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 65..89,
        extremeRangeMidi = 65..91,
        midiPrograms = setOf(74),
        keywords = listOf("flûte à bec alto", "alto recorder", "treble recorder")
    )

    val OBOE = InstrumentProfile(
        id = "oboe",
        displayName = "Hautbois (Ut)",
        shortName = "Htb",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 58..91,
        extremeRangeMidi = 58..93,
        midiPrograms = setOf(68),
        keywords = listOf("hautbois", "oboe", "chalemie", "bombarde")
    )

    val BASSOON = InstrumentProfile(
        id = "bassoon",
        displayName = "Basson (Ut)",
        shortName = "Bsn",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 34..72,
        extremeRangeMidi = 34..75,
        midiPrograms = setOf(70),
        keywords = listOf("basson", "bassoon", "fagott")
    )

    val BAGPIPE = InstrumentProfile(
        id = "bagpipe",
        displayName = "Cornemuse (Bagpipe)",
        shortName = "Corn.",
        family = InstrumentFamily.WOODWIND,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 67..81,
        extremeRangeMidi = 65..84,
        midiPrograms = setOf(109),
        keywords = listOf("cornemuse", "bagpipe", "bagpipes", "biniou", "dudelsack", "gaita", "cabrette")
    )

    val VIOLIN = InstrumentProfile(
        id = "violin",
        displayName = "Violon / Vielle à roue (Ut)",
        shortName = "Vln",
        family = InstrumentFamily.STRINGS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 55..93,
        extremeRangeMidi = 55..100,
        midiPrograms = setOf(40, 110),
        keywords = listOf("violon", "violin", "vielle", "hurdy-gurdy", "fiddle", "geige")
    )

    val VIOLA = InstrumentProfile(
        id = "viola",
        displayName = "Alto (Cordes, Ut 3)",
        shortName = "Alt",
        family = InstrumentFamily.STRINGS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("C", 3),
        comfortRangeMidi = 48..81,
        extremeRangeMidi = 48..86,
        midiPrograms = setOf(41),
        keywords = listOf("alto", "viola", "bratsche")
    )

    val CELLO = InstrumentProfile(
        id = "cello",
        displayName = "Violoncelle (Ut)",
        shortName = "Vlc",
        family = InstrumentFamily.STRINGS,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 36..69,
        extremeRangeMidi = 36..76,
        midiPrograms = setOf(42),
        keywords = listOf("violoncelle", "cello", "violoncello")
    )

    val DIATONIC_ACCORDION = InstrumentProfile(
        id = "diatonic_accordion",
        displayName = "Accordéon Diatonique (Sol/Do)",
        shortName = "Diato",
        family = InstrumentFamily.KEYBOARD_FRETTED,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 55..88,
        extremeRangeMidi = 52..91,
        midiPrograms = setOf(21, 22, 23),
        keywords = listOf("accordéon", "accordeon", "accordion", "diatonique", "melodeon")
    )

    val GUITAR = InstrumentProfile(
        id = "guitar",
        displayName = "Guitare (Ut, sonne 8vb)",
        shortName = "Guit",
        family = InstrumentFamily.KEYBOARD_FRETTED,
        writtenOffsetSemitones = 12,
        writtenOffsetDiatonic = 7,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2, octaveChange = -1),
        comfortRangeMidi = 40..76,
        extremeRangeMidi = 40..84,
        midiPrograms = setOf(24, 25, 26, 27),
        keywords = listOf("guitare", "guitar", "luth", "lute", "cistre")
    )

    val VOICE_SOPRANO = InstrumentProfile(
        id = "voice_soprano",
        displayName = "Voix Soprano",
        shortName = "S",
        family = InstrumentFamily.VOICE,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 60..79,
        extremeRangeMidi = 57..84,
        midiPrograms = setOf(52, 53),
        keywords = listOf("soprano", "voix soprano", "chant")
    )

    val VOICE_ALTO = InstrumentProfile(
        id = "voice_alto",
        displayName = "Voix Alto",
        shortName = "A",
        family = InstrumentFamily.VOICE,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2),
        comfortRangeMidi = 53..74,
        extremeRangeMidi = 50..77,
        midiPrograms = setOf(52, 53),
        keywords = listOf("voix alto", "contralto", "mezzo")
    )

    val VOICE_TENOR = InstrumentProfile(
        id = "voice_tenor",
        displayName = "Voix Ténor",
        shortName = "T",
        family = InstrumentFamily.VOICE,
        writtenOffsetSemitones = 12,
        writtenOffsetDiatonic = 7,
        fifthsOffset = 0,
        defaultClef = ClefSpec("G", 2, octaveChange = -1),
        comfortRangeMidi = 48..67,
        extremeRangeMidi = 45..72,
        midiPrograms = setOf(52, 53),
        keywords = listOf("ténor", "tenor", "voix ténor")
    )

    val VOICE_BASS = InstrumentProfile(
        id = "voice_bass",
        displayName = "Voix Basse",
        shortName = "B",
        family = InstrumentFamily.VOICE,
        writtenOffsetSemitones = 0,
        writtenOffsetDiatonic = 0,
        fifthsOffset = 0,
        defaultClef = ClefSpec("F", 4),
        comfortRangeMidi = 40..62,
        extremeRangeMidi = 36..65,
        midiPrograms = setOf(52, 53),
        keywords = listOf("basse", "bass voice", "voix basse", "baryton voix")
    )

    val all: List<InstrumentProfile> = listOf(
        CONCERT_PIANO,
        TUBA_C,
        TUBA_BB_TREBLE,
        EUPHONIUM_BB_TREBLE,
        EUPHONIUM_C_BASS,
        TROMBONE_C,
        TRUMPET_BB,
        TRUMPET_C,
        HORN_F,
        SAXHORN_EB,
        CLARINET_BB,
        SAX_SOPRANO_BB,
        SAX_ALTO_EB,
        SAX_TENOR_BB,
        SAX_BARITONE_EB,
        FLUTE_C,
        RECORDER_SOPRANO,
        RECORDER_SOPRANINO,
        RECORDER_ALTO,
        OBOE,
        BASSOON,
        BAGPIPE,
        VIOLIN,
        VIOLA,
        CELLO,
        DIATONIC_ACCORDION,
        GUITAR,
        VOICE_SOPRANO,
        VOICE_ALTO,
        VOICE_TENOR,
        VOICE_BASS
    )

    fun findById(id: String): InstrumentProfile? = all.firstOrNull { it.id == id }

    fun search(query: String): List<InstrumentProfile> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter { inst ->
            inst.displayName.lowercase().contains(q) ||
                inst.shortName.lowercase().contains(q) ||
                inst.keywords.any { it.lowercase().contains(q) }
        }
    }

    /**
     * Auto-détecte l'instrument source probable à partir des métadonnées MusicXML de la piste :
     * `<part-name>`, `<clef>`, `<transpose><chromatic>` et programme MIDI (0-based).
     */
    fun autoDetectSourceInstrument(
        partName: String,
        clefSign: String = "G",
        clefLine: Int = 2,
        transposeChromatic: Int = 0,
        midiProgram: Int = 0
    ): InstrumentProfile {
        val lower = partName.lowercase()
        // 1. Correspondance par nom explicite (prioritaire car distingue Sib/Ut, Sol/Fa)
        if (lower.contains("tuba")) {
            return if (clefSign.equals("G", ignoreCase = true) || transposeChromatic <= -14) {
                TUBA_BB_TREBLE
            } else {
                TUBA_C
            }
        }
        if (lower.contains("euphonium") || lower.contains("baryton") || lower.contains("baritone")) {
            return if (lower.contains("sax") && lower.contains("eb")) {
                SAX_BARITONE_EB
            } else if (clefSign.equals("G", ignoreCase = true) || transposeChromatic == -14) {
                EUPHONIUM_BB_TREBLE
            } else {
                EUPHONIUM_C_BASS
            }
        }
        if (lower.contains("trombone")) return TROMBONE_C
        if (lower.contains("trompette") || lower.contains("trumpet") || lower.contains("cornet")) {
            return if (lower.contains("ut") || lower.contains("in c") || transposeChromatic == 0 && lower.contains(" c")) {
                TRUMPET_C
            } else {
                TRUMPET_BB
            }
        }
        if (lower.contains("saxhorn") || lower.contains("alto horn")) return SAXHORN_EB
        if (lower.contains("french horn") || lower.contains("cor ") || lower == "cor" || lower.contains("horn")) {
            return HORN_F
        }
        if (lower.contains("clarinet")) return CLARINET_BB
        if (lower.contains("sax")) {
            return when {
                lower.contains("soprano") -> SAX_SOPRANO_BB
                lower.contains("tenor") || lower.contains("ténor") -> SAX_TENOR_BB
                lower.contains("baryton") || lower.contains("baritone") -> SAX_BARITONE_EB
                else -> SAX_ALTO_EB
            }
        }
        if (lower.contains("sopranino")) return RECORDER_SOPRANINO
        if (lower.contains("recorder") || lower.contains("flûte à bec") || lower.contains("flute a bec")) {
            return if (lower.contains("alto")) RECORDER_ALTO else RECORDER_SOPRANO
        }
        if (lower.contains("flûte") || lower.contains("flute")) return FLUTE_C
        if (lower.contains("hautbois") || lower.contains("oboe")) return OBOE
        if (lower.contains("basson") || lower.contains("bassoon")) return BASSOON
        if (lower.contains("cornemuse") || lower.contains("bagpipe") || lower.contains("biniou") || lower.contains("dudelsack") || lower.contains("gaita") || lower.contains("cabrette")) return BAGPIPE
        if (lower.contains("violoncelle") || lower.contains("cello")) return CELLO
        if (lower.contains("viola") || (lower.contains("alto") && clefSign.equals("C", ignoreCase = true))) return VIOLA
        if (lower.contains("violon") || lower.contains("violin") || lower.contains("vielle")) return VIOLIN
        if (lower.contains("accord")) return DIATONIC_ACCORDION
        if (lower.contains("guit")) return GUITAR
        if (lower.contains("soprano")) return VOICE_SOPRANO
        if (lower.contains("ténor") || lower.contains("tenor")) return VOICE_TENOR
        if (lower.contains("basse") || lower.contains("bass")) {
            return if (clefSign.equals("F", ignoreCase = true)) VOICE_BASS else TUBA_C
        }

        // 2. Fallback par programme MIDI non-générique (> 0) + transposition
        if (midiProgram > 0) {
            val programMatch = all.firstOrNull { inst ->
                midiProgram in inst.midiPrograms &&
                    (transposeChromatic == 0 || inst.writtenOffsetSemitones == -transposeChromatic)
            }
            if (programMatch != null) return programMatch
        }

        // 3. Fallback par transposition chromatique + clé
        return when {
            transposeChromatic == -2 -> TRUMPET_BB
            transposeChromatic == -9 -> SAX_ALTO_EB
            transposeChromatic == -7 -> HORN_F
            transposeChromatic == -14 -> EUPHONIUM_BB_TREBLE
            clefSign.equals("F", ignoreCase = true) && clefLine == 4 -> TROMBONE_C
            clefSign.equals("C", ignoreCase = true) && clefLine == 3 -> VIOLA
            else -> CONCERT_PIANO
        }
    }
}
