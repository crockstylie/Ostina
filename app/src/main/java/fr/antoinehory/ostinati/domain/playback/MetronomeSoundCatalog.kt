package fr.antoinehory.ostinati.domain.playback

/**
 * Catalogue pur Kotlin des sons de métronome (Lot 8.7).
 * `-1` = clic PCM synthétique natif C++ (défaut, 0 latence).
 * `35..81` = note batterie General MIDI jouée sur le canal virtuel dédié de la SoundFont `.sf2` active.
 */
data class MetronomeSoundOption(
    val key: Int,
    val label: String,
    val isCurated: Boolean = true
) {
    val isSoundFontDrum: Boolean get() = key in 35..81
}

object MetronomeSoundCatalog {

    const val SYNTH_CLICK_KEY = -1

    val curated: List<MetronomeSoundOption> = listOf(
        MetronomeSoundOption(SYNTH_CLICK_KEY, "Clic synthétique"),
        MetronomeSoundOption(76, "Woodblock aigu"),
        MetronomeSoundOption(77, "Woodblock grave"),
        MetronomeSoundOption(37, "Rimshot / Side Stick"),
        MetronomeSoundOption(75, "Claves"),
        MetronomeSoundOption(56, "Cowbell"),
        MetronomeSoundOption(42, "Charley fermé"),
        MetronomeSoundOption(44, "Charley pédale"),
        MetronomeSoundOption(69, "Shaker / Cabasa"),
        MetronomeSoundOption(80, "Triangle"),
        MetronomeSoundOption(38, "Caisse claire"),
        MetronomeSoundOption(36, "Grosse caisse"),
        MetronomeSoundOption(60, "Bongo aigu"),
        MetronomeSoundOption(61, "Bongo grave")
    )

    private val GM_EXTRA_NAMES: Map<Int, String> = mapOf(
        35 to "Acoustic Bass Drum",
        39 to "Hand Clap",
        40 to "Electric Snare",
        41 to "Low Floor Tom",
        43 to "High Floor Tom",
        45 to "Low Tom",
        46 to "Open Hi-Hat",
        47 to "Low-Mid Tom",
        48 to "Hi-Mid Tom",
        49 to "Crash Cymbal 1",
        50 to "High Tom",
        51 to "Ride Cymbal 1",
        52 to "Chinese Cymbal",
        53 to "Ride Bell",
        54 to "Tambourine",
        55 to "Splash Cymbal",
        57 to "Crash Cymbal 2",
        58 to "Vibraslap",
        59 to "Ride Cymbal 2",
        62 to "Mute Hi Conga",
        63 to "Open Hi Conga",
        64 to "Low Conga",
        65 to "High Timbale",
        66 to "Low Timbale",
        67 to "High Agogo",
        68 to "Low Agogo",
        70 to "Maracas",
        71 to "Short Whistle",
        72 to "Long Whistle",
        73 to "Short Guiro",
        74 to "Long Guiro",
        78 to "Mute Cuica",
        79 to "Open Cuica",
        81 to "Open Triangle"
    )

    val allGmDrums: List<MetronomeSoundOption> = (35..81).map { key ->
        val existing = curated.firstOrNull { it.key == key }
        existing ?: MetronomeSoundOption(
            key = key,
            label = GM_EXTRA_NAMES[key] ?: "Percussion #$key",
            isCurated = false
        )
    }

    fun labelFor(key: Int): String =
        curated.firstOrNull { it.key == key }?.label
            ?: GM_EXTRA_NAMES[key]
            ?: if (key == SYNTH_CLICK_KEY) "Clic synthétique" else "Percussion #$key"
}
