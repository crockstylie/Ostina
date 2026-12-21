# ROADMAP.md — Suivi d'Avancement du Projet (6 Lots V1 + Annexes V2/V3) — Ostina

> L'agent IA doit consulter ce fichier avant chaque session, proposer **3 à 5 suggestions** avant d'entamer un nouveau Lot, et ne jamais démarrer le Lot `N+1` avant validation complète des tests unitaires et de la checklist du Lot `N`.

Légende : `[x]` Terminé | `[/]` En cours | `[ ]` À faire

---

## Lot 1 : Socle, Domaine Pur (`ScoreDocument`), Import MusicXML / `.mscz` & Prototype AlphaTab
- [ ] Initialisation du projet Android `fr.antoinehory.ostina` (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `OstinaApplication`, SDK 37, AGP 9.5.3, Kotlin 2.2.10, KSP 2.3.13, R8 global `ADR-010`, `app/src/main/keepRules/rules.keep`)
- [ ] Direction Artistique & Assets de démarrage :
  - `OstinaTheme` (**Obsidienne `#0B0D10` + Limetine `#B4E619`** en mode Sombre, **Papier `#F6F7F4` + Encre `#111317`** en mode Clair)
  - Polices OFL embarquées **Plus Jakarta Sans** (`res/font/*.ttf`, support `tnum`)
  - Icône adaptative XML (« O » boucle de reprise + points `:` en Limetine sur Obsidienne) & Splash Screen Android 12+ (`core-splashscreen`)
- [ ] Implémentation du cœur domaine pur Kotlin (`domain/`, zéro `android.*`) :
  - `ScoreDocument`, `ScoreTrackInfo`, `RehearsalSection`, `ImportWarning`
  - `MusicXmlParser` (`.xml` / `.musicxml` partwise & timewise) + décompression `.mxl` (`ScoreArchiveExtractor`)
  - `MuseScoreParser` (`.mscz` / `.mscx` MuseScore 3 & 4, table TPC complète, tempo noires/sec, silences de mesure, reprises, repères `RehearsalMark`, warnings non-bloquants)
  - `MusicXmlSerializer` (génération déterministe de MusicXML canonique depuis `ScoreDocument`)
- [ ] Définition des interfaces découplées **`ScoreViewportEngine`** & **`ScoreAudioEngine`** (`domain/playback/`)
- [ ] Implémentation V1 **`AlphaTabViewportEngine`** & **`AlphaSynthAudioEngine`** (`data/engine/alphatab/`) :
  - Wrapping `AlphaTabView` dans un composable isolé `AlphaTabHostView` (zéro rechargement inutile à la recomposition)
  - Horloge `sample-accurate` exposée via `AtomicLong` (curseur Compose `60 fps` uniquement pendant la lecture, `0 FPS` au repos)
  - Embarquement d'une SoundFont GM libre légère (~3–6 Mo) dans `assets/soundfonts/default_gm.sf2`
  - Support bonus direct des fichiers Guitar Pro (`.gp3/.gp4/.gp5/.gpx/.gp`)
- [ ] `ScoreReaderScreen` V1 (import SAF, affichage partition, Play/Pause/Stop, curseur synchronisé, bascule Papier/Nuit)
- [ ] Tests unitaires JVM exhaustifs (`MusicXmlParserTest`, `MuseScoreParserTest` MS3 & MS4, `PitchMathTpcTest`, `MusicXmlSerializerTest`)
- [ ] **Jalon critique de validation** : test terrain sur 3 à 4 partitions réelles variées (multi-voix fanfare, polyphonie médiévale/classique, `.mscz` MuseScore 4) + vérification build Release R8 (`:app:assembleRelease`)

---

