# 🚀 Fiche Google Play Store — Ostina (Modèle v1.0.0)

> **Fichier modèle prêt pour le générateur automatisé** `./gradlew :app:generatePlayStoreAssets` (`PlayStoreCopyCatalog.kt` & `ReleaseNotesCatalog.kt` — Lot 6).
> Langues natives gérées : **`en-US` (défaut)**, **`fr-FR`**, **`de-DE`**, **`es-ES`**, **`pt-PT`**.
> Limites vérifiées par JUnit : Titre ≤ 30 car. | Courte ≤ 80 car. | Complète ≤ 4000 car. | Release Notes ≤ 500 car.

## 🎨 Assets générés dans `docs/play_store_assets/`

| Asset | Spécification | Chemin généré |
| :--- | :--- | :--- |
| **Icône Play Store** | `512 × 512 px` PNG 32-bit | `docs/play_store_assets/play_store_icon_512x512.png` |
| **Feature Graphic (Bannière)** | `1024 × 500 px` PNG 32-bit | `docs/play_store_assets/play_store_feature_graphic_1024x500.png` |
| **Screenshots (×5 × 5 langues)** | `1080 × 1920 px` PNG (9:16) | `docs/play_store_assets/screenshots/<locale>/01..05_*.png` |
| **Planches de revue Screenshots** | `2760 × 1060 px` PNG (×5 langues) | `docs/play_store_assets/screenshots/screenshots_overview_<locale>.png` |
| **Textes par locale** | `.txt` prêts Play Console / Fastlane | `docs/play_store_assets/metadata/<locale>/{title,short_description,full_description}.txt` |
| **Notes de version multi-locales** | Format XML Play Console (15 locales, ≤ 500 car.) | `docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt` |

## 🌍 Aperçu des Titres & Descriptions courtes

| Locale | Titre (≤ 30) | Description courte (≤ 80) |
| :--- | :--- | :--- |
| **`en-US`** | `Ostina — Score Practice` | `Offline open-source sheet music player: 1-tap voice focus, loops & transpose.` |
| **`fr-FR`** | `Ostina — Pupitre & Boucles` | `Lecteur de partitions libre hors-ligne : focus voix 1 clic, boucles & transpo.` |
| **`de-DE`** | `Ostina — Noten & Loops` | `Offline Open-Source-Notenplayer: 1-Tap-Stimmenfokus, Loops & Transponieren.` |
| **`es-ES`** | `Ostina — Partituras y Loops` | `Lector libre sin conexión: enfoque de voz en 1 toque, bucles y transposición.` |
| **`pt-PT`** | `Ostina — Partituras e Loops` | `Leitor livre offline: foco de voz em 1 toque, loops, transposição e setlists.` |

---

## 🌐 `en-US` — English (Default)

**Titre** : `Ostina — Score Practice`

**Description courte** : Offline open-source sheet music player: 1-tap voice focus, loops & transpose.

**Description complète** :

```text
Practice smarter on your music stand with Ostina — an open-source (GNU GPLv3), 100% offline, ad-free sheet music player built for real rehearsals.

🎼 IMPORT YOUR SCORES & BUILD SETLISTS
• Open MusicXML (.musicxml, .xml, .mxl), MuseScore 3 & 4 (.mscz, .mscx) and portable .ostina packages with crisp vector SMuFL sheet music engraving.
• Organize your library by groups/tags and build ordered practice playlists (setlists) for seamless transitions on stage or in rehearsal.
• Every score remembers your personal mix, focus voice, tempo, saved loops and transposition.

🎚️ 1-TAP VOICE FOCUS MIXER & CUSTOM SOUNDFONTS
• Hit Focus on your part to bring it to full clarity while automatically balancing all other voices cleanly in the background — whether you play in a duo or a 15-part brass band. Tap again for pure Solo.
• Full per-track controls (logarithmic dB faders, Mute, Solo, Pan, MIDI program).
• Built-in lightweight GM SoundFont ready offline out of the box, plus import your own .sf2 SoundFont anytime.

🔁 SMART A/B LOOPS, TEMPO & TRANSPOSITION HELPER
• Tap measures or rehearsal sections to loop any passage, with optional Progressive Loop mode (e.g., 70% → 100% by +5% steps).
• Real-time tempo control (25%–200%), built-in metronome and 1–2 bar count-in.
• Instrument Transposition Helper ("Written for C Tuba → Play on Bb Euphonium") with automatic clef switching, clean enharmonic key signatures, range warnings and 1-tap ±8va shift.

🎛️ MUSIC STAND COMFORT & OFFLINE GROUP SHARING
• Minimalist Obsidian & Limetine dark/light UI with an independent Paper / Night score display toggle.
• Keep-screen-on with battery eco dimming, touch lock and native Bluetooth page-turner pedal support.
• Share scores or full setlists locally with bandmates via offline Nearby Connections (open or 4-digit PIN, read-only conductor or collaborative mode, optional stand sync). Zero cloud, zero accounts, zero tracking.
```

