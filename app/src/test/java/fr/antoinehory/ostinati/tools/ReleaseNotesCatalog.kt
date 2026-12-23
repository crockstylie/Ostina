package fr.antoinehory.ostinati.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    private const val EN_NOTE = "Ostinati 1.3.0 — Touch loops, custom accent, stats & smoother Verovio!\n" +
        "• 60 fps long-press loops (framed border, quick clear bar, jump-to-start on Play) & Tap-to-Seek.\n" +
        "• Display sheet, mixer (128 GM instruments with icons & search), clean fullscreen & settings reset.\n" +
        "• Custom WCAG accent color, metadata editing & practice stats.\n" +
        "• Sample scores button on empty library (incl. CC0 Belle qui tient ma vie).\n" +
        "• Delete confirmations, scroll memory & In-App Update prompt."

    private const val FR_NOTE = "Ostinati 1.3.0 — Boucles tactiles, accent perso, stats & Verovio fluide !\n" +
        "• Boucles appui long 60 fps (cadre uniforme, barre avec suppression, départ Play) & Tap-to-Seek.\n" +
        "• Modale Affichage, mixeur (128 instruments GM, icônes & recherche), plein écran propre & reset.\n" +
        "• Couleur d'accent WCAG, édition métadonnées & stats de travail.\n" +
        "• Import d'exemples si bibliothèque vide (dont Belle qui tient ma vie).\n" +
        "• Confirmations destructives & alerte mise à jour Play."

    private const val DE_NOTE = "Ostinati 1.3.0 — Touch-Loops, Akzentfarbe, Statistik & flüssigeres Verovio!\n" +
        "• 60-fps-Loops (Rahmen, Löschen-Leiste, Start bei Play) & Tap-to-Seek.\n" +
        "• Anzeige-Sheet, Mixer (128 GM-Instrumente mit Icons & Suche), Vollbild & Reset.\n" +
        "• Eigene WCAG-Akzentfarbe, Metadaten-Bearbeitung & Übestatistik.\n" +
        "• Beispielpartituren bei leerer Bibliothek (inkl. Belle qui tient ma vie).\n" +
        "• Löschbestätigungen, Scroll-Speicher & In-App-Update-Hinweis."

    private const val ES_NOTE = "Ostinati 1.3.0 — ¡Bucles táctiles, color, estadísticas y Verovio fluido!\n" +
        "• Bucles 60 fps (marco uniforme, barra con borrado, inicio en Play) y Tap-to-Seek.\n" +
        "• Visualización, mezclador (128 GM, iconos y búsqueda), pantalla completa y reset.\n" +
        "• Color de acento WCAG, edición de datos y estadísticas de práctica.\n" +
        "• Partituras de ejemplo si biblioteca vacía (incl. Belle qui tient ma vie).\n" +
        "• Confirmaciones de borrado y aviso de actualización Play."

    private const val PT_NOTE = "Ostinati 1.3.0 — Loops táteis, cor, estatísticas e Verovio fluido!\n" +
        "• Loops 60 fps (moldura uniforme, barra com limpar, início no Play) e Tap-to-Seek.\n" +
        "• Visualização, misturador (128 GM, ícones e pesquisa), ecrã inteiro e reset.\n" +
        "• Cor de destaque WCAG, edição de dados e estatísticas de prática.\n" +
        "• Partituras de exemplo se biblioteca vazia (incl. Belle qui tient ma vie).\n" +
        "• Confirmações de eliminação e aviso de atualização Play."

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
