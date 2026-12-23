package fr.antoinehory.ostinati.domain.music

/**
 * Catalogue pur Kotlin des 128 programmes General MIDI (`0..127`) pour le remplacement
 * d'instrument à la volée (`midiProgramOverride`) dans le Mixer sans modifier le fichier source.
 */
object GmInstrumentCatalog {

    val names: List<String> = listOf(
        // Piano (0..7)
        "Acoustic Grand Piano", "Bright Acoustic Piano", "Electric Grand Piano", "Honky-Tonk Piano",
        "Electric Piano 1", "Electric Piano 2", "Harpsichord", "Clavinet",
        // Chromatic Percussion (8..15)
        "Celesta", "Glockenspiel", "Music Box", "Vibraphone",
        "Marimba", "Xylophone", "Tubular Bells", "Dulcimer",
        // Organ (16..23)
        "Drawbar Organ", "Percussive Organ", "Rock Organ", "Church Organ",
        "Reed Organ", "Accordion", "Harmonica", "Tango Accordion",
        // Guitar (24..31)
        "Acoustic Guitar (nylon)", "Acoustic Guitar (steel)", "Electric Guitar (jazz)", "Electric Guitar (clean)",
        "Electric Guitar (muted)", "Overdriven Guitar", "Distortion Guitar", "Guitar Harmonics",
        // Bass (32..39)
        "Acoustic Bass", "Electric Bass (finger)", "Electric Bass (pick)", "Fretless Bass",
        "Slap Bass 1", "Slap Bass 2", "Synth Bass 1", "Synth Bass 2",
        // Strings (40..47)
        "Violin", "Viola", "Cello", "Contrabass",
        "Tremolo Strings", "Pizzicato Strings", "Orchestral Harp", "Timpani",
        // Ensemble (48..55)
        "String Ensemble 1", "String Ensemble 2", "Synth Strings 1", "Synth Strings 2",
        "Choir Aahs", "Voice Oohs", "Synth Voice", "Orchestra Hit",
        // Brass (56..63)
        "Trumpet", "Trombone", "Tuba", "Muted Trumpet",
        "French Horn", "Brass Section", "Synth Brass 1", "Synth Brass 2",
        // Reed (64..71)
        "Soprano Sax", "Alto Sax", "Tenor Sax", "Baritone Sax",
        "Oboe", "English Horn", "Bassoon", "Clarinet",
        // Pipe (72..79)
        "Piccolo", "Flute", "Recorder", "Pan Flute",
        "Blown Bottle", "Shakuhachi", "Whistle", "Ocarina",
        // Synth Lead (80..87)
        "Lead 1 (square)", "Lead 2 (sawtooth)", "Lead 3 (calliope)", "Lead 4 (chiff)",
        "Lead 5 (charang)", "Lead 6 (voice)", "Lead 7 (fifths)", "Lead 8 (bass + lead)",
        // Synth Pad (88..95)
        "Pad 1 (new age)", "Pad 2 (warm)", "Pad 3 (polysynth)", "Pad 4 (choir)",
        "Pad 5 (bowed)", "Pad 6 (metallic)", "Pad 7 (halo)", "Pad 8 (sweep)",
        // Synth Effects (96..103)
        "FX 1 (rain)", "FX 2 (soundtrack)", "FX 3 (crystal)", "FX 4 (atmosphere)",
        "FX 5 (brightness)", "FX 6 (goblins)", "FX 7 (echoes)", "FX 8 (sci-fi)",
        // Ethnic (104..111)
        "Sitar", "Banjo", "Shamisen", "Koto",
        "Kalimba", "Bagpipe", "Fiddle", "Shanai",
        // Percussive (112..119)
        "Tinkle Bell", "Agogo", "Steel Drums", "Woodblock",
        "Taiko Drum", "Melodic Tom", "Synth Drum", "Reverse Cymbal",
        // Sound Effects (120..127)
        "Guitar Fret Noise", "Breath Noise", "Seashore", "Bird Tweet",
        "Telephone Ring", "Helicopter", "Applause", "Gunshot"
    )

    fun nameFor(program: Int): String = names.getOrNull(program) ?: "Program #$program"

    /** Quelques presets populaires proposés en tête quand la recherche est vide (incl. Guitare, Basse, Cordes, Chœur). */
    val quickPicks: List<Int> = listOf(
        0, 24, 25, 27, 32, 33, 40, 42, 52,
        21, 22, 23, 56, 57, 58, 60, 64, 65, 66, 67, 71, 73, 105, 109
    )

