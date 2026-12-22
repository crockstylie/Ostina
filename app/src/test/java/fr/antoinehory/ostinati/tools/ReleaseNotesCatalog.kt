package fr.antoinehory.ostinati.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    private const val EN_NOTE = "Ostinati 1.2.0 — Percussions, big ensembles, Bluetooth & Metronome!\n" +
        "• Official Verovio percussion notation (<unpitched>, 1-based MIDI, noteheads, 1/3/5 lines).\n" +
        "• 23+ track concert bands: anacrusis, mid-score transpose fix, 160 voices & adaptive headroom.\n" +
        "• Bluetooth A2DP sync offset (-250..+250 ms) & headset AVRCP controls (MediaSession).\n" +
        "• Standalone sample-accurate metronome with GM SoundFont drum sounds.\n" +
        "• Limetine RangeSlider A/B loop, scrollable Setlist sheet & collapsible search."

    private const val FR_NOTE = "Ostinati 1.2.0 — Percussions, harmonies 23+ voix, Bluetooth & Métronome !\n" +
        "• Percussions officielles Verovio (<unpitched>, midi-unpitched 1-based, portées 1/3/5 lignes).\n" +
        "• Grands conducteurs 23+ pistes : anacrouses, transpose normalisé, 160 voix & headroom adaptatif.\n" +
        "• Offset synchro Bluetooth (-250..+250 ms) & contrôles écouteurs AVRCP (MediaSession).\n" +
        "• Métronome autonome sample-accurate avec sons batterie SoundFont GM.\n" +
        "• Boucle A/B RangeSlider Limetine, modale Setlist & loupe dépliable."

    private const val DE_NOTE = "Ostinati 1.2.0 — Schlagzeug, große Ensembles, Bluetooth & Metronom!\n" +
        "• Offizielle Verovio-Schlagzeugnotation (<unpitched>, 1/3/5 Linien, Noteheads).\n" +
        "• 23+ Stimmen: Auftakte, Transpose-Korrektur, 160 Stimmen & adaptiver Headroom.\n" +
        "• Bluetooth-Sync-Offset (-250..+250 ms) & AVRCP-Headset-Steuerung (MediaSession).\n" +
        "• Eigenständiges Metronom mit GM-SoundFont-Drumsounds.\n" +
        "• Limetine RangeSlider A/B-Loop, scrollbares Setlist-Sheet & einklappbare Suche."

    private const val ES_NOTE = "Ostinati 1.2.0 — ¡Percusión, grandes bandas, Bluetooth y Metrónomo!\n" +
        "• Notación oficial de percusión Verovio (<unpitched>, 1/3/5 líneas, cabezas de nota).\n" +
        "• Bandas 23+ pistas: anacrusas, transposición normalizada, 160 voces y headroom adaptativo.\n" +
        "• Desfase sincro Bluetooth (-250..+250 ms) y controles AVRCP (MediaSession).\n" +
        "• Metrónomo autónomo con sonidos de batería SoundFont GM.\n" +
        "• Bucle A/B RangeSlider Limetine, modal Setlist y búsqueda plegable."

    private const val PT_NOTE = "Ostinati 1.2.0 — Percussão, grandes bandas, Bluetooth e Metrónomo!\n" +
        "• Notação oficial de percussão Verovio (<unpitched>, 1/3/5 linhas, cabeças de nota).\n" +
        "• Bandas 23+ faixas: anacruses, transposição normalizada, 160 vozes e headroom adaptativo.\n" +
        "• Desvio sincro Bluetooth (-250..+250 ms) e controlos AVRCP (MediaSession).\n" +
        "• Metrónomo autónomo com sons de bateria SoundFont GM.\n" +
        "• Loop A/B RangeSlider Limetine, modal Setlist e pesquisa retrátil."

    val entries: Map<String, String> = linkedMapOf(
        "en-US" to EN_NOTE,
        "en-GB" to EN_NOTE,
        "en-AU" to EN_NOTE,
        "en-CA" to EN_NOTE,
        "fr-FR" to FR_NOTE,
        "fr-CA" to FR_NOTE,
        "de-DE" to DE_NOTE,
        "es-ES" to ES_NOTE,
        "es-419" to ES_NOTE,
        "es-US" to ES_NOTE,
        "pt-PT" to PT_NOTE,
        "pt-BR" to PT_NOTE,
        "it-IT" to EN_NOTE,
        "nl-NL" to EN_NOTE,
        "pl-PL" to EN_NOTE
    )

    fun validateAll() {
        require(entries.size == 15) { "Expected 15 Play Console locales, got ${entries.size}" }
        entries.forEach { (locale, text) ->
            require(text.length <= MAX_CHARS) {
                "Release notes for $locale exceed $MAX_CHARS chars: ${text.length}"
            }
        }
    }

    fun writeAll(projectRoot: File) {
        validateAll()
        val out = File(projectRoot, "docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt")
        out.parentFile?.mkdirs()
        val xml = buildString {
            entries.forEach { (locale, text) ->
                appendLine("<$locale>")
                appendLine(text)
                appendLine("</$locale>")
            }
        }
        out.writeText(xml, Charsets.UTF_8)
    }
}