## Lot 2 : Mixer Acoustique « Focus 1 Clic », Tempo temps réel, Métronome, Boucles A/B & `.sf2` perso
- [ ] Implémentation du moteur de mixage pur Kotlin (`domain/mixer/`) :
  - `MixerGainCalculator` : courbe logarithmique dB (`-48 dB .. 0 dB`) + **Focus 1 clic** avec compensation énergétique $g_{\text{lin}} = 10^{\text{focusDuckDb}/20} / \sqrt{N}$ (cible `-14 dB` par défaut, réglable) + cycle `Focus → Solo → Normal`
  - Support Mute, Solo, Panoramique et réassignation de programme MIDI par piste
- [ ] Implémentation du contrôleur de boucles pur Kotlin (`domain/playback/LoopController.kt`) :
  - Sélection de boucle **Mesure A → Mesure B**, sélection en 1 tap d'une **section / repère de répétition** (`A`, `B`, `Refrain`), ou morceau entier
  - **Boucle progressive (Speed Trainer)** : tempo de départ (ex. `70 %`), incrément (`+5 %`), nombre de passages par palier jusqu'à `100 %`
  - Boucles nommées multiples par partition
- [ ] Contrôles de répétition temps réel dans `ScoreAudioEngine` & `ScoreReaderScreen` :
  - **Tempo à la volée** (`25 %..200 %` ou BPM cible) sans altération de hauteur
  - **Métronome** intégré (accent temps 1, volume indépendant) et **Décompte (Count-in)** 0, 1 ou 2 mesures avant démarrage
  - Surlignage **Limetine** de la boucle sur la partition + sélection tactile intuitive (tap début / tap fin ou glisser)
  - `MixerSheet` (BottomSheet ergonomique avec gros bouton Focus Limetine en 1 clic par piste) et `LoopBarOverlay`
- [ ] Gestion des **SoundFonts personnalisées (`.sf2`)** (`SoundFontStorage.kt`) :
  - Import via SAF + validation binaire RIFF `sfbk` sur `Dispatchers.IO` + stockage privé + sélection / retour défaut
- [ ] Gestion `AudioFocus` (pause sur appel) & tests unitaires JVM (`MixerGainCalculatorTest` vérifiant la constance énergétique de 1 à 16 pistes, `LoopControllerTest`)

---

## Lot 3 : Transposition Helper Organologique & Contrôle de Tessiture
- [ ] Implémentation du catalogue organologique pur Kotlin (`domain/music/InstrumentCatalog.kt`) :
  - Cuivres (Tuba Ut, Tuba Sib, Euphonium Sib clé de Sol & clé de Fa Ut, Trompette Sib/Ut, Cor Fa, Saxhorn Mib, Trombone), Bois (Clarinette Sib, Saxophones Soprano/Alto/Ténor/Baryton, Flûte traversière, Flûtes à bec Soprano/Sopranino/Alto, Hautbois, Basson), Cordes, Accordéon diatonique, Guitare, Voix SATB
  - Définition exacte pour chaque instrument : `writtenOffsetSemitones`, `writtenOffsetDiatonic`, `defaultClef`, `comfortRangeMidi`, `extremeRangeMidi`
- [ ] Implémentation de `MusicXmlTransposer.kt` & `PitchMath.kt` :
  - Mode libre (`-12..+12` demi-tons) et mode **Instrument Helper** (« Partition écrite pour X → Je joue sur Y »)
  - Recalcul des hauteurs, altérations accidentelles, armure (`<key><fifths>`) normalisée enharmoniquement sur le cercle des quintes (`[-6, +6]`) et changement de clé (`<clef>`)
  - `TessituraReport` : pourcentage et repérage des notes hors zone confortable/extrême + calcul automatique de la recommandation `±8va`
- [ ] `TransposeSheet` (BottomSheet clair et rapide) :
  - Recherche rapide d'instrument, favoris « Mes instruments », aperçu armure/clé avant-après, jauge de tessiture visuelle et bouton **`±8va` en 1 tap**
  - Mise à jour instantanée du MusicXML dans `ScoreViewportEngine` et `ScoreAudioEngine` (avec mémorisation dans le `PracticePreset` de la partition)