## 🌐 `fr-FR` — Français

**Titre** : `Ostina — Pupitre & Boucles`

**Description courte** : Lecteur de partitions libre hors-ligne : focus voix 1 clic, boucles & transpo.

**Description complète** :

```text
Répétez efficacement sur votre pupitre avec Ostina — un lecteur de partitions open source (GNU GPLv3), 100 % hors-ligne et sans publicité, pensé pour être simple, rapide et pratique au quotidien.

🎼 IMPORTEZ VOS PARTITIONS & CRÉEZ VOS SETLISTS
• Ouvrez vos fichiers MusicXML (.musicxml, .xml, .mxl), MuseScore 3 & 4 (.mscz, .mscx) et paquets portables .ostina avec une gravure vectorielle nette à tout niveau de zoom.
• Organisez votre bibliothèque par groupes (Fanfare, Médiéval, Perso…) et préparez vos playlists de travail pour enchaîner vos morceaux en 1 tap.
• Chaque partition mémorise automatiquement votre mixage, votre voix Focus, votre tempo, vos boucles et votre transposition.

🎚️ MIXER « FOCUS 1 CLIC » & SOUNDFONTS .SF2
• Un clic sur Focus met votre voix au premier plan tout en baissant harmonieusement toutes les autres pistes en fond (compensation acoustique intelligente, en duo comme en fanfare). Un second clic passe en Solo pur.
• Contrôles complets par piste (faders dB, Mute, Solo, Pan, instrument MIDI).
• SoundFont General MIDI légère embarquée pour jouer hors-ligne immédiatement + import libre de vos propres SoundFonts (.sf2).

🔁 BOUCLES A/B, TEMPO & TRANSPOSITION HELPER
• Surlignez une mesure, une phrase ou un repère de section (A, B, Refrain) pour boucler à l'infini, avec mode Boucle progressive (ex. 70 % → 100 % par paliers de +5 %).
• Tempo à la volée (25 %–200 %), métronome intégré et décompte (1 ou 2 mesures) avant départ.
• Assistant de transposition organologique (« Partition écrite pour Tuba en Ut → Je joue sur Euphonium en Sib ») : changement de clé automatique, armure enharmonique propre, alerte de tessiture et décalage ±8va en 1 clic.

🎛️ CONFORT PUPITRE & PARTAGE LOCAL HORS-LIGNE
• Interface minimaliste Obsidienne & Limetine (Sombre/Clair) avec thème de partition indépendant (Papier ou Nuit).
• Écran allumé avec mode Éco batterie, verrou anti-touche et support natif des pédales tourne-page Bluetooth.
• Partagez vos partitions et playlists en répétition sans Internet via Nearby (salon ouvert ou PIN 4 chiffres, mode Chef lecture seule ou Collaboratif, synchro pupitre). Zéro compte, zéro pub, zéro serveur payant.
```

## 🌐 `de-DE` — Deutsch

**Titre** : `Ostina — Noten & Loops`

**Description courte** : Offline Open-Source-Notenplayer: 1-Tap-Stimmenfokus, Loops & Transponieren.

**Description complète** :

```text
Übe entspannter am Notenpult mit Ostina — dem Open-Source-Notenplayer (GNU GPLv3), 100 % offline, werbefrei und kompromisslos praxisnah.

🎼 NOTEN IMPORTIEREN & SETLISTS VERWALTEN
• Unterstützt MusicXML (.musicxml, .xml, .mxl), MuseScore 3 & 4 (.mscz, .mscx) und portable .ostina-Pakete in gestochen scharfem Vektor-Notensatz.
• Sortiere deine Bibliothek nach Gruppen und erstelle geordnete Übungs-Playlists (Setlists).
• Jede Partitur speichert Mix, Fokus-Stimme, Tempo, Loops und Transposition automatisch.

🎚️ 1-TAP-STIMMENFOKUS & EIGENE SOUNDFONTS (.SF2)
• Mit einem Tipp auf Fokus rückt deine Stimme klar nach vorn, während alle Begleitstimmen akustisch ausgewogen im Hintergrund bleiben. Ein zweiter Tipp schaltet auf reines Solo.
• Kompletter Mixer pro Spur (dB-Fader, Mute, Solo, Pan, MIDI-Programm).
• Leichte GM-SoundFont offline integriert + Import eigener .sf2-SoundFonts.

🔁 A/B-LOOPS, TEMPO & TRANSPONIER-HELFER
• Markiere einzelne Takte oder Abschnitte für Endlos-Loops inkl. progressivem Tempo-Training (z. B. 70 % → 100 %).
• Tempo in Echtzeit (25 %–200 %), Metronom und Einzähler (1–2 Takte).
• Instrumenten-Transponierhelfer mit Schlüsselwechsel, sauberer Enharmonik, Tonumfang-Warnung und 1-Tap ±8va.

🎛️ PULT-KOMFORT & OFFLINE-GRUPPENTEILEN
• Minimalistisches Obsidian-&-Limetine-Design mit unabhängigem Papier-/Nachtmodus für Noten.
• Display-Wachhaltefunktion mit Energiespar-Dimming, Touch-Sperre und Bluetooth-Blätterpedal-Support.
• Teile Partituren und Setlists lokal ohne Internet per Nearby (offen oder 4-stelliger PIN, Nur-Lesen oder Kollaborativ). Keine Werbung, kein Konto, keine Cloud.
```

