package fr.antoinehory.ostina.tools

import java.io.File

data class StoreListingCopy(
    val locale: String,
    val languageLabel: String,
    val title: String,
    val shortDescription: String,
    val fullDescription: String
)

object PlayStoreCopyCatalog {

    const val MAX_TITLE_LEN = 30
    const val MAX_SHORT_LEN = 80
    const val MAX_FULL_LEN = 4000

    val listings: List<StoreListingCopy> = listOf(
        StoreListingCopy(
            locale = "en-US",
            languageLabel = "English (Default)",
            title = "Ostina — Offline Sheet Stand",
            shortDescription = "MusicXML & MuseScore stand with 1-tap Focus mixer, transpose & local P2P.",
            fullDescription = """
Ostina is a 100% offline digital music stand designed for band, ensemble, orchestral, and solo musicians.

Import your MusicXML (.musicxml, .xml, .mxl) and MuseScore (.mscz, .mscx v3/v4) scores, practice with crystal-clear Verovio vector engraving, isolate your part in one tap with our acoustic Focus mixer, and share setlists directly between stands with zero cloud or Internet required.

KEY FEATURES
• High-precision Verovio vector engraving (Paper & Night sheet themes, infinite zoom)
• Native C++ TinySoundFont + AAudio real-time audio engine (import your own .sf2 SoundFonts + A440 quick test)
• 1-tap Acoustic Focus mixer (logarithmic dB curve + 1/√N background compensation, Solo, Mute, Pan)
• Loops A→B, rehearsal section markers, metronome, count-in & progressive Speed Trainer
• Organological Transposition Helper (30 instruments / 5 families) with live tessitura gauge & ±8va suggestion
• Ordered Setlists with background preloading, groups/tags, favorites & batch import (99+ files, folders, .zip)
• Bluetooth HID page-turner pedal support with anti-bounce debounce and custom mapping
• Stand comfort: keep screen on, Eco dim mode (15% after 120s paused), touch lock
• 100% offline Nearby Connections P2P sharing (PIN rooms, Leader/Collaborative rights, Stand sync) & portable .ostina archives

PRIVACY & OPEN SOURCE
• Zero INTERNET permission, zero ads, zero trackers, zero Firebase, zero accounts
• Free and open source software licensed under GNU GPLv3
            """.trimIndent()
        ),
        StoreListingCopy(
            locale = "fr-FR",
            languageLabel = "Français",
            title = "Ostina — Pupitre hors-ligne",
            shortDescription = "Partitions MusicXML/MuseScore, mixer Focus 1 clic, transpo & partage P2P.",
            fullDescription = """
Ostina est un pupitre numérique 100 % hors-ligne pensé pour les musiciens de fanfare, d’ensemble, d’orchestre et les autodidactes.

Importez vos partitions MusicXML (.musicxml, .xml, .mxl) et MuseScore (.mscz, .mscx v3/v4), profitez d’une gravure vectorielle Verovio irréprochable, isolez votre voix en un clic grâce au mixer acoustique Focus, et partagez vos setlists en répétition sans Internet ni compte cloud.

FONCTIONNALITÉS CLÉS
• Gravure vectorielle Verovio haute précision (thèmes Papier & Nuit indépendants, zoom infini)
• Moteur audio natif C++ TinySoundFont + AAudio temps réel (SoundFonts .sf2 perso + test rapide La 440)
• Mixer acoustique Focus 1 clic (courbe dB + compensation 1/√N du fond, Solo, Mute, Pan)
• Boucles A→B, repères de section, métronome, décompte et boucle progressive (Speed Trainer)
• Assistant de Transposition organologique (30 instruments / 5 familles) avec jauge de tessiture & suggestion ±8va
• Setlists ordonnées avec préchargement N+1, groupes/tags, favoris et import en lot (99+ fichiers, dossiers, .zip)
• Support natif des pédales tourne-page Bluetooth HID avec anti-rebond et mapping configurable
• Confort pupitre : écran allumé, Mode Éco (15 % après 120 s en pause), verrou anti-touche
• Partage P2P Nearby Connections 100 % local (salons PIN, Chef/Collab, Synchro Pupitre) & paquets portables .ostina

CONFIDENTIALITÉ & OPEN SOURCE
• Zéro permission INTERNET, zéro pub, zéro traceur, zéro Firebase, zéro compte
• Logiciel libre sous licence GNU GPLv3
            """.trimIndent()
        ),
        StoreListingCopy(
            locale = "de-DE",
            languageLabel = "Deutsch",
            title = "Ostina — Offline Notenständer",
            shortDescription = "MusicXML & MuseScore offline: Fokus-Mixer, Transposition & P2P-Teilen.",
            fullDescription = """
Ostina ist ein 100 % offline nutzbarer digitaler Notenständer für Blasmusik, Ensembles, Orchester und Solisten.

Importiere MusicXML- (.musicxml, .xml, .mxl) und MuseScore-Partituren (.mscz, .mscx v3/v4), übe mit gestochen scharfem Verovio-Vektorsatz, isoliere deine Stimme mit einem Tipp im Fokus-Mixer und teile Setlists direkt lokal ohne Internet oder Cloud.

FUNKTIONEN
• Verovio-Vektorgravur (Papier- & Nachtdesign unabhängig, stufenloser Zoom)
• Nativer C++ TinySoundFont + AAudio Audio-Engine (.sf2 Import + schneller A440-Test)
• Akustischer Fokus-Mixer (dB-Kurve + 1/√N-Kompensation, Solo, Mute, Pan)
• Schleifen A→B, Abschnittsmarken, Metronom, Vorzähler & Tempo-Trainer
• Transpositionshelfer (30 Instrumente / 5 Familien) mit Tonumfang-Anzeige & ±8va-Vorschlag
• Geordnete Setlists, Gruppen, Favoriten & Stapelimport (99+ Dateien, Ordner, .zip)
• Bluetooth-HID-Pedalunterstützung mit Entprellung & freier Tastenbelegung
• Komfort: Bildschirm aktiv, Öko-Modus (15 % nach 120 s Pause), Tastensperre
• Lokales Nearby-P2P-Teilen (PIN-Räume, Leitung/Kollaborativ, Pult-Sync) & .ostina-Archive

DATENSCHUTZ & OPEN SOURCE
• Keine INTERNET-Berechtigung, keine Werbung, keine Tracker, kein Cloud-Konto
• Freie Software unter GNU GPLv3
            """.trimIndent()
        ),
        StoreListingCopy(
            locale = "es-ES",
            languageLabel = "Español",
            title = "Ostina — Atril sin conexión",
            shortDescription = "Partituras MusicXML/MuseScore, mezclador Focus, transposición y P2P local.",
            fullDescription = """
Ostina es un atril digital 100 % sin conexión diseñado para bandas, conjuntos, orquestas y músicos solistas.

Importa tus partituras MusicXML (.musicxml, .xml, .mxl) y MuseScore (.mscz, .mscx v3/v4), lee con grabado vectorial Verovio nítido, aísla tu voz en un toque con el mezclador Focus y comparte setlists directamente en el ensayo sin Internet ni cuentas.

CARACTERÍSTICAS
• Grabado vectorial Verovio (temas Papel y Noche independientes, zoom infinito)
• Motor nativo C++ TinySoundFont + AAudio (SoundFonts .sf2 propias + prueba La 440)
• Mezclador acústico Focus 1 toque (curva dB + compensación 1/√N, Solo, Silenciar, Pan)
• Bucles A→B, marcas de sección, metrónomo, cuenta atrás y entrenador de tempo
• Asistente de Transposición (30 instrumentos / 5 familias) con tesitura y sugerencia ±8va
• Setlists ordenadas, grupos, favoritos e importación por lotes (99+ archivos, carpetas, .zip)
• Soporte para pedales Bluetooth HID con antirrebote y mapeo configurable
• Comodidad de atril: pantalla encendida, modo Eco y bloqueo táctil
• Compartición local Nearby P2P (salas PIN, Director/Colab, Sync) y archivos .ostina

PRIVACIDAD Y CÓDIGO ABIERTO
• Sin permiso INTERNET, sin anuncios, sin rastreadores, sin Firebase, sin cuentas
• Software libre bajo licencia GNU GPLv3
            """.trimIndent()
        ),
        StoreListingCopy(
            locale = "pt-PT",
            languageLabel = "Português",
            title = "Ostina — Estante offline",
            shortDescription = "Partituras MusicXML/MuseScore, mixer Focus, transposição e P2P local.",
            fullDescription = """
Ostina é uma estante digital 100 % offline criada para bandas, grupos, orquestras e músicos a solo.

Importe partituras MusicXML (.musicxml, .xml, .mxl) e MuseScore (.mscz, .mscx v3/v4), leia com gravação vetorial Verovio, isole a sua voz num toque com o misturador Focus e partilhe setlists diretamente no ensaio sem Internet nem contas na nuvem.

FUNCIONALIDADES
• Gravação vetorial Verovio (temas Papel e Noite independentes, zoom infinito)
• Motor nativo C++ TinySoundFont + AAudio (SoundFonts .sf2 próprias + teste Lá 440)
• Misturador acústico Focus 1 toque (curva dB + compensação 1/√N, Solo, Silenciar, Pan)
• Loops A→B, secções, metrónomo, contagem inicial e treinador de tempo
• Assistente de Transposição (30 instrumentos / 5 famílias) com tessitura e sugestão ±8va
• Setlists ordenadas, grupos, favoritos e importação em lote (99+ ficheiros, pastas, .zip)
• Suporte a pedais Bluetooth HID com antirresalto e mapeamento configurável
• Conforto em estante: ecrã ligado, modo Eco e bloqueio tátil
• Partilha local Nearby P2P (salas PIN, Maestro/Colab, Sync) e arquivos .ostina

PRIVACIDADE E CÓDIGO ABERTO
• Sem permissão INTERNET, sem anúncios, sem rastreadores, sem Firebase, sem contas
• Software livre sob licença GNU GPLv3
            """.trimIndent()
        )
    )

