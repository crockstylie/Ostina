package fr.antoinehory.ostina.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    val entries: Map<String, String> = linkedMapOf(
        "en-US" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "en-GB" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "en-AU" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "en-CA" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "fr-FR" to "Ostina 1.1.0 — Gravure expressive & confort pupitre !\n• Mixer : Tout afficher / Tout masquer, appui long isoler & accordéon fluide.\n• Chargement progressif Verovio (zéro flash blanc, portées squelettes).\n• 26 icônes vectorielles d'instruments (dont cornemuse & percussions).\n• Fidélité MusicXML/MuseScore : liaisons, petites notes, n-olets, ornements, nuances & reprises préservées.",
        "fr-CA" to "Ostina 1.1.0 — Gravure expressive & confort pupitre !\n• Mixer : Tout afficher / Tout masquer, appui long isoler & accordéon fluide.\n• Chargement progressif Verovio (zéro flash blanc, portées squelettes).\n• 26 icônes vectorielles d'instruments (dont cornemuse & percussions).\n• Fidélité MusicXML/MuseScore : liaisons, petites notes, n-olets, ornements, nuances & reprises préservées.",
        "de-DE" to "Ostina 1.1.0 — Ausdrucksstarker Notensatz & Pultkomfort!\n• Mixer: Alle zeigen/ausblenden, Langdruck zum Isolieren & Akkordeon-Karten.\n• Progressives Verovio-Laden (kein weißes Aufblitzen, Skelett-Systeme).\n• 26 eigene Vektor-Instrumentensymbole (inkl. Dudelsack & Schlagzeug).\n• Bessere MusicXML/MuseScore-Treue: Bindebögen, Vorschläge, N-olen, Verzierungen, Dynamik & Wiederholungen.",
        "es-ES" to "Ostina 1.1.0 — ¡Grabado expresivo y comodidad en el atril!\n• Mezclador: Mostrar/ocultar todo, aislar con pulsación larga y acordeón.\n• Carga progresiva Verovio (sin destello blanco, pentagramas esqueleto).\n• 26 iconos vectoriales por instrumento (incl. gaita y percusión).\n• Mayor fidelidad MusicXML/MuseScore: ligaduras, adornos, tresillos, dinámicas y repeticiones.",
        "es-419" to "Ostina 1.1.0 — ¡Grabado expresivo y comodidad en el atril!\n• Mezclador: Mostrar/ocultar todo, aislar con pulsación larga y acordeón.\n• Carga progresiva Verovio (sin destello blanco, pentagramas esqueleto).\n• 26 iconos vectoriales por instrumento (incl. gaita y percusión).\n• Mayor fidelidad MusicXML/MuseScore: ligaduras, adornos, tresillos, dinámicas y repeticiones.",
        "es-US" to "Ostina 1.1.0 — ¡Grabado expresivo y comodidad en el atril!\n• Mezclador: Mostrar/ocultar todo, aislar con pulsación larga y acordeón.\n• Carga progresiva Verovio (sin destello blanco, pentagramas esqueleto).\n• 26 iconos vectoriales por instrumento (incl. gaita y percusión).\n• Mayor fidelidad MusicXML/MuseScore: ligaduras, adornos, tresillos, dinámicas y repeticiones.",
        "pt-PT" to "Ostina 1.1.0 — Gravação expressiva e conforto na estante!\n• Misturador: Mostrar/ocultar tudo, isolar com toque longo e acordeão.\n• Carregamento progressivo Verovio (sem flash branco, pautas esqueleto).\n• 26 ícones vetoriais por instrumento (incl. gaita-de-foles e percussão).\n• Maior fidelidade MusicXML/MuseScore: ligaduras, ornamentos, quiálteras, dinâmicas e repetições.",
        "pt-BR" to "Ostina 1.1.0 — Gravação expressiva e conforto na estante!\n• Misturador: Mostrar/ocultar tudo, isolar com toque longo e acordeão.\n• Carregamento progressivo Verovio (sem flash branco, pautas esqueleto).\n• 26 ícones vetoriais por instrumento (incl. gaita-de-foles e percussão).\n• Maior fidelidade MusicXML/MuseScore: ligaduras, ornamentos, quiálteras, dinâmicas e repetições.",
        "it-IT" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "nl-NL" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats.",
        "pl-PL" to "Ostina 1.1.0 — Expressive engraving & stand comfort!\n• Mixer: Show all / Hide all, long-press isolate & compact accordion cards.\n• Smooth Verovio loading overlay (zero white flash, skeleton staves).\n• 26 individual vector instrument icons (incl. bagpipe & percussion).\n• Richer MusicXML/MuseScore fidelity: ties/slurs, grace notes, tuplets, ornaments, dynamics & preserved repeats."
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