    private val multilingualAliases: List<Pair<String, List<String>>> = listOf(
        "guitare" to listOf("guitar"),
        "gitarre" to listOf("guitar"),
        "guitarra" to listOf("guitar"),
        "violoncelle" to listOf("cello"),
        "violon" to listOf("violin"),
        "geige" to listOf("violin"),
        "contrebasse" to listOf("contrabass"),
        "kontrabass" to listOf("contrabass"),
        "basse" to listOf("bass"),
        "bajo" to listOf("bass"),
        "baixo" to listOf("bass"),
        "trompette" to listOf("trumpet"),
        "trompete" to listOf("trumpet"),
        "trompeta" to listOf("trumpet"),
        "trompa" to listOf("horn"),
        "cor" to listOf("horn"),
        "horn" to listOf("horn"),
        "flute" to listOf("flute"),
        "flote" to listOf("flute"),
        "flauta" to listOf("flute"),
        "clarinette" to listOf("clarinet"),
        "klarinette" to listOf("clarinet"),
        "clarinete" to listOf("clarinet"),
        "hautbois" to listOf("oboe"),
        "oboe" to listOf("oboe"),
        "basson" to listOf("bassoon"),
        "fagott" to listOf("bassoon"),
        "fagot" to listOf("bassoon"),
        "accordeon" to listOf("accordion"),
        "akkordeon" to listOf("accordion"),
        "acordeon" to listOf("accordion"),
        "cornemuse" to listOf("bagpipe"),
        "dudelsack" to listOf("bagpipe"),
        "gaita" to listOf("bagpipe"),
        "orgue" to listOf("organ"),
        "orgel" to listOf("organ"),
        "organo" to listOf("organ"),
        "orgao" to listOf("organ"),
        "harpe" to listOf("harp"),
        "harfe" to listOf("harp"),
        "arpa" to listOf("harp"),
        "harpa" to listOf("harp"),
        "choeur" to listOf("choir", "voice"),
        "chor" to listOf("choir", "voice"),
        "coro" to listOf("choir", "voice"),
        "voix" to listOf("choir", "voice"),
        "voz" to listOf("choir", "voice"),
        "cordes" to listOf("string"),
        "streicher" to listOf("string"),
        "cuerdas" to listOf("string"),
        "cordas" to listOf("string"),
        "cuivre" to listOf("brass"),
        "blech" to listOf("brass"),
        "metales" to listOf("brass"),
        "percussion" to listOf("drum", "timpani", "woodblock", "bell", "marimba", "xylophone", "vibraphone"),
        "batterie" to listOf("drum", "timpani", "woodblock", "bell", "marimba", "xylophone", "vibraphone"),
        "schlagzeug" to listOf("drum", "timpani", "woodblock", "bell", "marimba", "xylophone", "vibraphone"),
        "bateria" to listOf("drum", "timpani", "woodblock", "bell", "marimba", "xylophone", "vibraphone"),
        "clavecin" to listOf("harpsichord"),
        "pizz" to listOf("pizzicato")
    )

    /** Recherche tolérante aux accents, au numéro GM et aux noms usuels (FR/EN/DE/ES/PT). */
    fun matchesQuery(program: Int, rawQuery: String): Boolean {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return true
        if (program.toString() == q) return true
        val nameNorm = normalize(nameFor(program))
        if (nameNorm.contains(q)) return true
        for ((alias, stems) in multilingualAliases) {
            if (q == alias || (q.length >= 3 && alias.startsWith(q)) || (q.length >= 4 && q.contains(alias))) {
                if (stems.any { stem -> nameNorm.contains(stem) }) return true
            }
        }
        return false
    }

    private fun normalize(input: String): String {
        val trimmed = input.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            val mapped = when (ch) {
                'é', 'è', 'ê', 'ë' -> 'e'
                'à', 'â', 'ä', 'á', 'ã' -> 'a'
                'î', 'ï', 'í', 'ì' -> 'i'
                'ô', 'ö', 'ó', 'ò', 'õ' -> 'o'
                'ù', 'û', 'ü', 'ú' -> 'u'
                'ç' -> 'c'
                'ñ' -> 'n'
                'œ' -> {
                    sb.append("oe")
                    continue
                }
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }
}
