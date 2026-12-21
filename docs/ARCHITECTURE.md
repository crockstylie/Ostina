# ARCHITECTURE.md — Architecture & Cartographie du Code (Ostina)

> Ce document décrit les Use Cases nominaux, l'architecture Clean MVVM découplée, les 7 écrans minimalistes, le pipeline d'import/transposition/lecture, le confort pupitre, le social hors-ligne Nearby, le générateur d'assets Play Store, les perspectives V2/V3 et la cartographie des fichiers.

---

## 1. Use Cases Nominaux Validés

- **Acteur** : Musicien (fanfare, ensemble médiéval, orchestre, conservatoire ou autodidacte) souhaitant importer ses partitions MusicXML / MuseScore, organiser ses setlists de répétition, isoler sa voix en 1 clic, adapter la tonalité à son instrument, boucler des passages difficiles et partager ses partitions en répétition sans dépendre d'Internet.
- **Parcours 1 — Import & Bibliothèque (`LibraryScreen` & `PlaylistsScreen`)** :
  1. Import via sélecteur Android (SAF) ou intention « Ouvrir avec Ostina » de fichiers `.musicxml`, `.xml`, `.mxl`, `.mscz`, `.mscx`, `.gp3/.gp4/.gp5/.gpx/.gp` ou paquets `.ostina`.
  2. Le parseur domaine convertit les `.mscz/.mscx` (MuseScore 3 & 4) en `ScoreDocument` + MusicXML canonique stocké localement dans l'espace privé de l'app (avec journalisation douce d'éventuels `ImportWarning` sans crash).
  3. Classement par **Groupes / Tags** (*Fanfare*, *Médiéval*, *Perso*…), recherche instantanée et création de **Playlists / Setlists** ordonnées avec mode d'enchaînement pupitre.
- **Parcours 2 — Répétition sur Pupitre (`ScoreReaderScreen`)** :
  1. Affichage plein écran Edge-to-Edge avec choix indépendant du **thème de la partition** (**Papier classique** ou **Nuit inversé Obsidienne**).
  2. Lecture audio polyphonique avec curseur fluide `60 fps` piloté par l'`AtomicLong` du moteur audio.
  3. **Boucles A/B instinctives** : tap mesure A → tap mesure B, ou 1 tap sur un repère de section (`A`, `B`, `Refrain`), ou sélection du morceau entier. Surlignage **Limetine (`#B4E619`)** + option **Boucle progressive** (ex. `70 % → 100 %` par pas de `+5 %`).
  4. **Tempo à la volée** (`25 %..200 %` ou BPM cible), **Métronome** intégré et **Décompte (Count-in)** configurable (0, 1 ou 2 mesures avant départ).
  5. Confort scène : `keepScreenOn`, dimming batterie intelligent quand en pause, **Verrou anti-touche** et support natif des **pédales tourne-page Bluetooth** (événements clavier HID standard).
- **Parcours 3 — Mixer Acoustique « Focus 1 Clic » (`MixerSheet`)** :
  1. Liste des voix/pistes de la partition avec bouton **Focus Limetine** en 1 tap : la voix choisie passe à `0 dB` (`100 %`) et les $N$ autres pistes actives sont automatiquement abaissées avec compensation d'énergie $1/\sqrt{N}$ autour de `-14 dB` (réglable).
  2. Un second tap sur la piste Focus passe en **Solo pur** (toutes les autres voix coupées à `-∞ dB`) ; un troisième tap revient au mix normal.
  3. Réglages détaillés par piste : Volume logarithmique (dB), Mute, Solo, Panoramique, réassignation de programme MIDI. Tous les réglages sont mémorisés par partition dans Room.
- **Parcours 4 — Transposition Helper & Tessitures (`TransposeSheet`)** :
  1. Mode libre : décalage global de `-12` à `+12` demi-tons.
  2. Mode **Instrument Helper** : sélection « Partition écrite pour **[Instrument source]** → Je joue sur **[Mon instrument]** » (ex. *Tuba en Ut clé de Fa* → *Euphonium en Sib clé de Sol*).
  3. Le moteur recalcule la partition transposée en MusicXML (intervalle, changement de clé, armure enharmonique propre) et affiche immédiatement un **indicateur de tessiture** (notes hors zone confortable/extrême) avec bouton **`±8va` en 1 clic** pour recentrer l'octave.
- **Parcours 5 — Social Maîtrisé 100 % Hors-Ligne (`NearbyLobbyScreen` & `.ostina`)** :
  1. Un musicien ouvre un **Pupitre Partagé Local** via **Google Nearby Connections (`P2P_STAR`)** — **Ouvert** ou **Privé (PIN 4 chiffres)**, en mode **Lecture seule (Chef)** ou **Collaboratif (Écriture)**.
  2. Partage en 1 clic d'une partition ou d'une Setlist complète aux musiciens présents (zéro Internet, zéro compte).
  3. Option **Synchro Pupitre** : l'hôte pilote le morceau actif, la mesure ou la boucle A/B sur tous les appareils connectés.
  4. Carnet local d'**Amis de confiance** (Room) pour approuver en 1 tap les membres réguliers + export/import de paquets portables `.ostina`.

---

## 2. Vue d'Ensemble (Clean MVVM, UDF & Moteurs Découplés)

```mermaid
flowchart LR
    UI["Compose UI (7 écrans Obsidienne & Limetine)"] -->|UiEvent| VM["ViewModels (Library / Playlists / Reader / Nearby / Settings)"]
    VM -->|StateFlow<UiState>| UI
    VM <--> Domain["domain/ (Kotlin Pur : ScoreDocument, .mscz/MusicXML, Transposer, InstrumentCatalog, MixerGainCalculator, LoopController)"]
    VM <--> Viewport["ScoreViewportEngine (Interface) ──▶ AlphaTabViewportEngine (V1)"]
    VM <--> Audio["ScoreAudioEngine (Interface) ──▶ AlphaSynthAudioEngine (V1) [AtomicLong tick]"]
    VM <--> Repo["OstinaRepository (Room SSOT + Stockage privé partitions & .sf2)"]
    VM <--> Prefs["UserPreferencesRepository (DataStore)"]
    VM <--> Nearby["NearbyTransport (Play Services Nearby P2P_STAR)"]
```

> **Règle d'or (`ADR-002`)** : Le domaine Kotlin pur produit le **MusicXML canonique déjà transposé** et les **gains acoustiques déjà calculés**. `ScoreViewportEngine` et `ScoreAudioEngine` sont des adaptateurs interchangeables : **AlphaTab + AlphaSynth** en V1, remplaçables ou complétables par **Verovio (C++/JNI + SVG) + TinySoundFont (`tsf.h`) + `AudioTrack`** en V2 sans modifier le domaine ni les écrans.

---

## 3. Organisation des Packages (`fr.antoinehory.ostina`)

```text
fr.antoinehory.ostina/
├── OstinaApplication.kt                  # Singletons paresseux (Room, DataStore, Repositories, NearbyController)
├── MainActivity.kt                       # LocaleHelper, SplashScreen, enableEdgeToEdge(), Intent import fichier, OstinaNavHost
├── domain/                               # KOTLIN PUR (zéro import android.*, 100 % testable sur JVM)
│   ├── model/
│   │   ├── ScoreDocument.kt              # Modèle canonique interne (métadonnées, parties, portées, mesures, voix, notes, repères)
│   │   ├── ScoreTrackInfo.kt             # Identité piste (index, nom, canal MIDI, programme, clé/transposition d'origine)
│   │   ├── RehearsalSection.kt           # Repères de répétition (A, B, Refrain…) et plages de mesures détectées
│   │   ├── PracticePreset.kt             # Réglages mémorisés par partition (mix, focus, tempo, boucles nommées, transposition)
│   │   ├── LoopRange.kt                  # Boucle A/B + configuration Boucle Progressive (startRatio, stepRatio, maxRatio, repeatsPerStep)
│   │   └── ImportWarning.kt              # Avertissements non-bloquants lors du parsing .mscz / MusicXML
│   ├── parser/
│   │   ├── ScoreFormat.kt                # MUSIC_XML, MXL, MSCX, MSCZ, GUITAR_PRO, OSTINA_PACKAGE
│   │   ├── MusicXmlParser.kt             # Parseur MusicXML (partwise & timewise) -> ScoreDocument
│   │   ├── MusicXmlSerializer.kt         # Sérialiseur déterministe ScoreDocument -> MusicXML canonique (UTF-8)
│   │   ├── MuseScoreParser.kt            # Convertisseur .mscx (MuseScore 3 & 4, table TPC complète) -> ScoreDocument
│   │   └── ScoreArchiveExtractor.kt      # Contrat pur pour décompression .mxl / .mscz / .ostina (via java.util.zip)
│   ├── music/
│   │   ├── PitchMath.kt                  # MIDI, Tonal Pitch Class (TPC), cercle des quintes, enharmonie propre
│   │   ├── ClefType.kt                   # TREBLE, BASS, ALTO, TENOR, TREBLE_8VB, TREBLE_8VA, PERCUSSION
│   │   ├── InstrumentProfile.kt          # Définition organologique (tonalité écrite, offset diatonique/chromatique, clé, tessitures)
│   │   ├── InstrumentCatalog.kt          # Catalogue complet (Cuivres Ut/Sib/Mib/Fa, Bois, Cordes, Accordéon, Flûtes, Voix)
│   │   ├── TranspositionPlan.kt          # Calcul delta chromatique/diatonique, armure cible, changement de clé, décalage octave
│   │   ├── TessituraReport.kt            # Analyse des notes hors tessiture confortable/extrême + recommandation ±8va
│   │   └── MusicXmlTransposer.kt         # Transposition complète d'un ScoreDocument (notes, armures, clés, altérations)
│   ├── mixer/
│   │   ├── TrackMixState.kt              # État d'une piste (volumeSlider01, muted, solo, pan, midiProgramOverride)
│   │   ├── FocusModeState.kt             # NONE, FOCUS(trackIndex, duckDb), SOLO(trackIndex)
│   │   └── MixerGainCalculator.kt        # Courbe dB logarithmique + compensation énergie 1/sqrt(N) pour Focus 1 clic
│   ├── playback/
│   │   ├── LoopController.kt             # Machine à états boucles A/B + boucle progressive + calcul décompte (Count-in)
│   │   ├── ScoreViewportEngine.kt        # INTERFACE abstraite rendu partition, thème Papier/Nuit, hit-testing mesures, surlignage boucle
│   │   └── ScoreAudioEngine.kt           # INTERFACE abstraite playback, AtomicLong tick, tempo, mixer, métronome, SoundFont (.sf2)
│   └── packaging/
│       └── OstinaPackageManifest.kt      # Schéma JSON portable des archives .ostina (partition + presets + setlist)
├── data/
│   ├── engine/
│   │   └── alphatab/
│   │       ├── AlphaTabViewportEngine.kt # Implémentation V1 ScoreViewportEngine (wrapping AlphaTabView isolé)
│   │       ├── AlphaSynthAudioEngine.kt  # Implémentation V1 ScoreAudioEngine (AlphaSynth + AtomicLong tick + SoundFont)
│   │       └── SoundFontStorage.kt       # Gestion .sf2 embarquée par défaut + import SAF dans filesDir/soundfonts/
│   ├── storage/
│   │   ├── ScoreFileStorage.kt           # Stockage privé des originaux, MusicXML canoniques et export/import .ostina
│   │   └── ScoreImportPipeline.kt        # Orchestration SAF -> détection format -> parsing -> sauvegarde Room & disque
│   ├── local/
│   │   ├── AppDatabase.kt                # RoomDatabase (ostina.db) + Migrations explicites + export schéma JSON
│   │   ├── entity/
│   │   │   ├── ScoreEntity.kt            # Métadonnées partition, chemins, groupes/tags, preset JSON, dernière ouverture
│   │   │   ├── PlaylistEntity.kt         # Playlists / Setlists nommées + groupe associé
│   │   │   ├── PlaylistItemEntity.kt     # Table de liaison ordonnée (position) Playlist <-> Score
│   │   │   └── TrustedPeerEntity.kt      # Carnet local d'amis de confiance Nearby (deviceId hashé, pseudo, groupe, auto-approve)
│   │   └── dao/
│   │       ├── ScoreDao.kt
│   │       ├── PlaylistDao.kt
│   │       └── TrustedPeerDao.kt
│   ├── preferences/
│   │   ├── UserPreferencesRepository.kt  # DataStore (thème UI, thème partition, .sf2 active, focusDuckDb, countIn, keepScreenOn, pédale BT, langue)
│   │   └── LocaleHelper.kt               # Per-App Language API 33+ LocaleManager / API 29-32 SharedPreferences
│   ├── repository/
│   │   └── OstinaRepository.kt           # SSOT Room + Fichiers + Presets + Export/Import .ostina
│   └── nearby/
│       ├── NearbyPermissions.kt          # Permissions Android 10-16 pédagogiques (neverForLocation sur API 31+)
│       ├── NearbyProtocol.kt             # Messages JSON (@Serializable) : Handshake, PIN, Droits R/RW, StandSyncCommand, TransferMeta
│       ├── NearbyTransport.kt            # Interface commune + Implémentation Play Services Nearby (P2P_STAR)
│       ├── InMemoryNearbyTransport.kt    # Harnais loopback JVM déterministe pour tests bout en bout
│       └── NearbySessionController.kt    # Gestionnaire autoritaire de session (Hôte/Client, PIN, Lecture seule / Collaboratif, Synchro Pupitre)
└── ui/
    ├── theme/                            # OstinaTheme, Color (Obsidienne #0B0D10, Limetine #B4E619, Clair Papier), Type (Plus Jakarta Sans tnum)
    ├── common/                           # LocalizedLabels.kt, PedalKeyHandler.kt (pédales Bluetooth HID), Formatters.kt
    ├── components/                       # OstinaComponents (boutons, puces Limetine, badges groupes, états vides, dialogues)
    ├── navigation/                       # OstinaNavHost (LIBRARY, PLAYLISTS, READER, NEARBY, SETTINGS, INFO)
    ├── library/                          # LibraryViewModel, LibraryRoute, LibraryScreen (recherche, filtres Groupes, import SAF, reprise rapide)
    ├── playlists/                        # PlaylistsViewModel, PlaylistsRoute, PlaylistsScreen (Setlists, drag/reorder, mode enchaînement pupitre)
    ├── reader/                           # ScoreReaderViewModel, ScoreReaderRoute, ScoreReaderScreen + AlphaTabHostView (AndroidView isolé)
    │   ├── MixerSheet.kt                 # BottomSheet Mixer : Focus 1 clic Limetine, Solo/Mute, faders dB, pan, programme MIDI
    │   ├── TransposeSheet.kt             # BottomSheet Transposition : ±12, Instrument Helper, clé, alerte tessiture & ±8va
    │   └── LoopBarOverlay.kt             # Contrôleur boucles A/B, repères sections, boucle progressive & boucles sauvegardées
    ├── nearby/                           # NearbyLobbyViewModel, NearbyLobbyRoute, NearbyLobbyScreen (Hôte/Rejoindre, PIN, R/RW, Amis de confiance)
    ├── settings/                         # SettingsViewModel, SettingsRoute, SettingsScreen (Thèmes, SoundFont .sf2, Audio/Focus, Pupitre/Pédale, Langue)
    └── info/                             # InfoScreen (standard Antoine « Crock » Hory + Licence GNU GPLv3 + Crédits Open Source)

app/src/test/java/fr/antoinehory/ostina/
├── domain/                               # Tests unitaires JVM exhaustifs (MusicXML, .mscz v3/v4, Transposer, Tessiture, MixerGain, Loops)
├── data/nearby/                          # Tests protocole & loopback hôte <-> 2 clients (InMemoryNearbyTransport)
└── tools/                                # GÉNÉRATEUR D'ASSETS PLAY STORE (./gradlew :app:generatePlayStoreAssets)
    ├── PlayStoreAssetGeneratorTest.kt
    ├── PlayStoreGraphicsRenderer.kt      # Icône 512x512, bannière 1024x500, 5 screenshots 1080x1920 x 5 langues + planches de revue
    ├── PlayStoreCopyCatalog.kt           # Textes Play Store 5 langues + PLAY_STORE.md + metadata/
    └── ReleaseNotesCatalog.kt            # Notes de version 15 locales XML (<= 500 car.)
```

---

## 4. Cartographie des Fichiers du Projet

*Mettre à jour ce tableau à chaque création, modification structurante ou suppression de fichier.*

| Chemin relatif | Responsabilité | Statut |
| :--- | :--- | :--- |
| `AGENTS.md` | Point d'entrée IA, index documentaire, skills, stack et garde-fous | Actif |
| `docs/ARCHITECTURE.md` | Architecture complète, 7 écrans, découplage moteurs, Nearby et cartographie | Actif |
| `docs/MUSIC_ENGINES_SPEC.md` | Spécifications techniques parseurs, transposition, mixer dB/$1/\sqrt{N}$, AlphaTab & Nearby | Actif |
| `docs/CODING_STANDARDS.md` | Standards Kotlin/Compose, audio `sample-accurate`, wrapping AlphaTab, batterie & R8 | Actif |
| `docs/ROADMAP.md` | Suivi d'avancement en 6 lots V1 (+ annexes V2/V3) | Actif |
| `docs/DECISIONS.md` | Journal des décisions d'architecture (ADR-001 à ADR-014) | Actif |
| `README.md` | Présentation générale, licence GPLv3 et commandes Gradle | Actif |
| `CHANGELOG.md` | Historique des versions | Actif |
| `PLAY_STORE.md` | Fiche Play Store 5 langues (`en`, `fr`, `de`, `es`, `pt`) | Actif |
| `docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt` | Notes de version multi-locales Play Console (15 balises) | Actif |
| `POLITIQUE_DE_CONFIDENTIALITE.md` | Politique de confidentialité officielle (100 % offline) | Actif |
| `app/build.gradle.kts` | Configuration `:app` (`fr.antoinehory.ostina`, SDK 37, R8 global, KSP, Room, DataStore, AlphaTab, Nearby) | À initialiser (Lot 1) |
| `gradle/libs.versions.toml` | Catalogue des dépendances Version Catalog | À initialiser (Lot 1) |
| `app/src/main/keepRules/rules.keep` | Règles R8/ProGuard AGP 9 (`EdgeToEdge.enable`, Serialization, AlphaTab) | À créer (Lot 1) |

---

## 5. Ergonomie Pupitre, Batterie & Pédales Bluetooth

1. **Double thématisation (UI vs Partition)** :
   - Le thème global de l'application suit **Obsidienne & Limetine (Sombre)**, **Clair** ou **Système**.
   - Indépendamment, le lecteur propose un commutateur rapide **Papier / Nuit** sur la partition (en mode Papier, fond blanc doux `#FAFBF8` non éblouissant ; en mode Nuit, encre ivoire sur fond Obsidienne `#0B0D10` optimisé OLED).
2. **Mode Pupitre & Batterie (`keepScreenOn`)** :
   - `Modifier.keepScreenOn()` actif uniquement sur `ScoreReaderScreen` (configurable).
   - En pause, après `120 s` d'inactivité (option Éco Pupitre), abaissement doux de luminosité (`screenBrightness = 0.15f`) avec restauration instantanée au premier tap (premier tap non destructif : ne lance pas la lecture par erreur).
   - **Verrou anti-touche** : bouton cadenas discret verrouillant la sélection de boucle et le zoom accidentel pendant qu'on tourne les pages.
3. **Pédales Tourne-Page Bluetooth** :
   - Interception des événements clavier matériels standards (`KeyEvent.KEYCODE_DPAD_RIGHT`, `KEYCODE_PAGE_DOWN`, `KEYCODE_DPAD_LEFT`, `KEYCODE_PAGE_UP`, `KEYCODE_SPACE`, `KEYCODE_ENTER`) dans `PedalKeyHandler.kt` sans aucune dépendance Bluetooth propriétaire :
     - Page suivante / précédente (ou morceau suivant/précédent en fin de partition dans une Setlist).
     - Lecture / Pause sur `SPACE` ou action mappable dans `SettingsScreen`.

---

## 6. Perspectives Architecture V2 / V3 (Hors Périmètre V1)

Ces évolutions sont préparées par l'architecture mais **ne doivent pas être implémentées en V1** :
- **V2.1 — Backend Alternatif Verovio + TinySoundFont (`tsf.h`)** : implémentation alternative de `ScoreViewportEngine` (Verovio C++/JNI → SVG + `renderToTimemap()`) et `ScoreAudioEngine` (`tsf.h` + `AudioTrack` + métronome PCM Kotlin + limiteur doux `tanh`), sélectionnable par moteur ou en remplacement transparent si des limites de gravure AlphaTab apparaissent.
- **V2.2 — Annotations & Édition légère** : couche d'annotations vectorielles (doigtés, nuances, respiration, coups d'archet/langue) sauvegardée dans le paquet `.ostina`, puis édition simple de notes/mesures directement sur `ScoreDocument`.
- **V3 — Générateur de Partition à l'Écoute (100 % Offline)** :
  - Phase 1 : capture micro / fichier audio monophonique via algorithme DSP pur Kotlin (autocorrélation YIN / pYIN + détection d'onsets + quantification rythmique → `ScoreDocument`).
  - Phase 2 : transcription polyphonique embarquée via modèle open source léger TFLite / ONNX Runtime (ex. *Basic Pitch*) exécuté localement sur l'appareil.
