# ROADMAP.md — Suivi d'Avancement du Projet (6 Lots V1 + Annexes V2/V3) — Ostina

> L'agent IA doit consulter ce fichier avant chaque session, proposer **3 à 5 suggestions** avant d'entamer un nouveau Lot, et ne jamais démarrer le Lot `N+1` avant validation complète des tests unitaires et de la checklist du Lot `N`.
>
> **Référentiel UX/UI pour les Lots 3 à 6 :** [`docs/UI_UX_SPEC.md`](./UI_UX_SPEC.md) et prototype interactif [`docs/UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html).

Légende : `[x]` Terminé | `[/]` En cours | `[ ]` À faire

---

## Lot 1 : Socle, Domaine Pur (`ScoreDocument`), Import MusicXML / `.mscz` & Moteurs Natifs Verovio + `tsf.h` (16 Ko)
- [x] Initialisation du projet Android `fr.antoinehory.ostina` (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `OstinaApplication`, SDK 37, AGP 9.5.3, Kotlin 2.2.10, R8 global `ADR-010`, `app/src/main/keepRules/rules.keep`)
- [x] Direction Artistique & Assets de démarrage :
  - [x] `OstinaTheme` (**Obsidienne `#0B0D10` + Limetine `#B4E619`** en mode Sombre, **Papier `#F6F7F4` + Encre `#111317`** en mode Clair)
  - [x] Polices OFL embarquées **Plus Jakarta Sans** (`res/font/*.ttf`, 4 graisses + support `tnum`)
  - [x] Icône adaptative XML (« O » boucle de reprise + points `:` en Limetine sur Obsidienne) & Splash Screen Android 12+ (`core-splashscreen`)
  - [x] SoundFont General MIDI libre embarquée **`TimGM6mb.sf2`** (`app/src/main/assets/soundfonts/TimGM6mb.sf2`, 5,9 Mo, GPLv2)
- [x] Implémentation du cœur domaine pur Kotlin (`domain/`, zéro `android.*`) :
  - `ScoreDocument`, `ScoreFormat`, `ScoreTrackInfo`, `RehearsalSection`, `ImportWarning`, `LoopRange`, `SheetThemeMode`, `ScoreDisplayOptions`
  - `MusicXmlParser` (`.xml` / `.musicxml` partwise & timewise) + décompression `.mxl` sécurisée anti Zip Slip (`ScoreArchiveExtractor`)
  - `MuseScoreParser` (`.mscz` / `.mscx` MuseScore 3 & 4, table TPC complète, tempo noires/sec, silences de mesure, reprises, repères `RehearsalMark`, warnings non-bloquants)
  - `MusicXmlSerializer` (génération déterministe de MusicXML canonique depuis `ScoreDocument`)
- [x] Définition des interfaces découplées **`ScoreViewportEngine`** & **`ScoreAudioEngine`** (`domain/playback/ScoreEngines.kt`, incluant `ScoreRenderRequest`, `ScoreTimemapEntry`, `currentTimeMsAtomic` & `currentTickAtomic`)
- [x] Implémentation V1 des moteurs de référence **`VerovioViewportEngine`** & **`TsfNativeAudioEngine`** (`ADR-015` — suite au rejet terrain du PoC AlphaTab) :
  - [x] Purge complète d'AlphaTab/AlphaSynth et mise en place des squelettes découplés `VerovioViewportEngine`, `VerovioScoreHostView` et `TsfNativeAudioEngine`
  - [x] Intégration **Verovio 100 % offline** (`assets/verovio/` + `WebViewAssetLoader` sans réseau) : gravure vectorielle SVG SMuFL (Papier / Nuit, zoom fluide), génération MIDI (`renderToMIDI`) + `timemap` exacte (`renderToTimemap`), curseur Limetine 60 fps, auto-scroll pupitre anticipé et Tap-to-Seek sur toute mesure
  - [x] Intégration C/C++ NDK / CMake **`libostina_audio.so` alignée 16 Ko** (`-Wl,-z,max-page-size=16384`) : **TinySoundFont (`tsf.h`)** + **TinyMidiLoader (`tml.h`)** + **AAudio** basse latence + limiteur doux `tanhf` + horloge atomique sans verrou (`ADR-003`)
- [x] `ScoreReaderScreen` V1 (import SAF, Play/Pause/Stop, `CursorTickBadge` isolé 0 recomposition, bascule Papier/Nuit, dialogue `ImportWarning`)
- [x] Fiabilisation `domain/` & tests unitaires JVM (**16/16 verts**) : `<backup>` multi-voix dans `MusicXmlSerializer`, `MuseScoreParser` (`DIVISIONS = 480`, multi-portées `<Part>`, `<VBox>`, `<Tuplet>`, `<Spanner type="Tie">`, saut canal 10), `MusicXmlParser` (`divisions` propagées, clé stable, `timewise`, `<sound tempo>` direct, `<unpitched>`), `ScoreArchiveExtractorTest` (Zip Slip, `.mxl`, `.mscz` MS4), non-régression sur les 4 `sample_scores/*.xml` + `05_musescore4_piano_polyphony.mscz`
- [x] Audio C++17 prêt Lot 2 & cycle de vie : `-O3` sans `-ffast-math`, 1 `MTrk` → 1 canal virtuel `tsf.h` (0-based, `MTrk 0` méta ignoré), headroom `-15 dB` / 64 voix, soft-clipper transparent (`0.75..0.98`), `AAUDIO_PERFORMANCE_MODE_NONE` (`burst × 4`), flux paresseux, `AudioFocus`, `ACTION_AUDIO_BECOMING_NOISY`, pause `ON_STOP`, télémétrie `OstinaAudioDiag` (`xRunCount = 0`)
- [x] Pagination progressive Verovio (`IntersectionObserver` / `getPageWithElement`, éviction ±8 pages au-delà de 12 pages, normalisation IDs de reprises `-rend\d+`)
- [x] Build Release R8 global (`:app:assembleRelease` `11,33 Mo` + `:app:bundleRelease` `11,65 Mo`) & vérification ELF 16 Ko (`0x4000`) sur tous les `.so` Release
- [x] **Jalon critique de fin de Lot 1** : validation terrain `emulator-5554` (Clementi, Joplin `OstinaAudioDiag` `xRunCount = 0` & `maxPeakBeforeLimiter ≤ 0.221`, `.mscz` MuseScore 4)

---

## Lot 2 : Mixer Acoustique « Focus 1 Clic », Tempo temps réel, Métronome, Boucles A/B & `.sf2` perso
- [x] Implémentation du moteur de mixage pur Kotlin (`domain/mixer/`) :
  - `MixerGainCalculator` : courbe logarithmique dB (`-48 dB .. 0 dB`) + **Focus 1 clic** avec compensation énergétique $g_{\text{lin}} = 10^{\text{focusDuckDb}/20} / \sqrt{N}$ (cible `-14 dB` par défaut, réglable) + cycle `Focus → Solo → Normal`
  - Support Mute, Solo, Panoramique et réassignation de programme MIDI par piste
- [x] Implémentation du contrôleur de boucles pur Kotlin (`domain/playback/LoopController.kt`) :
  - Sélection de boucle **Mesure A → Mesure B**, sélection en 1 tap d'une **section / repère de répétition** (`A`, `B`, `Refrain`), ou morceau entier
  - **Boucle progressive (Speed Trainer)** : tempo de départ (ex. `70 %`), incrément (`+5 %`), nombre de passages par palier jusqu'à `100 %`
  - Boucles nommées multiples par partition
- [x] Contrôles de répétition temps réel dans `ScoreAudioEngine` & `ScoreReaderScreen` :
  - **Tempo à la volée** (`25 %..200 %` ou BPM cible) sans altération de hauteur
  - **Métronome** intégré (accent temps 1, volume indépendant) et **Décompte (Count-in)** 0, 1 ou 2 mesures avant démarrage
  - Surlignage **Limetine** de la boucle sur la partition + sélection tactile intuitive (tap début / tap fin)
  - `MixerSheet` (BottomSheet ergonomique avec gros bouton Focus Limetine en 1 clic par piste) et `LoopBarOverlay` / `LoopSheet`
- [x] Gestion des **SoundFonts personnalisées (`.sf2`)** (`SoundFontStorage.kt`) :
  - Import via SAF + validation binaire RIFF `sfbk` sur `Dispatchers.IO` + stockage privé + sélection / retour défaut
- [x] Gestion `AudioFocus` (pause sur appel), garde-fous C++17 clôturés (`midiProgramOverride` préservé sur seek/boucle, `Count-in` & métronome calés sur la signature rythmique SMF `0x58`, noms `MTrk` + `staffCount` piano 2 portées alignés 0-based dans `MixerSheet`), build `:app:assembleRelease` R8 vert & tests unitaires JVM (**36/36 verts**)

---

## Lot 3 : Correctif Reprises/Voltas (1./2.), Transposition Helper Organologique & Contrôle de Tessiture
- [x] **Correctif prioritaire — Reprises & Crochets de reprise (Voltas `1.` / `2.`)** (`ADR-017`) :
  - Support complet des crochets de reprise dans `ScoreMeasure` (`endingStartNumber`, `endingStopType`, `endingText`), `MuseScoreParser` (`<Spanner type="Volta">` MS3/MS4 au lieu du warning `VOLTA_APPROX`), `MusicXmlParser` (`<barline><ending>`) et `MusicXmlSerializer` (`<barline><ending type="start|stop|discontinue" number="..."/>`)
  - Séparation propre dans Verovio (`index.html` & `VerovioViewportEngine`) entre la **gravure SVG compacte** (non dépliée, barres `|: :|` et crochets `1.`/`2.` visibles) et la **timeline audio MIDI + `timemap` déroulée** (reprises exécutées + saut automatique des mesures de la boîte `1.` au 2e passage vers la boîte `2.`, y compris voltas multi-mesures)
  - Dédoublonnage des index de mesures gravées (`measureIndexToId` / `measureStartTimesMs`) afin que le Tap-to-Seek et les boucles A/B restent alignés sur les numéros de mesures imprimés tandis que le curseur Limetine suit fidèlement chaque passage (y compris le retour en arrière et le saut de la boîte `1.`)
  - Tests unitaires JVM dédiés (`RepeatVoltaPlaybackTest` / non-régression `.musicxml` & `.mscx`/`.mscz` avec boîte `1.` de 2 mesures + boîte `2.`)
- [x] Implémentation du catalogue organologique pur Kotlin (`domain/music/InstrumentCatalog.kt`) :
  - Cuivres (Tuba Ut, Tuba Sib, Euphonium Sib clé de Sol & clé de Fa Ut, Trompette Sib/Ut, Cor Fa, Saxhorn Mib, Trombone), Bois (Clarinette Sib, Saxophones Soprano/Alto/Ténor/Baryton, Flûte traversière, Flûtes à bec Soprano/Sopranino/Alto, Hautbois, Basson), Cordes, Accordéon diatonique, Guitare, Voix SATB
  - Définition exacte pour chaque instrument : `writtenOffsetSemitones`, `writtenOffsetDiatonic`, `defaultClef`, `comfortRangeMidi`, `extremeRangeMidi`
  - Auto-détection de l'instrument source probable à partir des métadonnées de la piste (`<part-name>`, `<transpose>`, `<clef>`, programme MIDI)
- [x] Implémentation de `MusicXmlTransposer.kt` & `PitchMath.kt` (`ADR-016`) :
  - **Double mode** :
    - **Mode Instrument (par piste, pré-ciblée sur la piste en Focus)** : adapte l'écriture de la piste (`<pitch>`, `<key>`, `<clef>`, `<transpose>`) tout en maintenant les **sons réels (concert)** dans le MIDI généré pour rester juste avec le reste de l'ensemble
    - **Mode Global (tonalité du morceau, `-12..+12` demi-tons)** : transpose toutes les pistes mélodiques (gravure + audio), avec exclusion automatique des pistes de percussion (`<unpitched>`)
  - Transformation **MusicXML *in-place* (DOM sans perte)** préservant 100 % de la richesse graphique Verovio (nuances, liaisons, doigtés, paroles, mise en page) et transposant également les grilles d'accords chiffrés (`<harmony><root>` / `<bass>`)
  - Normalisation enharmonique sur le cercle des quintes (`[-6, +6]`) avec préférence optionnelle **`Auto | ♯ | ♭`** (arbitrage `Fa#`/`Solb` et ensembles fanfare/harmonie) + recalcul rigoureux des altérations accidentelles par mesure et par octave
  - `TessituraReport` enrichi : plage réelle en sons réels (ex. `Fa1–Sib3`), pourcentages Confort / Tendu / Hors tessiture, liste des premières mesures problématiques (ex. `M.12, M.28`) et calcul automatique de la recommandation `±8va`
- [x] `TransposeSheet` (BottomSheet **max ~65 % hauteur**, aligné [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) §2.6) :
  - Sélecteur d'onglets **`Assistant Instrument` | `Demi-tons (±12)`** (slider `-12..+12` + bouton *Remettre à 0*), recherche rapide d'instrument, favoris « Mes instruments », instrument source pré-détecté
  - **Carte résumé instantané** (`Clé Fa → Sol • +14 demi-tons • Armure Sib (-2) → Do (0)`), choix enharmonique `Auto | ♯ | ♭`
  - **Jauge visuelle de tessiture** (plage confortable vs plage réelle) : encart Ambre (`#F59E0B`) avec nombre de notes trop graves/aiguës + bouton Limetine pleine largeur **`+8va (Recommandé)`** (ou `-8va`), ou encart Limetine doux **`Tessiture idéale ✓`** avec réinitialisation d'octave discrète
  - Indicateur Limetine actif dans le dock du lecteur dès qu'une transposition est appliquée, mise à jour instantanée du MusicXML dans `ScoreViewportEngine` et `ScoreAudioEngine` (avec mémorisation dans le `PracticePreset` en Lot 4)
- [x] Tests unitaires JVM exhaustifs (`InstrumentCatalogTest`, `MusicXmlTransposerTest` incluant *Tuba Ut → Euphonium Sib Clé de Sol*, préservation des sons réels en mode piste, exclusion percussions, accords `<harmony>`, normalisation enharmonique `Si maj +2 → Réb maj` + `Auto/♯/♭`, altérations accidentelles par mesure et `TessituraReportTest` — **50/50 verts**, `:app:assembleRelease` R8 vert)
- [x] Surlignage boucle `#loop-overlay` (fond Limetine pâle + bordure gauche sur mesure A / droite sur mesure B), recalcul géométrie sur `resize` & continuité audio/WebView Portrait ↔ Landscape (`configChanges` + `!isChangingConfigurations`)

### Itération UX Lecteur (Pré-Lot 4 — Terminée)
- [x] **Affichage sélectif des voix / pistes** (ex. afficher 1 voix sur 4) :
  - Filtrage DOM MusicXML *in-place* par `<part>` (et `<staff>` pour les partitions piano 2 portées) dans `domain/music/MusicXmlPartFilter.kt` pour ne graver que les voix visibles dans Verovio (+ tests unitaires JVM `MusicXmlPartFilterTest`)
  - Audio et `timemap` conservés sur la partition complète afin de garder le mode *Focus 1 clic* opérationnel (`setDisplayMusicXml` / `setDisplayXml` SVG-only)
  - Icône visibilité (œil ON/OFF) par piste dans `MixerSheet` (avec garde empêchant de masquer la dernière voix visible)
- [x] **Adaptation Landscape sans coupure audio** :
  - Re-gravure **SVG uniquement** (sans `loadMidi` ni coupure `AAudio`) lorsque la largeur de la `WebView` varie de `> 10 %` lors d'une rotation Portrait ↔ Landscape
  - `scale` Verovio adapté au ratio paysage (`computeScale`) pour afficher davantage de mesures par système et éviter un défilement trop rapide, avec repositionnement auto du scroll/curseur sur la mesure en cours
  - Contrôle de zoom manuel compact dans le lecteur (`60 %..180 %`, `CompactZoomPill` SVG-only sans interruption audio)
- [x] **Sélection tactile de boucle — Feedback immédiat & annulation** :
  - Afficher le highlight `#loop-overlay` dès le **1er tap** sur la mesure A (en attente de B), avec bordure gauche 3px sur la 1re mesure sélectionnée et bordure droite 3px sur la dernière
  - Permettre de **retaper sur la mesure A** (pendant la sélection) pour annuler immédiatement la sélection de la boucle (`LoopControllerTest`)

---

## Lot 4 : Bibliothèque Room, Groupes, Playlists (Setlists), Paquets `.ostina` & Confort Pupitre
- [x] Création de la base Room (`data/local/AppDatabase.kt` v1 + KSP + export schémas JSON) :
  - `ScoreEntity` & `ScoreDao` (métadonnées, chemins fichiers privés, Groupes/Tags, `PracticePreset` JSON sauvegardé automatiquement : mix, focus, tempo, boucles nommées, transposition)
  - `PlaylistEntity`, `PlaylistItemEntity` & `PlaylistDao` (Setlists ordonnées, réorganisation drag & drop / boutons, duplication)
  - `TrustedPeerEntity` & `TrustedPeerDao` (préparé pour Lot 5)
- [x] Navigation basse épurée à **3 onglets max** (`LIBRARY` / `PLAYLISTS` / `NEARBY`) + `LibraryScreen` (Accueil) & `PlaylistsScreen` (alignés [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) §2.1–2.3) :
  - `LibraryScreen` : en-tête avec logo vectoriel Double Croissant + compteur tabulaire (accès `SettingsScreen` / `InfoScreen`), recherche instantanée (titre, compositeur, instruments), puces de filtres par **Groupes/Tags** (*Tous*, *Fanfare*, *Médiéval*, *Perso*…), carte Hero « Reprendre la répétition » (`Mes. X / Y` + barre de progression Limetine), liste avec pastilles de presets mémorisés, FAB étendu `＋ Importer` (SAF multi-formats & « Ouvrir avec Ostina »)
  - `PlaylistsScreen` : bouton pilule `＋ Nouvelle`, cartes Setlist avec badge de groupe, compteur tabulaire (`X morceaux • ~Y min`), aperçu des 3 premiers titres, réorganisation drag & drop / boutons, et CTA pleine largeur **« Lancer sur pupitre → »** (enchaînement fluide depuis `ScoreReaderScreen`)
- [x] Alignement visuel `ScoreReaderScreen` & `MixerSheet` sur le référentiel UX/UI (§2.4–2.5) : barre haute `48.dp` (Papier/Nuit + verrou anti-touche), ~80 % partition SVG, bandeau boucle active + mini tiroir Tempo (`25..200 %`, Métronome, Décompte `0|1|2`), dock inférieur 1 main (5 emplacements dont Play/Pause rond Limetine `48.dp`), `MixerSheet` plafonné à **~62 % hauteur** (cycle Focus 3 états `FOCUS` / `SOLO` / `Normal`)
- [x] Export / Import de **paquets portables `.ostina`** (`ScoreFileStorage.kt`, `OstinaPackageManifest.kt`) :
  - Export ZIP d'une partition (+ presets) ou d'une Setlist complète via la feuille de partage système, import sécurisé avec protection Zip Slip
- [x] Confort Pupitre & Scène :
  - `keepScreenOn` intelligent + **Mode Éco Pupitre** (dimming `120 s` en pause + premier tap non destructif)
  - **Verrou anti-touche** pendant le jeu
  - Support natif **Pédales tourne-page Bluetooth HID** (`PedalKeyHandler.kt` : Flèches, PageUp/Down, Espace, mappable dans les réglages, cooldown anti-rebond `300 ms`)
  - Adaptation Paysage / Tablette (`adaptive` skill : panneau latéral rétractable Mixer / Setlist)
- [x] **Affinements Pré-Lot 4 validés** :
  - Persistance de `hiddenTrackIndices` et `zoomScale` dans le `PracticePreset` JSON Room par partition
  - Option dans `MixerSheet` de synchronisation automatique **`FOCUS` → « Afficher ma voix seule »** (avec bascule 1 tap *Toutes / Voix en Focus*)
  - Pré-calcul à l'import (`ScoreEntity`) de `measureCount`, `estimatedDurationSec` et `instrumentsSummary` pour des cartes Bibliothèque et Setlists instantanées
  - Préchargement en arrière-plan du morceau `N+1` dans l'enchaînement Setlist « Prêt sur pupitre »
- [x] Tests unitaires JVM (`OstinaPackageTest`, `ZipSlipProtectionTest`, `PracticePresetCodecTest` — **68/68 verts**) + tests instrumentés Room (`AppDatabaseTest` écrit, build Release R8 vert)

### Pré-Lot 5 : Stockage Hybride sans Perte, Import en Lot (99+ morceaux) & Expressivité Audio
- [x] **Stockage hybride sans perte** : conserver le fichier source original intact (`.mscz`/`.mscx`/`.mxl`/`.musicxml`) + un cache MusicXML canonique généré à l'import pour une ouverture instantanée (évite toute perte sur `.mscz/.mscx` et tout re-parsing inutile)
- [x] **Importeur en lot (99+ partitions en 1 fois)** :
  - Sélection multiple SAF (`OpenMultipleDocuments`) **et** import d'un dossier complet SAF (`OpenDocumentTree`) ignorant les fichiers non musicaux
  - Support des archives `.zip`/`.ostina` multi-partitions
  - Barre de progression (`Import X / 99…`) et **rapport récapitulatif** (`importés • doublons ignorés • erreurs` avec détail consultable)
  - Options avant/pendant l'import : **tag de groupe commun** et **case « Regrouper dans une nouvelle Setlist »**
- [x] **Déduplication SHA-256 & Migration Room v1 → v2** :
  - Colonne `content_hash` dans `ScoreEntity` (indexée) + colonne optionnelle `cached_xml_path` (cache MusicXML canonique)
  - Migration explicite Room `MIGRATION_1_2` + schéma JSON `2.json` exporté + test `AppDatabaseTest` (jamais de `fallbackToDestructiveMigration`)
- [x] **Correctif nuances MIDI CC11 (`ostina_audio_engine.cpp`) & Expressivité** :
  - Découpler `midiTrackExpression_[vt]` (`TML_EXPRESSION_MSB`, CC 11) de `smoothedGain_[vt]` afin d'appliquer `midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]` sans écraser ni les nuances/crescendos ni le Mixer/Focus
  - Vérification des options MIDI Verovio (`index.html`) et test de non-régression sur les nuances/vélocités (`04_test_notation_osmd_all.xml` et une partition avec `<dynamics>`/`<wedge>`)

---

## Lot 5 : Social Maîtrisé 100 % Hors-Ligne (Google Nearby Connections `P2P_STAR`) & Sauvegarde Complète
- [x] Intégration `com.google.android.gms:play-services-nearby:19.3.0` + `kotlinx-coroutines-play-services:1.11.0`
- [x] Couche `data/nearby/` :
  - `NearbyPermissions` : permissions Android 10–16 pédagogiques (`neverForLocation` API 31+, zéro GPS requis sur Android 12+)
  - `NearbyProtocol` (codec pur Kotlin `MiniJson`, zéro réflexion R8), `NearbyTransport` (`Strategy.P2P_STAR`, `fr.antoinehory.ostina.nearby.v1`), `InMemoryNearbyTransport` (loopback JVM)
  - `NearbySessionController` autoritaire : salons **Ouvert** ou **Privé (PIN Limetine 4 chiffres)**, droits **Lecture seule (Chef)** ou **Collaboratif (Écriture)**, transfert de partitions/setlists/groupes/bibliothèque `.ostina` avec barre de progression (`Payload.fromFile`), **Synchro Pupitre** (morceau actif, mesure, boucle A/B, tempo) et **reconnexion douce aux micro-coupures**
  - **Transfert différentiel (Delta Sync via SHA-256)** : échange des `content_hash` à la connexion pour ne transférer que les partitions manquantes chez chaque musicien
  - **Profil musicien local** (« Nom • Instrument ») exploité dans le salon et dans le carnet local d'**Amis de confiance** (`TrustedPeerEntity`)
- [x] **Sauvegarde complète, Export granulaire & Restauration 1 clic (`.ostina` / `.zip` — Local, Google Drive & Nearby)** :
  - Export granulaire vers fichier (feuille de partage SAF → téléphone ou Google Drive) **ou** transfert Nearby : **Partition seule**, **Setlist**, **Groupe complet** (partitions + setlists du groupe), ou **Bibliothèque complète** (toutes les partitions originales intactes, groupes, setlists & ordre, **favoris `is_favorite`**, presets `PracticePreset`, et carnet `TrustedPeerEntity`)
  - Restauration complète sans perte en 1 import (détection automatique du type d'archive, déduplication SHA-256, recréation des groupes/setlists/favoris/presets/amis et régénération du cache MusicXML canonique)
  - **Affectation au groupe parent à la réception** : conserver automatiquement le groupe de l'expéditeur dans les onglets Bibliothèque et Setlists
- [x] `NearbyLobbyScreen` & intégration `ScoreReaderScreen` / `PlaylistsScreen` (aligné [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) §2.7) :
  - En-tête *Pupitre Local* + badge Limetine `100 % Hors-ligne • Nearby P2P`, switch segmenté **`Créer un pupitre` | `Rejoindre`**
  - Carte Code PIN géant Limetine tabulaire (`4 8 2 1`) + bascule rapide `🔒 Privé (PIN)` / `🔓 Ouvert`
  - Sélecteur **`Chef (Lecture seule)`** vs **`Collaboratif (Écriture)`**, switch **Synchro Pupitre** (pilule discrète **`Synchronisé avec [Chef]`** dans le lecteur avec **pause synchro locale en 1 tap** et bouton **`↻ Rejoindre`**), liste des musiciens connectés avec profil *Nom • Instrument* + badge `Ami de confiance ✓` (Room) et CTA bas **`Partager…`** (*Partition / Setlist / Groupe / Bibliothèque*)
- [x] Tests unitaires JVM de protocole (`NearbyProtocolTest`), sauvegarde/restauration complète (`OstinaBackupRestoreTest`) et loopback bout en bout hôte ↔ 2 clients (`NearbyLoopbackTest`) — **80/80 verts**, `:app:assembleRelease` R8 & `:app:assembleDebug` verts

### Affinements Lot 5 / Pré-Lot 6 (Retours terrain & Finition Nearby)
- [x] **Découpler Sauvegardes/Exports des permissions Nearby** : ne jamais exiger les permissions Bluetooth/Wi-Fi pour exporter ou sauvegarder une partition/setlist/groupe/bibliothèque en fichier `.ostina` (les permissions Nearby ne bloquent que la radio P2P)
- [x] **Correctif clavier (IME) sur `NearbyLobbyScreen`** : ajouter `imePadding()` / défilement automatique (`BringIntoViewRequester`) sur le profil musicien (*Nom • Instrument*) et le nom du salon pour que les champs restent visibles au-dessus du clavier
- [x] **Sélection explicite dans `ShareOrBackupDialog`** : sélecteur à 4 onglets (*Partitions / Setlists / Groupes / Sauvegarde*) permettant de choisir précisément quelle partition, setlist ou groupe envoyer via Nearby ou exporter en `.ostina`
- [x] **Synchro Pupitre branchée sur `ScoreReaderViewModel`** : relier `NearbyUiEvent.SyncReceived` dans `MainActivity` / `ScoreReaderViewModel.applyNearbySync` pour ouvrir le bon morceau (`activeScoreHash`), sauter à la mesure, appliquer la boucle A/B et ajuster le tempo quand le Chef pilote
- [x] **Persistance du profil musicien & réglages du salon** : `OstinaPreferences` (DataStore Preferences `1.3.0`) persistant `peerId`, *Nom • Instrument*, nom du salon, mode Privé/Ouvert et rôle Chef/Collab
- [x] **Nettoyage & UX Nearby** : `NearbyPlaceholderScreen.kt` supprimé, personnalisation du nom du salon ajoutée, et carnet des **Amis de confiance** affiché même hors session (avec retrait)
- [x] **Robustesse `GoogleNearbyTransport` & `NearbySessionController`** : purge automatique des fichiers temporaires `ostina_send_*.ostina` après transfert/échec/arrêt et reconnexion douce bornée à **3 tentatives** (`MAX_RECONNECT_ATTEMPTS = 3`)
- [x] **Bonus Bibliothèque & Setlists** : renommage atomique d'un groupe (`ScoreDao` + `PlaylistDao` en `@Transaction`) et d'une setlist (`PlaylistsScreen`), plus bascule dynamique **`Tout / Aucun`** dans `LibraryScreen`

---

## Lot 6 : Finition, i18n (5 Langues), `ShareScreen`, `SettingsScreen`, `InfoScreen` & Générateur Play Store
- [x] **Navigation basse à 4 onglets & `ShareScreen` dédié** (entre *Setlists* et *Nearby*) :
  - Extraire l'interface de partage / export `.ostina` de `NearbyLobbyScreen` vers un écran dédié et clair (`ShareScreen` : *Partition / Setlist / Groupe / Sauvegarde complète* avec action directe *Exporter `.ostina`* ou *Envoyer via Nearby* si session active)
  - Alléger `NearbyLobbyScreen` pour qu'il reste focalisé à 100 % sur la session P2P (*Créer / Rejoindre*, PIN, rôle, synchro, participants, amis de confiance)
- [x] `SettingsScreen` complet (DataStore Preferences via `OstinaPreferences.kt`) :
  - **Aperçu instantané des thèmes** : mini carte de prévisualisation en direct (*Obsidienne / Clair* + *Papier / Nuit*) en haut de l'écran
  - **Profil musicien centralisé** : déplacer la configuration *Nom • Instrument* depuis `NearbyLobbyScreen` vers `SettingsScreen`, avec **sélecteur prérempli réutilisant `InstrumentCatalog`** (30 instruments / 5 familles + recherche + champ libre optionnel) et **icônes vectorielles XML par famille** (`res/drawable/ic_instrument_*.xml` : Cuivres, Bois, Cordes, Clavier/Pincés, Voix — léger, zéro dépendance tierce)
  - **Affichage & Thèmes** : thème UI (`Sombre Obsidienne` / `Clair` / `Système`), thème partition par défaut (`Papier` / `Nuit`), zoom par défaut, auto-scroll anticipé ON/OFF
  - **Pupitre & Batterie** : **garder l'écran allumé (`keepScreenOn`)** sur le lecteur, **Mode Éco Pupitre / économie de batterie** (dimming auto `screenBrightness = 0.15f` après `120 s` en pause + 1er tap non destructif, curseur à `0 FPS` au repos), verrou anti-touche
  - **Audio & Travail** : gestion `.sf2` (import, sélection, suppression, **taille affichée en Mo**) + bouton **Test rapide (`La 440`)** pour valider le son après import + **bouton d'accès / installation 1 clic vers une SoundFont open source supérieure** (ex. *GeneralUser GS* ~30 Mo / *FluidR3_GM* ~140 Mo / *MuseScore General* — via lien navigateur externe + import SAF pour conserver zéro permission `INTERNET`), niveau de ducking Focus par défaut (`-6..-24 dB`), décompte (`0 | 1 | 2` mesures) & volume métronome par défaut, préférence enharmonique par défaut (`Auto | ♯ | ♭`), mapping pédale Bluetooth HID
  - **Sauvegardes & Restauration** : section dédiée dans `SettingsScreen` pour **exporter la bibliothèque complète (`.ostina`)**, **exporter un groupe**, **restaurer une sauvegarde**, afficher la date du dernier export et un **rappel doux** (pastille Limetine si > 30 jours sans export ou ≥ 10 partitions sans sauvegarde)
  - **Langue** : sélecteur in-app (`SYS | FR | EN | DE | ES | PT`)
  - **Réinitialisation propre** : bouton discret *Réinitialiser les réglages* (DataStore uniquement, confirmation requise, sans toucher à la bibliothèque Room)
- [x] **Confort Bibliothèque & Setlists (retours utilisateur Lot 5)** :
  - [x] **Renommer un groupe et/ou une setlist** (mise à jour atomique en base Room sur `scores.group_tag` et `playlists.group_tag` / `playlists.name` — livré dans Affinements Lot 5)
  - [x] **Tout sélectionner / Tout désélectionner** (bascule intelligente `Tout / Aucun` dans `LibraryScreen` — livré dans Affinements Lot 5)
- [x] `InfoScreen` (même gabarit et standard que les autres applis d'Antoine « Crock » Hory, ex. **Green Bee Darts**) :
  - Liens `antoinehory.fr`, `contact@antoinehory.fr`, soutien PayPal (`paypal.me/kuroku`), notation 5 ⭐ Play Store (`fr.antoinehory.ostina`), catalogue `pub:Crock`, 6 icônes vectorielles XML réseaux sociaux, version dynamique (`BuildConfig.VERSION_NAME`), résumé confidentialité **100 % offline**, mention licence **GNU GPLv3** & crédits open source (Verovio LGPLv3, TinySoundFont MIT, TinyMidiLoader ZLIB, `TimGM6mb.sf2` GPLv2, Plus Jakarta Sans OFL)
- [x] Traduction intégrale en **5 langues** : `values/` (EN défaut), `values-fr/`, `values-de/`, `values-es/`, `values-pt/` + `res/xml/locales_config.xml` + `LocaleHelper`
- [x] Suite JVM générateur Play Store `app/src/test/.../tools/` + tâche Gradle `./gradlew :app:generatePlayStoreAssets` (basée visuellement sur [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) & [`UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html)) :
  - `PlayStoreGraphicsRenderer` : mode préservation des artworks HD + génération de l'icône `512×512`, bannière `1024×500`, **5 screenshots marketing `1080×1920` × 5 langues** (`en-US`, `fr-FR`, `de-DE`, `es-ES`, `pt-PT`) et 5 planches de revue
  - `PlayStoreCopyCatalog` : régénération `PLAY_STORE.md` + `metadata/<locale>/{title,short_description,full_description}.txt` avec assertions strictes (`≤ 30 / ≤ 80 / ≤ 4000`)
  - `ReleaseNotesCatalog` : `RELEASE_NOTES_PLAY_CONSOLE.txt` sur **15 balises locales XML** (`≤ 500` car. / balise)
  - `PlayStoreAssetGeneratorTest` : audit complet des quotas, ressources et dimensions
- [x] Montée en version **`1.0.0`**, audit accessibilité TalkBack de base, **81/81 tests unitaires JVM verts**, build AAB/APK Release R8 (`:app:bundleRelease` & `:app:assembleRelease`) verts

---

## Annexes — Évolutions Post-V1 (Ne pas implémenter en V1)

### V2 — Annotations Pupitre & Édition Légère
- [ ] Couche d'annotations pupitre (doigtés, respirations, coups d'archet, surlignages) sauvegardée dans `.ostina`
- [ ] Éditeur léger de partitions directement sur `ScoreDocument` (correction de notes, ajout de mesures, export `.musicxml`)

### V3 — Générateur de Partition à l'Écoute (100 % Offline)
- [ ] Transcription monophonique offline via DSP Kotlin pur (détection pitch YIN/pYIN + onsets + quantification rythmique → `ScoreDocument`)
- [ ] Transcription polyphonique offline via modèle open source embarqué TFLite / ONNX Runtime (ex. *Basic Pitch*)
