package fr.antoinehory.ostinati.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    private const val EN_NOTE = "Ostinati 1.4.0 — Track sync, articulations, bagpipe graces & Multi-Focus!\n" +
        "• Exact 1:1 track/SVG/MIDI alignment incl. silent parts & full UTF-8 names.\n" +
        "• MuseScore tie sanitizer (no crossed ties or dropped notes) & cache v5.\n" +
        "• Staccato/accent MIDI expression (toggle in Settings) & crisp ~30ms grace notes.\n" +
        "• Full pitched/world percussion icons (roto-toms, marimba, GM 117).\n" +
        "• Additive Multi-Focus & Multi-Solo DAW, unified import dialog & predictive group tags."

    private const val FR_NOTE = "Ostinati 1.4.0 — Synchro pistes, piqués, cornemuse & Multi-Focus !\n" +
        "• Alignement strict 1:1 pistes/SVG/MIDI (pistes muettes & accents UTF-8 intacts).\n" +
        "• Nettoyage auto des liaisons MuseScore croisées & cache v5.\n" +
        "• Restitution staccato/accents (ON/OFF dans Réglages) & ornements ~30 ms.\n" +
        "• Icônes percussions complètes (roto-toms, marimba, GM 117).\n" +
        "• Multi-Focus & Multi-Solo DAW, import unifié (groupe/setlist) & saisie prédictive."

    private const val DE_NOTE = "Ostinati 1.4.0 — Spursynchro, Staccato, Verzierungen & Multi-Fokus!\n" +
        "• Exakte 1:1-Spur/SVG/MIDI-Ausrichtung inkl. stummer Stimmen & UTF-8.\n" +
        "• Bereinigung fehlerhafter MuseScore-Bindebögen & Cache v5.\n" +
        "• Staccato/Akzent-Wiedergabe (Einstellungen) & kurze ~30-ms-Vorschläge.\n" +
        "• Vollständige Schlagzeug-Icons (Roto-Toms, Marimba, GM 117).\n" +
        "• Additives Multi-Fokus/Solo, einheitlicher Import & Tag-Autovervollständigung."

    private const val ES_NOTE = "Ostinati 1.4.0 — ¡Pistas, staccato, adornos y Multi-Foco!\n" +
        "• Alineación exacta 1:1 pista/SVG/MIDI con pistas mudas y UTF-8.\n" +
        "• Limpieza de ligaduras MuseScore cruzadas y caché v5.\n" +
        "• Expresión staccato/acentos (Ajustes) y adornos rápidos de ~30 ms.\n" +
        "• Iconos completos de percusión (roto-toms, marimba, GM 117).\n" +
        "• Multi-Foco y Multi-Solo DAW, importación unificada y etiquetas predictivas."

    private const val PT_NOTE = "Ostinati 1.4.0 — Faixas, staccato, ornamentos e Multi-Foco!\n" +
        "• Alinhamento exato 1:1 faixa/SVG/MIDI com faixas mudas e UTF-8.\n" +
        "• Limpeza de ligaduras MuseScore cruzadas e cache v5.\n" +
        "• Expressão staccato/acentos (Definições) e ornamentos rápidos de ~30 ms.\n" +
        "• Ícones completos de percussão (roto-toms, marimba, GM 117).\n" +
        "• Multi-Foco e Multi-Solo DAW, importação unificada e etiquetas preditivas."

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