    fun validateAll() {
        listings.forEach { item ->
            require(item.title.length <= MAX_TITLE_LEN) {
                "Title too long for ${item.locale}: ${item.title.length} > $MAX_TITLE_LEN"
            }
            require(item.shortDescription.length <= MAX_SHORT_LEN) {
                "Short description too long for ${item.locale}: ${item.shortDescription.length} > $MAX_SHORT_LEN"
            }
            require(item.fullDescription.length <= MAX_FULL_LEN) {
                "Full description too long for ${item.locale}: ${item.fullDescription.length} > $MAX_FULL_LEN"
            }
        }
    }

    fun writeAll(projectRoot: File) {
        validateAll()
        val metadataDir = File(projectRoot, "docs/play_store_assets/metadata")
        listings.forEach { item ->
            val dir = File(metadataDir, item.locale).apply { mkdirs() }
            File(dir, "title.txt").writeText(item.title + "\n", Charsets.UTF_8)
            File(dir, "short_description.txt").writeText(item.shortDescription + "\n", Charsets.UTF_8)
            File(dir, "full_description.txt").writeText(item.fullDescription + "\n", Charsets.UTF_8)
        }

        val md = buildString {
            appendLine("# Ostina — Google Play Store Copy (5 Locales)")
            appendLine()
            appendLine("> Auto-generated by `./gradlew :app:generatePlayStoreAssets`.")
            appendLine()
            listings.forEach { item ->
                appendLine("## ${item.languageLabel} (`${item.locale}`)")
                appendLine()
                appendLine("**Title** (${item.title.length}/$MAX_TITLE_LEN)")
                appendLine("```")
                appendLine(item.title)
                appendLine("```")
                appendLine()
                appendLine("**Short description** (${item.shortDescription.length}/$MAX_SHORT_LEN)")
                appendLine("```")
                appendLine(item.shortDescription)
                appendLine("```")
                appendLine()
                appendLine("**Full description** (${item.fullDescription.length}/$MAX_FULL_LEN)")
                appendLine("```")
                appendLine(item.fullDescription)
                appendLine("```")
                appendLine()
            }
        }
        File(projectRoot, "PLAY_STORE.md").writeText(md, Charsets.UTF_8)
    }
}
