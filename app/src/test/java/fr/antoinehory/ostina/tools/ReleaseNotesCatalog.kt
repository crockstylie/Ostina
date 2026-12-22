package fr.antoinehory.ostina.tools

import java.io.File

object ReleaseNotesCatalog {

    const val MAX_CHARS = 500

    val entries: Map<String, String> = linkedMapOf(
        "en-US" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio vector engraving.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 quick test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition helper.\n• Dedicated Share tab (.ostina & Nearby P2P), full Settings, Info & 5 languages.",
        "en-GB" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio vector engraving.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 quick test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition helper.\n• Dedicated Share tab (.ostina & Nearby P2P), full Settings, Info & 5 languages.",
        "en-AU" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio vector engraving.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 quick test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition helper.\n• Dedicated Share tab (.ostina & Nearby P2P), full Settings, Info & 5 languages.",
        "en-CA" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio vector engraving.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 quick test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition helper.\n• Dedicated Share tab (.ostina & Nearby P2P), full Settings, Info & 5 languages.",
        "fr-FR" to "Ostina 1.0.0 — Première version publique !\n• Pupitre 100 % hors-ligne MusicXML & MuseScore (.mscz/.mscx) gravé par Verovio.\n• Moteur natif TinySoundFont + AAudio (.sf2 perso + test rapide La 440).\n• Mixer Focus 1 clic (dB + 1/√N), boucles A→B, Speed Trainer et assistant transpo.\n• Onglet Partage dédié (.ostina & Nearby P2P), Réglages complets, Infos & 5 langues.",
        "fr-CA" to "Ostina 1.0.0 — Première version publique !\n• Pupitre 100 % hors-ligne MusicXML & MuseScore (.mscz/.mscx) gravé par Verovio.\n• Moteur natif TinySoundFont + AAudio (.sf2 perso + test rapide La 440).\n• Mixer Focus 1 clic (dB + 1/√N), boucles A→B, Speed Trainer et assistant transpo.\n• Onglet Partage dédié (.ostina & Nearby P2P), Réglages complets, Infos & 5 langues.",
        "de-DE" to "Ostina 1.0.0 — Erste öffentliche Version!\n• 100 % Offline-Notenständer für MusicXML & MuseScore (.mscz/.mscx) mit Verovio.\n• Nativer TinySoundFont + AAudio Engine (.sf2 Import & A440-Test).\n• 1-Tipp-Fokus-Mixer (dB + 1/√N), Schleifen A→B, Tempo-Trainer & Transposition.\n• Eigener Teilen-Tab (.ostina & Nearby P2P), Einstellungen, Info & 5 Sprachen.",
        "es-ES" to "Ostina 1.0.0 — ¡Primera versión pública!\n• Atril 100 % offline MusicXML y MuseScore (.mscz/.mscx) con Verovio.\n• Motor nativo TinySoundFont + AAudio (.sf2 propia y prueba La 440).\n• Mezclador Focus 1 toque (dB + 1/√N), bucles A→B, Tempo-Trainer y transposición.\n• Pestaña Compartir (.ostina y Nearby P2P), Ajustes, Info y 5 idiomas.",
        "es-419" to "Ostina 1.0.0 — ¡Primera versión pública!\n• Atril 100 % offline MusicXML y MuseScore (.mscz/.mscx) con Verovio.\n• Motor nativo TinySoundFont + AAudio (.sf2 propia y prueba La 440).\n• Mezclador Focus 1 toque (dB + 1/√N), bucles A→B, Tempo-Trainer y transposición.\n• Pestaña Compartir (.ostina y Nearby P2P), Ajustes, Info y 5 idiomas.",
        "es-US" to "Ostina 1.0.0 — ¡Primera versión pública!\n• Atril 100 % offline MusicXML y MuseScore (.mscz/.mscx) con Verovio.\n• Motor nativo TinySoundFont + AAudio (.sf2 propia y prueba La 440).\n• Mezclador Focus 1 toque (dB + 1/√N), bucles A→B, Tempo-Trainer y transposición.\n• Pestaña Compartir (.ostina y Nearby P2P), Ajustes, Info y 5 idiomas.",
        "pt-PT" to "Ostina 1.0.0 — Primeira versão pública!\n• Estante 100 % offline MusicXML e MuseScore (.mscz/.mscx) com Verovio.\n• Motor nativo TinySoundFont + AAudio (.sf2 própria e teste Lá 440).\n• Misturador Focus 1 toque (dB + 1/√N), loops A→B, tempo e transposição.\n• Separador Partilha (.ostina e Nearby P2P), Definições, Info e 5 idiomas.",
        "pt-BR" to "Ostina 1.0.0 — Primeira versão pública!\n• Estante 100 % offline MusicXML e MuseScore (.mscz/.mscx) com Verovio.\n• Motor nativo TinySoundFont + AAudio (.sf2 própria e teste Lá 440).\n• Misturador Focus 1 toque (dB + 1/√N), loops A→B, tempo e transposição.\n• Aba Compartilhar (.ostina e Nearby P2P), Configurações, Info e 5 idiomas.",
        "it-IT" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition.\n• Dedicated Share tab (.ostina & Nearby P2P), Settings, Info & 5 languages.",
        "nl-NL" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition.\n• Dedicated Share tab (.ostina & Nearby P2P), Settings, Info & 5 languages.",
        "pl-PL" to "Ostina 1.0.0 — First public release!\n• 100% offline MusicXML & MuseScore (.mscz/.mscx) stand with Verovio.\n• TinySoundFont + AAudio native engine with custom .sf2 import & A440 test.\n• 1-tap Focus mixer (dB + 1/√N), loops A→B, Speed Trainer & transposition.\n• Dedicated Share tab (.ostina & Nearby P2P), Settings, Info & 5 languages."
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
