# ARCHITECTURE.md — Architecture & Cartographie du Code (Ostinati)

> Ce document décrit les Use Cases nominaux, l'architecture Clean MVVM découplée, les 7 écrans minimalistes (spécification visuelle détaillée dans [`docs/UI_UX_SPEC.md`](./UI_UX_SPEC.md) et prototype interactif [`docs/UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html)), le pipeline d'import/transposition/lecture, le confort pupitre, le social hors-ligne Nearby, le générateur d'assets Play Store, les perspectives V2/V3 et la cartographie des fichiers.

---

## 1. Use Cases Nominaux Validés

- **Acteur** : Musicien (fanfare, ensemble médiéval, orchestre, conservatoire ou autodidacte) souhaitant importer ses partitions MusicXML / MuseScore, organiser ses setlists de répétition, isoler sa voix en 1 clic, adapter la tonalité à son instrument, boucler des passages difficiles et partager ses partitions en répétition sans dépendre d'Internet.
- **Parcours 1 — Import & Bibliothèque (`LibraryScreen` & `PlaylistsScreen`)** :
  1. **Navigation basse épurée à 3 onglets max** : `LIBRARY` (*Bibliothèque*), `PLAYLISTS` (*Setlists*), `NEARBY` (*Nearby*). Les écrans `SettingsScreen` et `InfoScreen` sont accessibles depuis l'en-tête de la Bibliothèque.
  2. Import via sélecteur Android (SAF, FAB étendu `＋ Importer` Limetine) ou intention « Ouvrir avec Ostinati » de fichiers `.musicxml`, `.xml`, `.mxl`, `.mscz`, `.mscx` ou paquets `.ostinati`.
  3. Le parseur domaine convertit les `.mscz/.mscx` (MuseScore 3 & 4) en `ScoreDocument` + MusicXML canonique stocké localement dans l'espace privé de l'app (avec journalisation douce d'éventuels `ImportWarning` sans crash).
  4. **Accueil `LibraryScreen`** : logo vectoriel Double Croissant + compteur tabulaire, recherche instantanée, puces de filtres par **Groupes / Tags** (*Tous*, *Fanfare*, *Médiéval*, *Perso*…), carte Hero « Reprendre la répétition » (`Mes. X / Y` + progression Limetine), et liste des partitions avec pastilles de presets mémorisés.
  5. **Setlists `PlaylistsScreen`** : bouton pilule `＋ Nouvelle`, cartes avec badge de groupe, compteur tabulaire (`X morceaux • ~Y min`), aperçu des 3 premiers titres et CTA pleine largeur **« Lancer sur pupitre → »**.
- **Parcours 2 — Répétition sur Pupitre (`ScoreReaderScreen`)** :
  1. **Barre haute minimaliste (`48.dp`)** : Retour (`←`), titre tronqué + sous-titre tabulaire `Mes. X / Y`, bascule 1 tap **Papier / Nuit** (thème partition indépendant sans re-parse XML), et **Verrou anti-touche** (`🔓 / 🔒`, Limetine quand actif).
  2. **Zone Partition (~80 % de la hauteur)** : hôte Verovio SVG plein cadre, **overlay de chargement progressif thématisé** (zéro flash blanc, portées squelettes + barre Limetine par étape, `ADR-019`), curseur fluide `60 fps` piloté par l'`AtomicLong` du moteur audio, repères de section cliquables (`[A]`, `[B]`, `[C]`), surlignage **Limetine translucide (`rgba(180,230,25,0.18)` + liseré `#B4E619`)** des boucles A/B et **préservation des marqueurs système** (reprises, voltas, nuances, repères) lors du filtrage sélectif de pupitres (`ADR-018`).
  3. **Bandeau de boucle active & mini tiroir Tempo** : bandeau affiché uniquement si une boucle A/B est active (`🔁 Mes. A → B` + bascule rapide **Boucle progressive `70% → 100%`** + `×`) ; mini tiroir Tempo dépliable (`25 %..200 %`, BPM, Métronome ON/OFF, Décompte `0 | 1 | 2` mesures).
  4. **Dock inférieur à 1 main (5 emplacements)** : `Tempo` (`100%` / BPM), `Boucle` (2 taps `A → B`), `Play / Pause` (bouton rond central Limetine `48.dp`), `Mixer` (pastille Limetine si Focus/Solo actif), `Transpo` (badge actif : `Ut`, `Sib +8va`, `+2`…).
  5. Confort scène : `keepScreenOn`, dimming batterie intelligent quand en pause, **Verrou anti-touche** et support natif des **pédales tourne-page Bluetooth** (événements clavier HID standard).
- **Parcours 3 — Mixer Acoustique « Focus 1 Clic » (`MixerSheet` — max ~62 % hauteur)** :
  1. BottomSheet à hauteur maîtrisée (~62 %) laissant la partie supérieure de la partition visible au-dessus du scrim.
  2. **Contrôles globaux `Tout afficher` / `Tout masquer` (Lot 7 — `ADR-019`)** et liste des voix/pistes avec **icônes vectorielles individuelles par instrument**, gain effectif temps réel (`0.0 dB`, `-18.8 dB`, `-∞ dB`) et **bouton Focus Limetine à cycle 3 états** : Tap 1 = `FOCUS` (piste à `0 dB`, les $N$ pistes de fond compensées en $1/\sqrt{N}$ autour de `-14 dB`), Tap 2 = `SOLO` (autres à `-∞ dB`), Tap 3 = `Normal`. Les pistes masquées se replient en **bloc accordéon d'une seule ligne compacte (`~48.dp`)**.
  3. Bouton **Mute (`M`)** dédié (rouge doux si actif), fader logarithmique continu (`-48 dB .. 0 dB`), Panoramique et réassignation de programme MIDI.
  4. Pied de tiroir : slider global d'atténuation du fond (`-24 dB .. -6 dB`) + ligne SoundFont active (`TimGM6mb.sf2`) avec action **Importer `.sf2`**. Tous les réglages sont mémorisés par partition dans Room.
- **Parcours 4 — Transposition Helper & Tessitures (`TransposeSheet` — max ~65 % hauteur)** :
  1. BottomSheet à 2 onglets : **`Assistant Instrument`** (`source` → `target`, ex. *Tuba en Ut clé de Fa* → *Euphonium en Sib clé de Sol*) et **`Demi-tons (±12)`** (slider + remise à 0).
  2. Carte résumé instantané (`Clé Fa → Sol • +14 demi-tons • Armure Sib (-2) → Do (0)`).
  3. **Jauge visuelle de tessiture** (plage confortable vs plage réelle) : encart Ambre (`#F59E0B`) si notes hors tessiture avec bouton Limetine pleine largeur **`+8va (Recommandé)`** (ou `-8va`), ou encart Limetine doux **`Tessiture idéale ✓`** avec réinitialisation d'octave discrète.
- **Parcours 5 — Social Maîtrisé 100 % Hors-Ligne (`NearbyLobbyScreen` & `.ostinati`)** :
  1. En-tête *Pupitre Local* avec badge Limetine `100 % Hors-ligne • Nearby P2P` et switch segmenté **`Créer un pupitre` | `Rejoindre`**.
  2. **Carte Code PIN géant Limetine tabulaire (`4 8 2 1`)** + bascule rapide `🔒 Privé (PIN)` / `🔓 Ouvert` via **Google Nearby Connections (`P2P_STAR`)**.
  3. Sélecteur de droits **`Chef (Lecture seule)`** vs **`Collaboratif (Écriture)`** et switch **Synchro Pupitre** (pilote morceau actif, mesure et boucles A/B sur tous les appareils connectés).
  4. Liste des musiciens connectés (nom + instrument + badge `Ami de confiance ✓` issu de Room) et CTA bas pleine largeur **« Partager la setlist (`.ostinati`) »**.

---

## 2. Vue d'Ensemble (Clean MVVM, UDF & Moteurs Découplés)

```mermaid
flowchart LR
    UI["Compose UI (7 écrans Obsidienne & Limetine)"] -->|UiEvent| VM["ViewModels (Library / Playlists / Reader / Nearby / Settings)"]
    VM -->|StateFlow<UiState>| UI
    VM <--> Domain["domain/ (Kotlin Pur : ScoreDocument, .mscz/MusicXML, Transposer, InstrumentCatalog, MixerGainCalculator, LoopController)"]
    VM <--> Viewport["ScoreViewportEngine (Interface) ──▶ VerovioViewportEngine (SVG SMuFL + Timemap 100% Offline)"]
    VM <--> Audio["ScoreAudioEngine (Interface) ──▶ TsfNativeAudioEngine (C/C++ tsf.h + tml.h + AAudio 16 KB)"]
    VM <--> Repo["OstinatiRepository (Room SSOT + Stockage privé partitions & .sf2)"]
    VM <--> Prefs["UserPreferencesRepository (DataStore)"]
    VM <--> Nearby["NearbyTransport (Play Services Nearby P2P_STAR)"]
```

> **Règle d'or (`ADR-002` & `ADR-015`)** : Le domaine Kotlin pur produit le **MusicXML canonique déjà transposé** et les **gains acoustiques déjà calculés**. `VerovioViewportEngine` grave la partition en SVG vectoriel SMuFL 100 % hors-ligne **et** génère simultanément le flux MIDI standard (`renderToMIDI`) + la `timemap` exacte (`renderToTimemap`) transmis à `TsfNativeAudioEngine` (`tsf.h` + `tml.h` + `AAudio` C/C++ aligné 16 Ko), garantissant une synchronisation note-par-note mathématiquement indéréglable.

---

## 3. Organisation des Packages (`fr.antoinehory.ostinati`)

```text
fr.antoinehory.ostinati/
├── OstinatiApplication.kt                  # Singletons paresseux (Room, DataStore, Repositories, NearbyController)
├── MainActivity.kt                       # LocaleHelper, SplashScreen, enableEdgeToEdge(), Intent import fichier, OstinatiNavHost
├── domain/                               # KOTLIN PUR (zéro import android.*, 100 % testable sur JVM)
│   ├── model/
│   │   ├── ScoreDocument.kt              # Modèle canonique interne (métadonnées, parties, portées, mesures, voix, notes, repères)
│   │   ├── ScoreTrackInfo.kt             # Identité piste (index, nom, canal MIDI, programme, clé/transposition d'origine)
│   │   ├── RehearsalSection.kt           # Repères de répétition (A, B, Refrain…) et plages de mesures détectées
│   │   ├── PracticePreset.kt             # Réglages mémorisés par partition (mix, focus, tempo, boucles nommées, transposition)
│   │   ├── LoopRange.kt                  # Boucle A/B + configuration Boucle Progressive (startRatio, stepRatio, maxRatio, repeatsPerStep)
│   │   └── ImportWarning.kt              # Avertissements non-bloquants lors du parsing .mscz / MusicXML
│   ├── parser/
│   │   ├── MusicXmlParser.kt             # Parseur MusicXML (partwise & timewise) -> ScoreDocument
│   │   ├── MusicXmlSerializer.kt         # Sérialiseur déterministe ScoreDocument -> MusicXML canonique (UTF-8)
│   │   ├── MuseScoreParser.kt            # Convertisseur .mscx (MuseScore 3 & 4, table TPC complète) -> ScoreDocument
│   │   └── ScoreArchiveExtractor.kt      # Contrat pur pour décompression .mxl / .mscz / .ostinati (via java.util.zip)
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
│       └── OstinatiPackageManifest.kt      # Schéma JSON portable des archives .ostinati (partition + presets + setlist)
├── data/
│   ├── engine/
│   │   ├── verovio/
│   │   │   ├── VerovioViewportEngine.kt      # Implémentation V1 ScoreViewportEngine (SVG SMuFL + MIDI + Timemap)
│   │   │   └── VerovioScoreHostView.kt       # Hôte isolé WebViewAssetLoader 100% offline + curseur Limetine 60 fps
│   │   └── tsf/
│   │       ├── TsfNativeAudioEngine.kt       # Implémentation V1 ScoreAudioEngine (horloge atomique + commandes mix/boucle)
│   │       ├── TsfNativeBridge.kt            # Pont JNI minimal vers libostinati_audio.so (aligné 16 Ko)
│   │       └── SoundFontStorage.kt           # Gestion TimGM6mb.sf2 embarquée + import SAF dans filesDir/soundfonts/
│   ├── storage/
│   │   ├── ScoreFileStorage.kt           # Stockage privé des originaux, MusicXML canoniques et export/import .ostinati
│   │   └── ScoreImportPipeline.kt        # Orchestration SAF -> détection format -> parsing -> sauvegarde Room & disque
│   ├── local/
│   │   ├── AppDatabase.kt                # RoomDatabase (ostinati.db) + Migrations explicites + export schéma JSON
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
│   │   └── OstinatiRepository.kt           # SSOT Room + Fichiers + Presets + Export/Import .ostinati
│   └── nearby/
│       ├── NearbyPermissions.kt          # Permissions Android 10-16 pédagogiques (neverForLocation sur API 31+)
│       ├── NearbyProtocol.kt             # Messages JSON (@Serializable) : Handshake, PIN, Droits R/RW, StandSyncCommand, TransferMeta
│       ├── NearbyTransport.kt            # Interface commune + Implémentation Play Services Nearby (P2P_STAR)
│       ├── InMemoryNearbyTransport.kt    # Harnais loopback JVM déterministe pour tests bout en bout
│       └── NearbySessionController.kt    # Gestionnaire autoritaire de session (Hôte/Client, PIN, Lecture seule / Collaboratif, Synchro Pupitre)
└── ui/
    ├── theme/                            # OstinatiTheme, Color (Obsidienne #0B0D10, Limetine #B4E619, Clair Papier), Type (Plus Jakarta Sans tnum)
    ├── common/                           # LocalizedLabels.kt, PedalKeyHandler.kt (pédales Bluetooth HID), Formatters.kt
    ├── components/                       # OstinatiComponents (boutons, puces Limetine, badges groupes, états vides, dialogues)
    ├── navigation/                       # OstinatiNavHost (barre basse 3 onglets LIBRARY/PLAYLISTS/NEARBY + READER, SETTINGS, INFO)
    ├── library/                          # LibraryViewModel, LibraryRoute, LibraryScreen (logo Double Croissant, recherche, puces Groupes, Hero, FAB Importer)
    ├── playlists/                        # PlaylistsViewModel, PlaylistsRoute, PlaylistsScreen (Setlists, bouton + Nouvelle, aperçu 3 titres, CTA pupitre)
    ├── reader/                           # ScoreReaderViewModel, ScoreReaderRoute, ScoreReaderScreen (barre 48.dp, ~80% SVG, dock 1 main 5 slots) + VerovioScoreHostView
    │   ├── MixerSheet.kt                 # BottomSheet (~62% max) : Focus Limetine 3 états (Focus/Solo/Normal), Mute, faders dB, ducking & .sf2
    │   ├── TransposeSheet.kt             # BottomSheet (~65% max) : onglets Instrument / ±12, carte résumé, jauge visuelle de tessiture & +8va/-8va
    │   └── LoopBarOverlay.kt             # Bandeau boucle active, boucle progressive & mini tiroir Tempo / Métronome / Décompte
    ├── nearby/                           # NearbyLobbyViewModel, NearbyLobbyRoute, NearbyLobbyScreen (badge P2P, PIN géant Limetine, Chef/Collab, Synchro Pupitre, .ostinati)
    ├── settings/                         # SettingsViewModel, SettingsRoute, SettingsScreen (Thèmes, SoundFont .sf2, Audio/Focus, Pupitre/Pédale, Langue)
    └── info/                             # InfoScreen (standard Antoine « Crock » Hory + Licence GNU GPLv3 + Crédits Open Source)

app/src/test/java/fr/antoinehory/ostinati/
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
| `docs/UI_UX_SPEC.md` | Référentiel Design System & UX/UI, tokens Obsidienne/Limetine + Clair, écrans & BottomSheets | Actif |
| `docs/UI_UX_PROTOTYPE.html` | Prototype HTML interactif de référence validé (écrans, dock 1 main, Mixer, Transpo, Nearby) | Actif |
| `docs/MUSIC_ENGINES_SPEC.md` | Spécifications techniques parseurs, transposition, mixer dB/$1/\sqrt{N}$, Verovio, `tsf.h` 16 Ko & Nearby | Actif |
| `docs/CODING_STANDARDS.md` | Standards Kotlin/Compose/NDK, audio C++ `sample-accurate` 16 Ko, hôte Verovio, batterie & R8 | Actif |
| `docs/ROADMAP.md` | Suivi d'avancement en 6 lots V1 + Lot 7 v1.1.0 (+ annexes V2/V3) | Actif |
| `docs/DECISIONS.md` | Journal des décisions d'architecture (ADR-001 à ADR-019) | Actif |
| `README.md` | Présentation générale, licence GPLv3 et commandes Gradle | Actif |
| `CHANGELOG.md` | Historique des versions | Actif |
| `app/src/main/java/fr/antoinehory/ostinati/ui/share/ShareScreen.kt` | Écran Partage & Export `.ostinati` (4 onglets, recherche, Nearby P2P optionnel) | Actif (Lot 6) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/settings/SettingsScreen.kt` | Réglages complets DataStore (aperçu thèmes, profil `InstrumentCatalog`, `.sf2` + La 440, pupitre, pédale HID, sauvegardes, langue, reset) | Actif (Lot 6) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/info/InfoScreen.kt` | À propos (standard Antoine « Crock » Hory, confidentialité 100 % offline, GPLv3 & crédits) | Actif (Lot 6) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/components/InstrumentIconHelper.kt` | Mapping `InstrumentFamily` → icônes vectorielles XML `ic_instrument_*.xml` & libellés | Actif (Lot 6) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/util/LocaleHelper.kt` | Application dynamique de la langue in-app (`SYS / FR / EN / DE / ES / PT`) | Actif (Lot 6) |
| `app/src/main/java/fr/antoinehory/ostinati/data/engine/tsf/SoundFontTestTone.kt` | Génération & lecture d'un `La 440` SMF éphémère pour tester toute SoundFont `.sf2` | Actif (Lot 6) |
| `app/src/test/java/fr/antoinehory/ostinati/tools/*` | Générateur d'assets Play Store (`:app:generatePlayStoreAssets`) : icône, bannière, 5×5 screenshots, `PLAY_STORE.md`, metadata & release notes | Actif (Lot 6) |
| `PLAY_STORE.md` | Fiche Play Store 5 langues (`en`, `fr`, `de`, `es`, `pt`) | Actif |
| `docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt` | Notes de version multi-locales Play Console (15 balises) | Actif |
| `POLITIQUE_DE_CONFIDENTIALITE.md` | Politique de confidentialité officielle (100 % offline) | Actif |
| `app/build.gradle.kts` | Configuration `:app` (`fr.antoinehory.ostinati`, SDK 37, R8 global, NDK/CMake 16 Ko, Coroutines, SplashScreen) | Actif (Lot 1) |
| `gradle/libs.versions.toml` | Catalogue des dépendances Version Catalog | Actif (Lot 1) |
| `app/src/main/keepRules/rules.keep` | Règles R8/ProGuard AGP 9 (`EdgeToEdge.enable*`, méthodes `native`, `domain.**`) | Actif (Lot 1) |
| `app/src/main/assets/soundfonts/TimGM6mb.sf2` | SoundFont General MIDI libre embarquée (5,9 Mo, GPLv2) | Actif (Lot 1) |
| `app/src/main/assets/verovio/verovio-toolkit-wasm.js` | Bundle officiel Verovio 6.5.0 WASM/SMuFL 100 % hors-ligne (LGPLv3) | Actif (Lot 1) |
| `app/src/main/assets/verovio/index.html` | Hôte local Verovio SVG/MIDI/Timemap avec pagination progressive (`IntersectionObserver` / `getPageWithElement`) servi via `WebViewAssetLoader` (zéro réseau) | Actif (Lot 1) |
| `app/src/main/cpp/CMakeLists.txt` | Build CMake C++17 NDK r28c (`-O3`, sans `-ffast-math`, `-Wl,-z,max-page-size=16384`) | Actif (Lot 1) |
| `app/src/main/cpp/third_party/tsf.h` | TinySoundFont (MIT) — synthèse SoundFont2 temps réel | Actif (Lot 1) |
| `app/src/main/cpp/third_party/tml.h` | TinyMidiLoader (ZLIB) — constantes et référence MIDI | Actif (Lot 1) |
| `app/src/main/cpp/smf_track_parser.h` | Parseur SMF Type 0/1 C++17 : mapping 1 `MTrk` → 1 canal virtuel `tsf.h` (0-based, ignore `MTrk 0` méta-seul) | Actif (Lot 1) |
| `app/src/main/cpp/ostinati_audio_engine.h` | Moteur audio temps réel C++17 (`AAudio` paresseux + `tsf.h` 64 canaux virtuels + soft-clip transparent + télémétrie) | Actif (Lot 1) |
| `app/src/main/cpp/ostinati_audio_engine.cpp` | Callback temps réel (`-15 dB`, 64 voix, `0.75..0.98` soft-clip, `burst × 4`, reconnexion casque, horloge atomique) | Actif (Lot 1) |
| `app/src/main/cpp/jni_bridge.cpp` | Pont JNI minimal `libostinati_audio.so` → `TsfNativeBridge` (mix 0-based & `OstinatiAudioDiag`) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/data/engine/tsf/TsfNativeBridge.kt` | Déclarations JNI `external fun` isolées pour `libostinati_audio.so` | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/data/engine/verovio/VerovioViewportEngine.kt` | Adaptateur viewport Verovio (`ScoreRenderRequest`, `MeasureHitBox`, `timemap` O(log M)) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/data/engine/verovio/VerovioScoreHostView.kt` | Hôte Compose isolé Verovio SVG offline + curseur Limetine 60 fps + Tap-to-Seek | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/data/engine/tsf/TsfNativeAudioEngine.kt` | Adaptateur audio natif `tsf.h` + `AAudio` 16 Ko (`AudioFocus`, noisy receiver, `OstinatiAudioDiag`, `TimGM6mb.sf2`) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/OstinatiApplication.kt` | Classe Application 100 % hors-ligne | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/MainActivity.kt` | Edge-to-Edge, SplashScreen, préchargement `TimGM6mb.sf2`, import SAF & Intent `VIEW` | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/theme/OstinatiTheme.kt` | Direction Artistique Obsidienne & Limetine (Sombre/Clair) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/theme/Type.kt` | Typographie OFL Plus Jakarta Sans (4 graisses + `tnum`) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/model/ScoreDocument.kt` | Modèle domaine pur (`ScoreDocument`, `ScoreFormat`, `ImportWarning`, `LoopRange`, `SheetThemeMode`) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/PitchMathTpc.kt` | Table officielle MuseScore TPC -> `(step, alter)` + octave | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/ScoreArchiveExtractor.kt` | Extraction ZIP `.mxl`/`.mscz` sécurisée (anti Zip Slip, `EntityResolver` offline) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/XmlTextDecoder.kt` | Décodeur texte XML pur Kotlin (BOM UTF-8 / UTF-16 LE / UTF-16 BE) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/MusicXmlParser.kt` | Parseur MusicXML pur Kotlin (partwise & timewise) | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/MuseScoreParser.kt` | Parseur MuseScore 3 & 4 (`.mscx`) vers `ScoreDocument` | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/MusicXmlSerializer.kt` | Sérialiseur MusicXML 3.1 canonique | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/playback/ScoreEngines.kt` | Interfaces découplées `ScoreViewportEngine`, `ScoreAudioEngine`, `ScoreRenderRequest` & `ScoreTimemapEntry` | Actif (Lot 1) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/ScoreReaderViewModel.kt` | ViewModel lecteur 100 % découplé des moteurs (Lot 1 & Lot 2) | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/ScoreReaderScreen.kt` | Écran lecteur (SAF, Play/Pause/Stop, Papier/Nuit, Mixer, Boucles, `CursorTickBadge` isolé) | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/mixer/MixerGainCalculator.kt` | Courbe logarithmique dB, Focus 1 clic ($1/\sqrt{N}$), Solo/Mute/Pan | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/playback/LoopController.kt` | Machine à états boucles A/B, sections, boucles nommées & Speed Trainer | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/data/storage/SoundFontStorage.kt` | Stockage privé `.sf2` + validation RIFF `sfbk` sur `Dispatchers.IO` | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/MixerSheet.kt` | Feuille modale Mixer Focus 1 clic, faders dB, pan, ducking & `.sf2` + accordéon & visibilité globale (Lot 7) | Actif (Lot 7) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/ScoreEngravingOverlay.kt` | Overlay de chargement progressif thématisé Verovio (portées squelettes, barre Limetine, 0 FPS dès `READY`) | Actif (Lot 7) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/LoopBarOverlay.kt` | Bandeau boucle A/B + feuille modale Tempo, Métronome, Décompte & Speed Trainer | Actif (Lot 2) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/parser/RepeatVoltaUnfolder.kt` | Dérouleur déterministe des reprises `\|: :\|` et voltas `1.` / `2.` (ADR-017) | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/music/PitchMath.kt` | Mathématiques de hauteurs, enharmonie `[-6, +6]`, préférence `Auto/♯/♭` et tracker d'altérations accidentelles | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/music/InstrumentCatalog.kt` | Catalogue organologique (cuivres, bois, cordes, diatonique, guitare, SATB) + auto-détection source | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/music/TessituraReport.kt` | Analyseur de tessiture en MIDI concert (`% Confort/Tendu/Hors`, mesures critiques, recommandation `±8va`) | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/music/MusicXmlTransposer.kt` | Transformation DOM MusicXML *in-place* sans perte (mode Instrument concert / Global sans percussions + `<harmony>`) | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/music/MusicXmlPartFilter.kt` | Filtre DOM MusicXML *in-place* pur Kotlin par `<part>` et `<staff>` (SVG-only, audio complet conservé) | Actif (Pré-Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/TransposeSheet.kt` | Feuille modale Transposition & Tessiture (`Mon instrument` / `Tonalité globale`, favoris, `-8va/0/+8va`, `Auto/♯/♭`) | Actif (Lot 3) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/model/MiniJson.kt` | Codec JSON pur Kotlin sans dépendance externe ni réflexion R8 | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/model/PracticePreset.kt` | Modèle & codec JSON du preset de travail (`hiddenTrackIndices`, `zoomScale`, `autoHideOtherTracksOnFocus`, mix, loop, transpo) | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/model/ScoreLibraryModels.kt` | Modèles `LibraryScore`, `Setlist`, `SetlistItem` & `ScoreSummaryCalculator` | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/storage/OstinatiPackageManifest.kt` | Manifeste & archive ZIP `.ostinati` avec protection stricte Zip Slip & Zip Bomb | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/data/local/AppDatabase.kt` | Base Room v2 (`ostinati.db`, `MIGRATION_1_2`, schémas JSON `1.json`/`2.json` dans `app/schemas/`) | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/local/entity/*` & `dao/*` | `ScoreEntity`/`ScoreDao` (`content_hash` SHA-256, `cached_xml_path`), `PlaylistEntity`/`PlaylistItemEntity`/`PlaylistDao`, `TrustedPeerEntity`/`TrustedPeerDao` | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/storage/ContentHasher.kt` | Hachage SHA-256 hex pur JVM pour déduplication fiable | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/storage/BatchImportModels.kt` | Modèles `BatchImportEntry`, `BatchImportOptions`, `BatchImportProgress` & `BatchImportReport` | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/storage/ScoreFileStorage.kt` | Stockage privé hybride `filesDir/scores/` (source intacte + `cache_*.musicxml`) et exports `.ostinati` | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/repository/LibraryRepository.kt` | SSOT Bibliothèque, Setlists, Presets, importeur en lot (99+, `.zip`, `.ostinati`), dédup SHA-256 & cache XML | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/navigation/OstinatiDestination.kt` | Enum navigation basse 3 onglets (`LIBRARY`, `PLAYLISTS`, `NEARBY`) | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/library/LibraryViewModel.kt` & `LibraryScreen.kt` | Accueil Bibliothèque (recherche, tags, Hero, pastilles presets, menu `.ostinati`, import en lot) | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/library/BatchImportDialogs.kt` | Dialogues choix fichiers/dossier SAF, options lot, progression `X/N` & rapport récapitulatif | Actif (Pré-Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/playlists/PlaylistsScreen.kt` | Écran Setlists (création, réordonnancement ↑/↓, duplication, export `.ostinati`, lancement pupitre) | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/data/preferences/OstinatiPreferences.kt` | Socle DataStore Preferences (`1.3.0`) persistant profil musicien, salon Nearby, mode & rôle (prêt Lot 6) | Actif (Aff. Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/nearby/NearbyPermissions.kt` | Permissions Android 10–16 Nearby (`neverForLocation` API 31+, zéro GPS Android 12+) | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/nearby/NearbyProtocol.kt` | Codec JSON pur Kotlin (`MiniJson`, zéro réflexion R8) du protocole Ostinati Nearby v1 | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/nearby/NearbyTransport.kt` | Interface `NearbyTransport`, `GoogleNearbyTransport` (`P2P_STAR`) & `InMemoryNearbyTransport` (loopback JVM) | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/data/nearby/NearbySessionController.kt` | Contrôleur autoritaire (PIN, Chef/Collab, Delta Sync SHA-256, Synchro Pupitre, reconnexion douce) | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/nearby/NearbyLobbyViewModel.kt` | ViewModel Nearby branché sur `GoogleNearbyTransport` et `LibraryRepository` | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/nearby/NearbyLobbyScreen.kt` | Écran Pupitre Local (PIN Limetine, Privé/Ouvert, Chef/Collab, profil, amis de confiance, CTA Partager…) | Actif (Lot 5) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/reader/PedalKeyHandler.kt` | Pédales tourne-page Bluetooth HID avec cooldown anti-rebond `300 ms` | Actif (Lot 4) |
| `app/src/main/java/fr/antoinehory/ostinati/data/update/InAppUpdateController.kt` | Mises à jour intégrées Google Play (mode Flexible via IPC local, zéro permission `INTERNET`) | Actif (Post-Lot 9) |
| `app/src/main/java/fr/antoinehory/ostinati/domain/playback/MidiExpressionProcessor.kt` | Post-processeur MIDI d'expression pur Kotlin (`staccato`, `accent`, `marcato`, `grace32` cornemuse) sans déplacer les `NOTE_ON` principaux | Actif (Lot 10) |
| `app/src/main/java/fr/antoinehory/ostinati/ui/components/GroupTagAutocompleteField.kt` | Champ unifié de saisie prédictive des groupes (insensible casse/accents, création explicite) + `GroupTagFilter` | Actif (Lot 10) |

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
- **V2 — Annotations Pupitre & Édition légère** : couche d'annotations vectorielles (doigtés, nuances, respirations, coups d'archet/langue) sauvegardée dans le paquet `.ostinati`, puis édition simple de notes/mesures directement sur `ScoreDocument`.
- **V3 — Générateur de Partition à l'Écoute (100 % Offline)** :
  - Phase 1 : capture micro / fichier audio monophonique via algorithme DSP pur Kotlin (autocorrélation YIN / pYIN + détection d'onsets + quantification rythmique → `ScoreDocument`).
  - Phase 2 : transcription polyphonique embarquée via modèle open source léger TFLite / ONNX Runtime (ex. *Basic Pitch*) exécuté localement sur l'appareil.