- [ ] Tests unitaires JVM exhaustifs (`InstrumentCatalogTest`, `MusicXmlTransposerTest` incluant *Tuba Ut → Euphonium Sib Clé de Sol*, normalisation enharmonique `Si maj +2 → Réb maj`, altérations accidentelles et `TessituraReportTest`)

---

## Lot 4 : Bibliothèque Room, Groupes, Playlists (Setlists), Paquets `.ostina` & Confort Pupitre
- [ ] Création de la base Room (`data/local/AppDatabase.kt` v1 + KSP + export schémas JSON) :
  - `ScoreEntity` & `ScoreDao` (métadonnées, chemins fichiers privés, Groupes/Tags, `PracticePreset` JSON sauvegardé automatiquement : mix, focus, tempo, boucles nommées, transposition)
  - `PlaylistEntity`, `PlaylistItemEntity` & `PlaylistDao` (Setlists ordonnées, réorganisation drag & drop / boutons, duplication)
  - `TrustedPeerEntity` & `TrustedPeerDao` (préparé pour Lot 5)
- [ ] `LibraryScreen` (Accueil) & `PlaylistsScreen` :
  - Recherche instantanée (titre, compositeur, instruments), filtres par **Groupes/Tags** (*Fanfare*, *Médiéval*, *Perso*…), carte de reprise rapide, import multi-fichiers SAF & gestion des intentions « Ouvrir avec Ostina »
  - Enchaînement pupitre sur une Setlist (navigation morceau précédent/suivant fluide depuis `ScoreReaderScreen`)
- [ ] Export / Import de **paquets portables `.ostina`** (`ScoreFileStorage.kt`, `OstinaPackageManifest.kt`) :
  - Export ZIP d'une partition (+ presets) ou d'une Setlist complète via la feuille de partage système, import sécurisé avec protection Zip Slip
- [ ] Confort Pupitre & Scène :
  - `keepScreenOn` intelligent + **Mode Éco Pupitre** (dimming `120 s` en pause + premier tap non destructif)
  - **Verrou anti-touche** pendant le jeu
  - Support natif **Pédales tourne-page Bluetooth HID** (`PedalKeyHandler.kt` : Flèches, PageUp/Down, Espace, mappable dans les réglages)
  - Adaptation Paysage / Tablette (`adaptive` skill : panneau latéral rétractable Mixer / Setlist)
- [ ] Tests unitaires JVM (`OstinaPackageTest`, `ZipSlipProtectionTest`) + tests instrumentés Room (`AppDatabaseTest`)

---

## Lot 5 : Social Maîtrisé 100 % Hors-Ligne (Google Nearby Connections `P2P_STAR`)
- [ ] Intégration `com.google.android.gms:play-services-nearby:19.3.0` + `kotlinx-coroutines-play-services:1.11.0`
- [ ] Couche `data/nearby/` :
  - `NearbyPermissions` : permissions Android 10–16 pédagogiques (`neverForLocation` API 31+, zéro GPS requis sur Android 12+)
  - `NearbyProtocol` (`@Serializable`), `NearbyTransport` (`Strategy.P2P_STAR`, `fr.antoinehory.ostina.nearby.v1`), `InMemoryNearbyTransport` (loopback JVM)
  - `NearbySessionController` autoritaire : salons **Ouvert** ou **Privé (PIN Limetine 4 chiffres)**, droits **Lecture seule (Chef)** ou **Collaboratif (Écriture)**, transfert de partitions/setlists `.ostina` avec barre de progression (`Payload.fromFile`), **Synchro Pupitre** (morceau actif, mesure, boucle A/B, tempo) et résilience aux micro-déconnexions
  - Carnet local d'**Amis de confiance** (`TrustedPeerEntity`) pour approuver en 1 tap les musiciens habituels
- [ ] `NearbyLobbyScreen` & intégration `ScoreReaderScreen` / `PlaylistsScreen` :
  - Onglets *Créer un pupitre* / *Rejoindre*, affichage PIN géant Limetine, bascule Lecture seule ↔ Collaboratif, envoi rapide d'une partition ou Setlist, bandeau discret « Synchronisé avec [Chef] »