## 🌐 `es-ES` — Español

**Titre** : `Ostina — Partituras y Loops`

**Description courte** : Lector libre sin conexión: enfoque de voz en 1 toque, bucles y transposición.

**Description complète** :

```text
Ensaya con total comodidad con Ostina — un lector de partituras de código abierto (GNU GPLv3), 100 % sin conexión y sin anuncios, diseñado para el atril real.

🎼 IMPORTA TUS PARTITURAS Y CREA SETLISTS
• Compatible con MusicXML (.musicxml, .xml, .mxl), MuseScore 3 y 4 (.mscz, .mscx) y paquetes portátiles .ostina con grabado vectorial nítido.
• Organiza tu biblioteca por grupos y crea listas de ensayo ordenadas.
• Cada partitura recuerda tu mezcla, voz destacada, tempo, bucles y transposición.

🎚️ MEZCLADOR «FOCUS EN 1 TOQUE» Y SOUNDFONTS .SF2
• Un toque en Focus destaca tu voz al máximo mientras atenúa de forma equilibrada el resto de instrumentos. Un segundo toque activa Solo puro.
• Control completo por pista (faders en dB, Mute, Solo, Pan, instrumento MIDI).
• SoundFont GM ligera integrada sin conexión + importación de tus propios archivos .sf2.

🔁 BUCLES A/B, TEMPO Y ASISTENTE DE TRANSPOSICIÓN
• Selecciona compases o secciones para repetir en bucle, con modo Bucle Progresivo (ej. 70 % → 100 %).
• Tempo al vuelo (25 %–200 %), metrónomo y cuenta atrás (1–2 compases).
• Asistente de transposición por instrumento con cambio de clave, armadura limpia, aviso de tesitura y ajuste ±8va en 1 toque.

🎛️ COMODIDAD DE ATRIL Y COMPARTICIÓN LOCAL OFFLINE
• Interfaz minimalista Obsidiana y Limetine (Oscuro/Claro) con modo de partitura independiente (Papel o Noche).
• Pantalla siempre activa con ahorro de batería, bloqueo táctil y soporte para pedales Bluetooth.
• Comparte partituras y playlists en el ensayo sin Internet mediante Nearby (abierto o PIN de 4 dígitos, solo lectura o colaborativo). Cero cuentas, cero anuncios, cero nube.
```

## 🌐 `pt-PT` — Português

**Titre** : `Ostina — Partituras e Loops`

**Description courte** : Leitor livre offline: foco de voz em 1 toque, loops, transposição e setlists.

**Description complète** :

```text
Ensaie com mais fluidez na estante com o Ostina — um leitor de partituras open source (GNU GPLv3), 100 % offline e sem anúncios, criado para ensaios reais.

🎼 IMPORTE PARTITURAS E CRIE SETLISTS
• Suporta MusicXML (.musicxml, .xml, .mxl), MuseScore 3 e 4 (.mscz, .mscx) e pacotes portáteis .ostina com gravura vetorial nítida.
• Organize a biblioteca por grupos e monte playlists de ensaio ordenadas.
• Cada partitura guarda automaticamente mistura, voz em foco, andamento, loops e transposição.

🎚️ MISTURADOR «FOCO EM 1 TOQUE» E SOUNDFONTS .SF2
• Um toque em Foco destaca a sua voz enquanto reduz de forma equilibrada todas as outras vozes em fundo. Um segundo toque ativa Solo puro.
• Controlo completo por faixa (faders em dB, Mute, Solo, Pan, instrumento MIDI).
• SoundFont GM leve integrada offline + importação das suas próprias SoundFonts (.sf2).

🔁 LOOPS A/B, ANDAMENTO E ASSISTENTE DE TRANSPOSIÇÃO
• Selecione compassos ou secções para repetir em loop, incluindo Loop Progressivo (ex. 70 % → 100 %).
• Andamento em tempo real (25 %–200 %), metrónomo integrado e contagem inicial (1–2 compassos).
• Assistente de transposição por instrumento com mudança de clave, armação limpa, alerta de tessitura e ajuste ±8va em 1 toque.

🎛️ CONFORTO DE ESTANTE E PARTILHA LOCAL OFFLINE
• Design minimalista Obsidiana e Limetine (Escuro/Claro) com tema de partitura independente (Papel ou Noite).
• Ecrã sempre ligado com poupança de bateria, bloqueio tátil e suporte nativo para pedais Bluetooth.
• Partilhe partituras e playlists no ensaio sem Internet via Nearby (aberto ou PIN de 4 dígitos, só leitura ou colaborativo). Zero anúncios, zero contas, zero nuvem.
```
