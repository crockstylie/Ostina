package fr.antoinehory.ostinati.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    private const val EN_NOTE = "Ostinati 1.3.0 — Faster Verovio, touch loops, custom accent & stats!\n" +
        "• Atomic anti-race engraving, redoLayout zoom/rotation & deferred page rendering.\n" +
        "• Full-score Tap-to-Seek (works while paused) & 60 fps long-press drag loops.\n" +
        "• Display sheet (zoom & instrument labels), quick track mixer & clean fullscreen.\n" +
        "• Custom WCAG accent color picker, metadata editing & practice statistics.\n" +
        "• Delete confirmations, scroll memory & filtered score counter."

    private const val FR_NOTE = "Ostinati 1.3.0 — Verovio fluide, boucle tactile, accent perso & stats !\n" +
        "• Gravure atomique anti-courses, zoom/rotation redoLayout & page suivante différée.\n" +
        "• Tap-to-Seek partout (même en pause) & boucle par appui long + glisser 60 fps.\n" +
        "• Modale Affichage (zoom & noms d'instruments), mixeur rapide & plein écran épuré.\n" +
        "• Couleur d'accent personnalisable WCAG, édition métadonnées & stats de travail.\n" +
        "• Confirmations destructives, mémoire de scroll & compteur filtré."

    private const val DE_NOTE = "Ostinati 1.3.0 — Schnelleres Verovio, Touch-Loops, Akzentfarbe & Statistik!\n" +
        "• Atomares Rendering, schnelleres redoLayout-Zoom & verzögerte Folgeseite.\n" +
        "• Tap-to-Seek überall (auch in Pause) & 60-fps-Loops per Gedrückthalten.\n" +
        "• Anzeige-Sheet (Zoom & Instrumentennamen), Schnellmixer & schlichtes Vollbild.\n" +
        "• Eigene WCAG-Akzentfarbe, Metadaten-Bearbeitung & Übestatistik.\n" +
        "• Löschbestätigungen, Scroll-Speicher & gefilterter Zähler."

    private const val ES_NOTE = "Ostinati 1.3.0 — ¡Verovio más rápido, bucles táctiles, color y estadísticas!\n" +
        "• Grabado atómico anti-carreras, zoom redoLayout y página siguiente diferida.\n" +
        "• Tap-to-Seek en toda la partitura (en pausa) y bucles por pulsación larga 60 fps.\n" +
        "• Modal Visualización (zoom y etiquetas), mezclador rápido y pantalla completa limpia.\n" +
        "• Color de acento WCAG personalizado, edición de datos y estadísticas.\n" +
        "• Confirmaciones de borrado, memoria de scroll y contador filtrado."

    private const val PT_NOTE = "Ostinati 1.3.0 — Verovio mais rápido, loops táteis, cor e estatísticas!\n" +
        "• Gravação atómica, zoom redoLayout e renderização diferida da página seguinte.\n" +
        "• Tap-to-Seek em toda a partitura (em pausa) e loops por toque longo 60 fps.\n" +
        "• Modal Visualização (zoom e etiquetas), misturador rápido e ecrã inteiro limpo.\n" +
        "• Cor de destaque WCAG personalizável, edição de dados e estatísticas.\n" +
        "• Confirmações de eliminação, memória de scroll e contador filtrado."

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