- [ ] Tests unitaires JVM de protocole (`NearbyProtocolTest`) et loopback bout en bout hôte ↔ 2 clients (`NearbyLoopbackTest`) + vérification `:app:assembleRelease`

---

## Lot 6 : Finition, i18n (5 Langues), `SettingsScreen`, `InfoScreen` & Générateur Play Store
- [ ] `SettingsScreen` complet :
  - Thème UI (`Sombre Obsidienne` / `Clair` / `Système`), thème partition par défaut (`Papier` / `Nuit`), gestion `.sf2` (import, sélection, suppression), niveau de ducking Focus par défaut (`-6..-24 dB`), décompte/métronome, `keepScreenOn` & dimming pupitre, mapping pédale Bluetooth, sélecteur de langue (`SYS | FR | EN | DE | ES | PT`)
- [ ] `InfoScreen` (aligné standard développeur Antoine « Crock » Hory) :
  - Liens `antoinehory.fr`, `contact@antoinehory.fr`, soutien PayPal (`paypal.me/kuroku`), notation 5 ⭐ Play Store (`fr.antoinehory.ostina`), catalogue `pub:Crock`, 6 icônes vectorielles XML réseaux sociaux, version dynamique, résumé confidentialité **100 % offline**, mention licence **GNU GPLv3** & crédits open source (AlphaTab, SoundFont GM, Plus Jakarta Sans)
- [ ] Traduction intégrale en **5 langues** : `values/` (EN défaut), `values-fr/`, `values-de/`, `values-es/`, `values-pt/` + `res/xml/locales_config.xml` + `LocaleHelper`
- [ ] Suite JVM générateur Play Store `app/src/test/.../tools/` + tâche Gradle `./gradlew :app:generatePlayStoreAssets` :
  - `PlayStoreGraphicsRenderer` : mode préservation des artworks HD + génération de l'icône `512×512`, bannière `1024×500`, **5 screenshots marketing `1080×1920` × 5 langues** (`en-US`, `fr-FR`, `de-DE`, `es-ES`, `pt-PT`) et 5 planches de revue
  - `PlayStoreCopyCatalog` : régénération `PLAY_STORE.md` + `metadata/<locale>/{title,short_description,full_description}.txt` avec assertions strictes (`≤ 30 / ≤ 80 / ≤ 4000`)
  - `ReleaseNotesCatalog` : `RELEASE_NOTES_PLAY_CONSOLE.txt` sur **15 balises locales XML** (`≤ 500` car. / balise)
  - `PlayStoreAssetGeneratorTest` : audit complet des quotas, ressources et dimensions
- [ ] Montée en version **`1.0.0`**, audit accessibilité TalkBack, **100 % tests unitaires JVM verts**, build AAB Release R8 (`:app:bundleRelease`) vert et recettage terrain (partitions réelles, `.sf2` perso, pédale Bluetooth, Nearby sur 2 téléphones)

---

## Annexes — Évolutions Post-V1 (Ne pas implémenter en V1)

### V2 — Moteur Alternatif Verovio + `tsf.h` & Édition / Annotations Légères
- [ ] Backend alternatif `VerovioViewportEngine` (C++/JNI + SVG SMuFL) & `TinySoundFontAudioEngine` (`tsf.h` + `AudioTrack` `512` échantillons @ `48 kHz` + métronome PCM Kotlin + limiteur `tanh`)
- [ ] Couche d'annotations pupitre (doigtés, respirations, coups d'archet, surlignages) sauvegardée dans `.ostina`
- [ ] Éditeur léger de partitions directement sur `ScoreDocument` (correction de notes, ajout de mesures, export `.musicxml`)

### V3 — Générateur de Partition à l'Écoute (100 % Offline)
- [ ] Transcription monophonique offline via DSP Kotlin pur (détection pitch YIN/pYIN + onsets + quantification rythmique → `ScoreDocument`)
- [ ] Transcription polyphonique offline via modèle open source embarqué TFLite / ONNX Runtime (ex. *Basic Pitch*)
