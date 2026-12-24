# ROADMAP.md — Suivi d'Avancement du Projet (V1.0.0 — 6 Lots + Lot 7 v1.1.0 + Lot 8 v1.2.0 + Lot 9 v1.3.0 + Lot 10 v1.4.0 & Annexes V2/V3) — Ostinati

> L'agent IA doit consulter ce fichier avant chaque session, proposer **3 à 5 suggestions** avant d'entamer un nouveau Lot, et ne jamais démarrer le Lot `N+1` avant validation complète des tests unitaires et de la checklist du Lot `N`.
>
> **Référentiel UX/UI pour les Lots 3 à 6 :** [`docs/UI_UX_SPEC.md`](./UI_UX_SPEC.md) et prototype interactif [`docs/UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html).

Légende : `[x]` Terminé | `[/]` En cours | `[ ]` À faire

---

## Lot 1 : Socle, Domaine Pur (`ScoreDocument`), Import MusicXML / `.mscz` & Moteurs Natifs Verovio + `tsf.h` (16 Ko)
- [x] Initialisation du projet Android `fr.antoinehory.ostinati` (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `OstinatiApplication`, SDK 37, AGP 9.5.3, Kotlin 2.2.10, R8 global `ADR-010`, `app/src/main/keepRules/rules.keep`)
- [x] Direction Artistique & Assets de démarrage :
  - [x] `OstinatiTheme` (**Obsidienne `#0B0D10` + Limetine `#B4E619`** en mode Sombre, **Papier `#F6F7F4` + Encre `#111317`** en mode Clair)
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
  - [x] Intégration C/C++ NDK / CMake **`libostinati_audio.so` alignée 16 Ko** (`-Wl,-z,max-page-size=16384`) : **TinySoundFont (`tsf.h`)** + **TinyMidiLoader (`tml.h`)** + **AAudio** basse latence + limiteur doux `tanhf` + horloge atomique sans verrou (`ADR-003`)
- [x] `ScoreReaderScreen` V1 (import SAF, Play/Pause/Stop, `CursorTickBadge` isolé 0 recomposition, bascule Papier/Nuit, dialogue `ImportWarning`)
- [x] Fiabilisation `domain/` & tests unitaires JVM (**16/16 verts**) : `<backup>` multi-voix dans `MusicXmlSerializer`, `MuseScoreParser` (`DIVISIONS = 480`, multi-portées `<Part>`, `<VBox>`, `<Tuplet>`, `<Spanner type="Tie">`, saut canal 10), `MusicXmlParser` (`divisions` propagées, clé stable, `timewise`, `<sound tempo>` direct, `<unpitched>`), `ScoreArchiveExtractorTest` (Zip Slip, `.mxl`, `.mscz` MS4), non-régression sur les 4 `sample_scores/*.xml` + `05_musescore4_piano_polyphony.mscz`
- [x] Audio C++17 prêt Lot 2 & cycle de vie : `-O3` sans `-ffast-math`, 1 `MTrk` → 1 canal virtuel `tsf.h` (0-based, `MTrk 0` méta ignoré), headroom `-15 dB` / 64 voix, soft-clipper transparent (`0.75..0.98`), `AAUDIO_PERFORMANCE_MODE_NONE` (`burst × 4`), flux paresseux, `AudioFocus`, `ACTION_AUDIO_BECOMING_NOISY`, pause `ON_STOP`, télémétrie `OstinatiAudioDiag` (`xRunCount = 0`)
- [x] Pagination progressive Verovio (`IntersectionObserver` / `getPageWithElement`, éviction ±8 pages au-delà de 12 pages, normalisation IDs de reprises `-rend\d+`)
- [x] Build Release R8 global (`:app:assembleRelease` `11,33 Mo` + `:app:bundleRelease` `11,65 Mo`) & vérification ELF 16 Ko (`0x4000`) sur tous les `.so` Release
- [x] **Jalon critique de fin de Lot 1** : validation terrain `emulator-5554` (Clementi, Joplin `OstinatiAudioDiag` `xRunCount = 0` & `maxPeakBeforeLimiter ≤ 0.221`, `.mscz` MuseScore 4)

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

## Lot 4 : Bibliothèque Room, Groupes, Playlists (Setlists), Paquets `.ostinati` & Confort Pupitre
- [x] Création de la base Room (`data/local/AppDatabase.kt` v1 + KSP + export schémas JSON) :
  - `ScoreEntity` & `ScoreDao` (métadonnées, chemins fichiers privés, Groupes/Tags, `PracticePreset` JSON sauvegardé automatiquement : mix, focus, tempo, boucles nommées, transposition)
  - `PlaylistEntity`, `PlaylistItemEntity` & `PlaylistDao` (Setlists ordonnées, réorganisation drag & drop / boutons, duplication)
  - `TrustedPeerEntity` & `TrustedPeerDao` (préparé pour Lot 5)
- [x] Navigation basse épurée à **3 onglets max** (`LIBRARY` / `PLAYLISTS` / `NEARBY`) + `LibraryScreen` (Accueil) & `PlaylistsScreen` (alignés [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) §2.1–2.3) :
  - `LibraryScreen` : en-tête avec logo vectoriel Double Croissant + compteur tabulaire (accès `SettingsScreen` / `InfoScreen`), recherche instantanée (titre, compositeur, instruments), puces de filtres par **Groupes/Tags** (*Tous*, *Fanfare*, *Médiéval*, *Perso*…), carte Hero « Reprendre la répétition » (`Mes. X / Y` + barre de progression Limetine), liste avec pastilles de presets mémorisés, FAB étendu `＋ Importer` (SAF multi-formats & « Ouvrir avec Ostinati »)
  - `PlaylistsScreen` : bouton pilule `＋ Nouvelle`, cartes Setlist avec badge de groupe, compteur tabulaire (`X morceaux • ~Y min`), aperçu des 3 premiers titres, réorganisation drag & drop / boutons, et CTA pleine largeur **« Lancer sur pupitre → »** (enchaînement fluide depuis `ScoreReaderScreen`)
- [x] Alignement visuel `ScoreReaderScreen` & `MixerSheet` sur le référentiel UX/UI (§2.4–2.5) : barre haute `48.dp` (Papier/Nuit + verrou anti-touche), ~80 % partition SVG, bandeau boucle active + mini tiroir Tempo (`25..200 %`, Métronome, Décompte `0|1|2`), dock inférieur 1 main (5 emplacements dont Play/Pause rond Limetine `48.dp`), `MixerSheet` plafonné à **~62 % hauteur** (cycle Focus 3 états `FOCUS` / `SOLO` / `Normal`)
- [x] Export / Import de **paquets portables `.ostinati`** (`ScoreFileStorage.kt`, `OstinatiPackageManifest.kt`) :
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
- [x] Tests unitaires JVM (`OstinatiPackageTest`, `ZipSlipProtectionTest`, `PracticePresetCodecTest` — **68/68 verts**) + tests instrumentés Room (`AppDatabaseTest` écrit, build Release R8 vert)

### Pré-Lot 5 : Stockage Hybride sans Perte, Import en Lot (99+ morceaux) & Expressivité Audio
- [x] **Stockage hybride sans perte** : conserver le fichier source original intact (`.mscz`/`.mscx`/`.mxl`/`.musicxml`) + un cache MusicXML canonique généré à l'import pour une ouverture instantanée (évite toute perte sur `.mscz/.mscx` et tout re-parsing inutile)
- [x] **Importeur en lot (99+ partitions en 1 fois)** :
  - Sélection multiple SAF (`OpenMultipleDocuments`) **et** import d'un dossier complet SAF (`OpenDocumentTree`) ignorant les fichiers non musicaux
  - Support des archives `.zip`/`.ostinati` multi-partitions
  - Barre de progression (`Import X / 99…`) et **rapport récapitulatif** (`importés • doublons ignorés • erreurs` avec détail consultable)
  - Options avant/pendant l'import : **tag de groupe commun** et **case « Regrouper dans une nouvelle Setlist »**
- [x] **Déduplication SHA-256 & Migration Room v1 → v2** :
  - Colonne `content_hash` dans `ScoreEntity` (indexée) + colonne optionnelle `cached_xml_path` (cache MusicXML canonique)
  - Migration explicite Room `MIGRATION_1_2` + schéma JSON `2.json` exporté + test `AppDatabaseTest` (jamais de `fallbackToDestructiveMigration`)
- [x] **Correctif nuances MIDI CC11 (`ostinati_audio_engine.cpp`) & Expressivité** :
  - Découpler `midiTrackExpression_[vt]` (`TML_EXPRESSION_MSB`, CC 11) de `smoothedGain_[vt]` afin d'appliquer `midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]` sans écraser ni les nuances/crescendos ni le Mixer/Focus
  - Vérification des options MIDI Verovio (`index.html`) et test de non-régression sur les nuances/vélocités (`04_test_notation_osmd_all.xml` et une partition avec `<dynamics>`/`<wedge>`)

---

## Lot 5 : Social Maîtrisé 100 % Hors-Ligne (Google Nearby Connections `P2P_STAR`) & Sauvegarde Complète
- [x] Intégration `com.google.android.gms:play-services-nearby:19.3.0` + `kotlinx-coroutines-play-services:1.11.0`
- [x] Couche `data/nearby/` :
  - `NearbyPermissions` : permissions Android 10–16 pédagogiques (`neverForLocation` API 31+, zéro GPS requis sur Android 12+)
  - `NearbyProtocol` (codec pur Kotlin `MiniJson`, zéro réflexion R8), `NearbyTransport` (`Strategy.P2P_STAR`, `fr.antoinehory.ostinati.nearby.v1`), `InMemoryNearbyTransport` (loopback JVM)
  - `NearbySessionController` autoritaire : salons **Ouvert** ou **Privé (PIN Limetine 4 chiffres)**, droits **Lecture seule (Chef)** ou **Collaboratif (Écriture)**, transfert de partitions/setlists/groupes/bibliothèque `.ostinati` avec barre de progression (`Payload.fromFile`), **Synchro Pupitre** (morceau actif, mesure, boucle A/B, tempo) et **reconnexion douce aux micro-coupures**
  - **Transfert différentiel (Delta Sync via SHA-256)** : échange des `content_hash` à la connexion pour ne transférer que les partitions manquantes chez chaque musicien
  - **Profil musicien local** (« Nom • Instrument ») exploité dans le salon et dans le carnet local d'**Amis de confiance** (`TrustedPeerEntity`)
- [x] **Sauvegarde complète, Export granulaire & Restauration 1 clic (`.ostinati` / `.zip` — Local, Google Drive & Nearby)** :
  - Export granulaire vers fichier (feuille de partage SAF → téléphone ou Google Drive) **ou** transfert Nearby : **Partition seule**, **Setlist**, **Groupe complet** (partitions + setlists du groupe), ou **Bibliothèque complète** (toutes les partitions originales intactes, groupes, setlists & ordre, **favoris `is_favorite`**, presets `PracticePreset`, et carnet `TrustedPeerEntity`)
  - Restauration complète sans perte en 1 import (détection automatique du type d'archive, déduplication SHA-256, recréation des groupes/setlists/favoris/presets/amis et régénération du cache MusicXML canonique)
  - **Affectation au groupe parent à la réception** : conserver automatiquement le groupe de l'expéditeur dans les onglets Bibliothèque et Setlists
- [x] `NearbyLobbyScreen` & intégration `ScoreReaderScreen` / `PlaylistsScreen` (aligné [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) §2.7) :
  - En-tête *Pupitre Local* + badge Limetine `100 % Hors-ligne • Nearby P2P`, switch segmenté **`Créer un pupitre` | `Rejoindre`**
  - Carte Code PIN géant Limetine tabulaire (`4 8 2 1`) + bascule rapide `🔒 Privé (PIN)` / `🔓 Ouvert`
  - Sélecteur **`Chef (Lecture seule)`** vs **`Collaboratif (Écriture)`**, switch **Synchro Pupitre** (pilule discrète **`Synchronisé avec [Chef]`** dans le lecteur avec **pause synchro locale en 1 tap** et bouton **`↻ Rejoindre`**), liste des musiciens connectés avec profil *Nom • Instrument* + badge `Ami de confiance ✓` (Room) et CTA bas **`Partager…`** (*Partition / Setlist / Groupe / Bibliothèque*)
- [x] Tests unitaires JVM de protocole (`NearbyProtocolTest`), sauvegarde/restauration complète (`OstinatiBackupRestoreTest`) et loopback bout en bout hôte ↔ 2 clients (`NearbyLoopbackTest`) — **80/80 verts**, `:app:assembleRelease` R8 & `:app:assembleDebug` verts

### Affinements Lot 5 / Pré-Lot 6 (Retours terrain & Finition Nearby)
- [x] **Découpler Sauvegardes/Exports des permissions Nearby** : ne jamais exiger les permissions Bluetooth/Wi-Fi pour exporter ou sauvegarder une partition/setlist/groupe/bibliothèque en fichier `.ostinati` (les permissions Nearby ne bloquent que la radio P2P)
- [x] **Correctif clavier (IME) sur `NearbyLobbyScreen`** : ajouter `imePadding()` / défilement automatique (`BringIntoViewRequester`) sur le profil musicien (*Nom • Instrument*) et le nom du salon pour que les champs restent visibles au-dessus du clavier
- [x] **Sélection explicite dans `ShareOrBackupDialog`** : sélecteur à 4 onglets (*Partitions / Setlists / Groupes / Sauvegarde*) permettant de choisir précisément quelle partition, setlist ou groupe envoyer via Nearby ou exporter en `.ostinati`
- [x] **Synchro Pupitre branchée sur `ScoreReaderViewModel`** : relier `NearbyUiEvent.SyncReceived` dans `MainActivity` / `ScoreReaderViewModel.applyNearbySync` pour ouvrir le bon morceau (`activeScoreHash`), sauter à la mesure, appliquer la boucle A/B et ajuster le tempo quand le Chef pilote
- [x] **Persistance du profil musicien & réglages du salon** : `OstinatiPreferences` (DataStore Preferences `1.3.0`) persistant `peerId`, *Nom • Instrument*, nom du salon, mode Privé/Ouvert et rôle Chef/Collab
- [x] **Nettoyage & UX Nearby** : `NearbyPlaceholderScreen.kt` supprimé, personnalisation du nom du salon ajoutée, et carnet des **Amis de confiance** affiché même hors session (avec retrait)
- [x] **Robustesse `GoogleNearbyTransport` & `NearbySessionController`** : purge automatique des fichiers temporaires `ostinati_send_*.ostinati` après transfert/échec/arrêt et reconnexion douce bornée à **3 tentatives** (`MAX_RECONNECT_ATTEMPTS = 3`)
- [x] **Bonus Bibliothèque & Setlists** : renommage atomique d'un groupe (`ScoreDao` + `PlaylistDao` en `@Transaction`) et d'une setlist (`PlaylistsScreen`), plus bascule dynamique **`Tout / Aucun`** dans `LibraryScreen`

---

## Lot 6 : Finition, i18n (5 Langues), `ShareScreen`, `SettingsScreen`, `InfoScreen` & Générateur Play Store
- [x] **Navigation basse à 4 onglets & `ShareScreen` dédié** (entre *Setlists* et *Nearby*) :
  - Extraire l'interface de partage / export `.ostinati` de `NearbyLobbyScreen` vers un écran dédié et clair (`ShareScreen` : *Partition / Setlist / Groupe / Sauvegarde complète* avec action directe *Exporter `.ostinati`* ou *Envoyer via Nearby* si session active)
  - Alléger `NearbyLobbyScreen` pour qu'il reste focalisé à 100 % sur la session P2P (*Créer / Rejoindre*, PIN, rôle, synchro, participants, amis de confiance)
- [x] `SettingsScreen` complet (DataStore Preferences via `OstinatiPreferences.kt`) :
  - **Aperçu instantané des thèmes** : mini carte de prévisualisation en direct (*Obsidienne / Clair* + *Papier / Nuit*) en haut de l'écran
  - **Profil musicien centralisé** : déplacer la configuration *Nom • Instrument* depuis `NearbyLobbyScreen` vers `SettingsScreen`, avec **sélecteur prérempli réutilisant `InstrumentCatalog`** (30 instruments / 5 familles + recherche + champ libre optionnel) et **icônes vectorielles XML par famille** (`res/drawable/ic_instrument_*.xml` : Cuivres, Bois, Cordes, Clavier/Pincés, Voix — léger, zéro dépendance tierce)
  - **Affichage & Thèmes** : thème UI (`Sombre Obsidienne` / `Clair` / `Système`), thème partition par défaut (`Papier` / `Nuit`), zoom par défaut, auto-scroll anticipé ON/OFF
  - **Pupitre & Batterie** : **garder l'écran allumé (`keepScreenOn`)** sur le lecteur, **Mode Éco Pupitre / économie de batterie** (dimming auto `screenBrightness = 0.15f` après `120 s` en pause + 1er tap non destructif, curseur à `0 FPS` au repos), verrou anti-touche
  - **Audio & Travail** : gestion `.sf2` (import, sélection, suppression, **taille affichée en Mo**) + bouton **Test rapide (`La 440`)** pour valider le son après import + **bouton d'accès / installation 1 clic vers une SoundFont open source supérieure** (ex. *GeneralUser GS* ~30 Mo / *FluidR3_GM* ~140 Mo / *MuseScore General* — via lien navigateur externe + import SAF pour conserver zéro permission `INTERNET`), niveau de ducking Focus par défaut (`-6..-24 dB`), décompte (`0 | 1 | 2` mesures) & volume métronome par défaut, préférence enharmonique par défaut (`Auto | ♯ | ♭`), mapping pédale Bluetooth HID
  - **Sauvegardes & Restauration** : section dédiée dans `SettingsScreen` pour **exporter la bibliothèque complète (`.ostinati`)**, **exporter un groupe**, **restaurer une sauvegarde**, afficher la date du dernier export et un **rappel doux** (pastille Limetine si > 30 jours sans export ou ≥ 10 partitions sans sauvegarde)
  - **Langue** : sélecteur in-app (`SYS | FR | EN | DE | ES | PT`)
  - **Réinitialisation propre** : bouton discret *Réinitialiser les réglages* (DataStore uniquement, confirmation requise, sans toucher à la bibliothèque Room)
- [x] **Confort Bibliothèque & Setlists (retours utilisateur Lot 5)** :
  - [x] **Renommer un groupe et/ou une setlist** (mise à jour atomique en base Room sur `scores.group_tag` et `playlists.group_tag` / `playlists.name` — livré dans Affinements Lot 5)
  - [x] **Tout sélectionner / Tout désélectionner** (bascule intelligente `Tout / Aucun` dans `LibraryScreen` — livré dans Affinements Lot 5)
- [x] `InfoScreen` (même gabarit et standard que les autres applis d'Antoine « Crock » Hory, ex. **Green Bee Darts**) :
  - Liens `antoinehory.fr`, `contact@antoinehory.fr`, soutien PayPal (`paypal.me/kuroku`), notation 5 ⭐ Play Store (`fr.antoinehory.ostinati`), catalogue `pub:Crock`, 6 icônes vectorielles XML réseaux sociaux, version dynamique (`BuildConfig.VERSION_NAME`), résumé confidentialité **100 % offline**, mention licence **GNU GPLv3** & crédits open source (Verovio LGPLv3, TinySoundFont MIT, TinyMidiLoader ZLIB, `TimGM6mb.sf2` GPLv2, Plus Jakarta Sans OFL)
- [x] Traduction intégrale en **5 langues** : `values/` (EN défaut), `values-fr/`, `values-de/`, `values-es/`, `values-pt/` + `res/xml/locales_config.xml` + `LocaleHelper`
- [x] Suite JVM générateur Play Store `app/src/test/.../tools/` + tâche Gradle `./gradlew :app:generatePlayStoreAssets` (basée visuellement sur [`UI_UX_SPEC.md`](./UI_UX_SPEC.md) & [`UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html)) :
  - `PlayStoreGraphicsRenderer` : mode préservation des artworks HD + génération de l'icône `512×512`, bannière `1024×500`, **5 screenshots marketing `1080×1920` × 5 langues** (`en-US`, `fr-FR`, `de-DE`, `es-ES`, `pt-PT`) et 5 planches de revue
  - `PlayStoreCopyCatalog` : régénération `PLAY_STORE.md` + `metadata/<locale>/{title,short_description,full_description}.txt` avec assertions strictes (`≤ 30 / ≤ 80 / ≤ 4000`)
  - `ReleaseNotesCatalog` : `RELEASE_NOTES_PLAY_CONSOLE.txt` sur **15 balises locales XML** (`≤ 500` car. / balise)
  - `PlayStoreAssetGeneratorTest` : audit complet des quotas, ressources et dimensions
- [x] Montée en version **`1.0.0`**, audit accessibilité TalkBack de base, **81/81 tests unitaires JVM verts**, build AAB/APK Release R8 (`:app:bundleRelease` & `:app:assembleRelease`) verts

---

## Lot 7 (v1.1.0) : Retours Terrain — Gravure Expressive, Mixer Accordéon, Chargement Progressif & Icônes d'Instruments

### 7.1. Mixer : Visibilité Globale (« Tout afficher / Tout masquer ») & Cartes Accordéon (`ADR-019`)
- [x] Ajouter les contrôles globaux **`Tout afficher` / `Tout masquer`** en 1 tap dans `MixerSheet.kt` (`ScoreReaderViewModel.setAllTracksVisible(visible: Boolean)`), en autorisant le masquage complet de toutes les pistes (retrait du blocage `currentHidden.size >= tracks.size - 1`)
- [x] Afficher un **état vide non destructif** sur `ScoreReaderScreen` lorsque toutes les pistes sont masquées (*« Toutes les pistes sont masquées »* + actions rapides *Tout afficher* / *Ouvrir le Mixer*, sans couper la lecture audio)
- [x] Transformer les cartes de pistes dans `MixerSheet.kt` en **blocs accordéon** fluides (`animateContentSize()` + `AnimatedVisibility`) : toute piste masquée (`VisibilityOff`) se replie sur **une seule ligne compacte** (`~48.dp` : œil barré, icône d'instrument, nom grisé, badge dB/Focus discret, Mute) ; ré-afficher l'œil la redéploie intégralement
- [x] *(Suggestion validée)* Ajouter un geste **appui long sur l'œil** (« Isoler ma voix — afficher seule ») pour masquer toutes les autres pistes en 1 tap + option de tri/regroupement avec pistes visibles en tête (dans une `LazyColumn` dotée de `key` + `contentType`, ou `Column` si ≤ 6 pistes)

### 7.2. Feedback Visuel Progressif au Chargement Verovio (`ADR-019`)
- [x] Exposer `ScoreLoadingStage` (`IDLE`, `READING_FILE`, `INITIALIZING_ENGINE`, `ENGRAVING_PAGES`, `PREPARING_AUDIO`, `READY`) dans `ScoreViewportEngine` / `VerovioViewportEngine`, alimenté depuis `assets/verovio/index.html` via `@JavascriptInterface fun onLoadingStage(stage: String, detail: String)`
- [x] Supprimer le flash blanc : synchroniser immédiatement la couleur de fond de la `WebView` sur `SheetThemeMode` (`PAPER` / `NIGHT`) avant `loadUrl()` et masquer le texte HTML brut `"Loading Verovio..."`
- [x] Découper de façon asynchrone (`setTimeout(0)` / `requestAnimationFrame`) l'initialisation WASM, `loadData` + gravure SVG et la génération MIDI/`timemap` dans `index.html` pour éviter tout gel visuel
- [x] Superposer un composant Compose thématisé **`ScoreEngravingOverlay`** dans `ScoreReaderScreen` tant que `!layoutReady` : portées squelettes animées (shimmer doux déclenché après `~150 ms` pour éviter tout clignotement sur petites partitions, coupé à `0 FPS` dès `READY`), barre de progression Limetine animée par étape, libellé d'étape localisé, message rassurant au-delà de `2,5 s` pour les gros conducteurs multi-voix et fondu sortant fluide via `Modifier.graphicsLayer { alpha = ... }` dès `READY` *(optionnel : évaluer le préchauffage/réutilisation sûre du moteur Verovio sans fuite mémoire)*

### 7.3. Icônes Vectorielles Individuelles par Instrument (`ADR-019`)
- [x] Créer des icônes vectorielles XML monochromes `24×24 dp` (`res/drawable/ic_inst_*.xml`) distinctes et cohérentes pour chaque instrument d'`InstrumentCatalog` (Piano, Tuba, Euphonium, Trombone, Trompette/Cornet, Cor d'harmonie, Saxhorn Alto, Clarinette, Saxophone Soprano, Saxophone Alto/Ténor, Saxophone Baryton, Flûte traversière, Flûte à bec, Hautbois, Basson, Violon, Alto, Violoncelle, Accordéon diatonique, Guitare, Voix Soprano/Alto/Ténor/Basse) + **Cornemuse** (`ic_inst_bagpipe.xml`, profil ajouté à `InstrumentCatalog`) + **Percussions** (`ic_inst_percussion.xml`)
- [x] Étendre `InstrumentIconHelper.kt` (`InstrumentProfile.iconRes()`, `ScoreTrackInfo.resolveIconRes()` via auto-détection + flag percussion, fallback par famille conservé) et l'intégrer dans `MixerSheet`, `TransposeSheet`, `SettingsScreen` et `NearbyLobbyScreen`

### 7.4. Fidélité des Notes Liées — Ties & Slurs (`ADR-018`)
- [x] Modéliser les liaisons de prolongation par note individuelle (`ScoreNote` portant `pitch`, `tieStart`, `tieStop` dans `ScoreEvent.NoteGroup`) au lieu de booléens globaux d'accord ; corriger `MusicXmlParser` pour préserver `tieStart`/`tieStop` sur les notes `<chord/>`
- [x] Émettre systématiquement le couple **`<tie type="start|stop"/>` (audio) + `<notations><tied type="start|stop"/></notations>` (gravure visuelle Verovio)** dans `MusicXmlSerializer.kt`
- [x] Supporter dans `MuseScoreParser.kt` les deux syntaxes de liaison de prolongation : `<Spanner type="Tie"><next>/<prev>` (MS3/MS4) **et** `<Tie id="..."/>` / `<endSpanner id="..."/>` (MS2/MS3)
- [x] Supporter intégralement les **liaisons d'expression / phrasé (Slurs)** (`<Spanner type="Slur">` dans `MuseScoreParser`, `<notations><slur type="start|stop" number="..."/>` dans `MusicXmlParser` et `MusicXmlSerializer`, y compris slurs multi-mesures et imbriqués `1..6`)
- [x] Vérifier la non-régression dans `MusicXmlTransposer` et `MusicXmlPartFilter` (liaisons à cheval sur barre de mesure et altérations accidentelles sur notes liées)

### 7.5. Ornements, Petites Notes (Grace Notes) & N-olets / Traits Rapides (`ADR-018`)
- [x] **Petites notes (Grace notes)** — cornemuse, trompette, fanfare : modéliser `GraceType` (`ACCIACCATURA`, `APPOGGIATURA`, `GRACE`) à durée `0` ticks ; parser `<acciaccatura/>`, `<appoggiatura/>`, `<grace4/>`/`<grace8/>`/`<grace16/>`/`<grace32/>` (et variantes `*after`, groupes de plusieurs petites notes consécutives) dans `MuseScoreParser`, corriger `<note><grace/>` dans `MusicXmlParser` (`0` tick au lieu de `divisions`), et sérialiser `<grace slash="yes"/>` / `<grace/>` **sans `<duration>`** et **hors somme `<backup>`** dans `MusicXmlSerializer`
- [x] **N-olets (Tuplets) & traits rapides** — triolets, quintolets, sextolets, septolets, descentes rapides de clarinette : modéliser `TupletInfo` (`actualNotes`, `normalNotes`, `normalType`, débuts/fins imbriqués) dans `ScoreEvent`, émettre **`<time-modification>` + `<notations><tuplet type="start|stop" number="..."/>`** dans `MusicXmlSerializer`, supporter `128th` (avec fallback propre) dans `MuseScoreParser` sans repli en `"quarter"`, et sécuriser les arrondis de ticks sans dérive rythmique
- [x] **Ornements, articulations & glissandos** : parser `<Articulation>` (MS3), `<Ornament>` (MS4), `<Spanner type="Trill">`, `<Spanner type="Glissando">`, `<Fermata>`, `<Tremolo>` dans `MuseScoreParser` et sérialiser MusicXML `<notations><ornaments>` (`trill-mark`, `mordent`, `inverted-mordent`, `turn`, `inverted-turn`, `wavy-line`, `tremolo`), `<articulations>` (`staccato`, `accent`, `tenuto`, `strong-accent`), `<fermata/>` et `<glissando type="start|stop"/>`

### 7.6. Préservation des Répétitions, Nuances & Marqueurs Système au Masquage + Cache XML `cache_v2_` (`ADR-018`)
- [x] **Migration des marqueurs système dans `MusicXmlPartFilter.kt`** : avant de supprimer les `<part>` masquées (notamment `P1`), extraire et fusionner sans doublon dans la **nouvelle première `<part>` visible** tous les marqueurs de niveau système : `<barline><repeat>`, `<barline><ending>` (voltas `1.`/`2.`), `<bar-style>` (`light-heavy`/`light-light`), `<direction>` contenant `<rehearsal>`, `<metronome>`, `<sound tempo>`, `<segno/>`, `<coda/>`, *D.C./D.S./Fine/To Coda* (sans dupliquer les `<dynamics>` déjà présentes sur la partie cible) ; appliquer le même garde-fou dans `filterPartStavesInPlace` (conserver les `<direction>` système ou partagées attachées à `<staff>1</staff>`)
- [x] **Nuances, soufflets & navigation dans `MuseScoreParser.kt` + `MusicXmlSerializer.kt`** : parser et sérialiser les nuances `<Dynamic><subtype>` (`ppp..fff`, `fp`, `sfz`, `rfz` → `<direction><direction-type><dynamics>`), soufflets `<Spanner type="HairPin">` (`<wedge type="crescendo|diminuendo|stop"/>`), `<Jump>` (*D.C.*, *D.S. al Fine/Coda*) et `<Marker>` (*Segno*, *Coda*, *Fine*, *To Coda*), et propager les barres de reprise/voltas depuis `Staff 1` vers les parties si nécessaire
- [x] **Invalidation transparente du cache XML (`cache_v2_`)** : versionner le préfixe dans `ScoreFileStorage.kt` (`cache_v2_`) et `LibraryRepository.kt` afin que les `.mscz`/`.mscx` déjà en base Room régénèrent automatiquement leur MusicXML enrichi depuis le fichier source original intact (zéro migration Room, zéro ré-import utilisateur)

### 7.7. Finition, i18n (5 langues), Tests JVM, Build Release R8 & Assets Play Store (`1.1.0`)
- [x] Traduire les nouvelles chaînes dans les 5 langues (`values/`, `values-fr/`, `values-de/`, `values-es/`, `values-pt/`)
- [x] Ajouter les tests unitaires JVM dédiés (ties/slurs `.mscx` & `.musicxml`, grace notes cornemuse/trompette à `0` tick avec **invariant de somme `<duration>` == signature rythmique**, tuplets/triolets/descente clarinette `128th` & `<time-modification>`, ornements/glissandos, nuances/hairpins, préservation reprises/voltas/nuances/repères dans `MusicXmlPartFilter` quand seule la Trompette est affichée, régénération `cache_v2_`, catalogue/icônes d'instruments)
- [ ] Valider visuellement sur appareil/émulateur ou Previews Compose : chargement progressif sans flash blanc, accordéon Mixer + Tout masquer/Tout afficher, rendu Verovio des liaisons/ornements/triolets et filtrage fanfare Trompette seule
- [x] Monter en version **`1.1.0` (`versionCode = 2`)**, mettre à jour `CHANGELOG.md` et `ReleaseNotesCatalog.kt`, exécuter `./gradlew :app:generatePlayStoreAssets`, `:app:testDebugUnitTest`, `:app:assembleRelease` et `:app:bundleRelease` (R8 global)

---

## Lot 8 (v1.2.0) : Retours Terrain — Percussions Officielles, Grands Conducteurs (23+ voix), Synchro Audio/Bluetooth, Métronome Autonome & Ergonomie Pupitre

### 8.1. Notation Officielle des Percussions (Verovio `<unpitched>` + `<midi-unpitched>` + `<notehead>` + Portées 1/3/5 lignes)
- [x] Étendre `ScoreDocument.kt` (`ScoreTrackInfo` : `staffLines: Int = 5`, table `drumInstruments` ; `ScoreNote` : champ optionnel `unpitched: UnpitchedSpec?` portant `displayStep`, `displayOctave`, `notehead`, `midiUnpitched`, `instrumentId`, `stemDirection`)
- [x] Mettre à jour `MuseScoreParser.kt` pour parser `<StaffType group="percussion"><lines>` (portées 1, 3 ou 5 lignes) et la table `<Instrument><Drum pitch="N">` (`<line>`, `<head>`, `<stemDirection>`, `<name>`), convertir `<line>` en position visuelle `<display-step>/<display-octave>` (au lieu de notes mélodiques `C2/D2/F#2` sous la portée) avec une **table de repli GM standard (`35..81`)** si `<Drum>` est absent, et mapper les têtes de notes (`cross` → `x`, `xcircle` → `circle-x`, `diamond`, `triangle`, `slash`, `normal`)
- [x] Mettre à jour `MusicXmlSerializer.kt` pour émettre `<score-instrument id="...">` + `<midi-instrument><midi-channel>10</midi-channel><midi-program>1</midi-program><midi-unpitched>{midi+1}</midi-unpitched></midi-instrument>` (vérifié sur Verovio `6.5.0` : 1-based `37` → MIDI canal 10 note `36`), `<staff-details><staff-lines>N</staff-lines></staff-details>` si `staffLines != 5`, omettre `<key>` sur les percussions et sérialiser `<unpitched>`, `<instrument id="..."/>`, `<notehead>` et `<stem>`
- [x] Corriger `MusicXmlParser.kt` : détecter `isPercussion` aussi depuis `<clef><sign>percussion</sign>` ou `<unpitched>`, préserver `UnpitchedSpec`, et **ne plus attribuer par défaut le canal 10 (`isPercussion = true`) à la 10e piste mélodique** lorsque `<midi-channel>` est absent
- [x] Versionner le cache disque MusicXML (`cache_v3_` dans `ScoreFileStorage.kt` / `LibraryRepository.kt`) pour régénérer automatiquement les `.mscz`/`.mscx` existants depuis le fichier source intact (zéro migration Room, zéro ré-import)

### 8.2. Justesse & Polyphonie des Grands Conducteurs d'Harmonie (23+ pistes simultanées)
- [x] **Anacrouses, silences partiels & entrées mi-mesure dans `MuseScoreParser.kt`** : supporter `<Measure len="a/b">` (mesures d'anacrouse / incomplètes), `<Rest><duration>a/b</duration>` (MS4) et `<location><fractions>` / `<tick>` (voix secondaires) afin d'éliminer tout décalage rythmique entre les 23 pupitres dès la mesure 1
- [x] **Transpositions complexes & changements d'instrument en cours de morceau** :
  - Parser dans `MuseScoreParser.kt` les clés octaviées (`G8va`, `G8vb`, `F8vb` → `<clef-octave-change>`), `<Spanner type="Ottava">` et vérifier `<KeySig>` concert vs écrit (MS3 `<accidental>` vs MS4 `<concertKey>`) + `<transposeChromatic>`/`<transposeDiatonic>`/`<tpc2>`
  - Normaliser en pré-traitement MusicXML pur Kotlin les changements de `<attributes><transpose>` après la mesure 1 ainsi que `<sound transpose="..."/>` (vérifié sur Verovio `6.5.0` : Verovio ignore `<transpose>` au-delà de la mesure 1 et `<sound transpose/>`, générant jusqu'à 7 demi-tons d'écart)
- [x] **Fiabilisation canaux MIDI > 16 & drapeau batterie sur grands conducteurs** : empêcher qu'une piste mélodique d'un conducteur 23 pistes ne soit classée `trackIsDrum = true` dans `smf_track_parser.h` / `ostinati_audio_engine.cpp` en cas de collision canal 10, et filtrer les CC/RPN parasites (`Bank Select` inexistant, tuning/pitch bend résiduels non réinitialisés) dans `applyMidiEvent`
- [x] **Polyphonie & Headroom C++ pour grands ensembles (`ostinati_audio_engine.cpp`)** : porter `kMaxVoices` de `64` à **`160`** pour supprimer le vol de voix sur 23 pistes tutti (presets multi-couches `TimGM6mb.sf2`), et adapter dynamiquement le headroom global selon `musicalTrackCount` (`-15 dB` ≤ 8 pistes, progressif jusqu'à `-20 dB` au-delà de 16 pistes) afin d'éviter toute saturation/intermodulation
- [x] **Diagnostic terrain `OstinatiHarmonieDiag` (debug)** : journaliser au chargement (hors thread RT) un résumé concis par piste (nom, clé, `<transpose>`, canal MIDI, programme GM, `isDrum`, plage MIDI min/max) pour diagnostiquer instantanément tout conducteur atypique (`.mscz` ou `.musicxml`) + test JVM synthétique « harmonie 23 pistes »

### 8.3. Synchronisation Audio / Affichage Haute Précision (Fanfare Multi-Voix, Vue Filtrée & Latence Bluetooth)
- [x] **Compensation de latence Bluetooth A2DP (`ostinati_audio_engine.cpp`)** : lever le plafond trop restrictif `maxInFlight = max(bufferCapacityFrames_ * 2, bufferSizeFrames_)` (~40–80 ms) jusqu'à `0.5 s` (`sampleRate_ * 0.5`) pour suivre réellement la latence Bluetooth (`150–300 ms`), et ajouter un **réglage fin d'offset audio/curseur (`-250 ms .. +250 ms`)** dans `SettingsScreen` / `OstinatiPreferences` avec **boutons rapides `0 ms` / `-120 ms` / `-180 ms`** et affichage de la latence brute estimée (zéro re-gravure Verovio)
- [x] **Synchro note-à-note préservée en vue filtrée (`assets/verovio/index.html`)** : dans `relayoutSvgOnly` (`isFiltered = true`), ne plus vider `ev.noteIds = []` (qui faisait basculer sur une interpolation linéaire par mesure) ; ré-associer les événements du `timemap` complet aux notes du SVG filtré par `(measureIndex, relQ)`
- [x] **Boucle curseur unifiée sans double polling (`VerovioScoreHostView.kt` & `TsfNativeAudioEngine.kt`)** : éliminer le cumul de latence des deux boucles `delay(20 ms)` + `delay(25 ms)` au profit d'un rafraîchissement cadencé `withFrameNanos` (throttlé ~30–40 Hz, `0 FPS` en pause) lisant directement l'horloge native
- [x] **Élimination des micro-gels de changement de page sur 15–23 voix (`assets/verovio/index.html`)** : pré-rendre la page `N+1` de manière anticipée/asynchrone dès la seconde moitié de la page `N` et limiter `cachePageGeometry()` aux seuls éléments référencés par `cursorEvents` (éviter 1 000+ reflows `getBoundingClientRect()` synchrones en plein jeu)

### 8.4. Boucle A/B : Slider Unique à 2 Curseurs (`RangeSlider`) Limetine
- [x] Remplacer les deux `Slider` séparés (début / fin) dans `LoopSheet` (`ui/reader/LoopBarOverlay.kt`) par un **unique `RangeSlider` Material 3** (`value = startM.toFloat()..endM.toFloat()`, `valueRange = 0f..safeMaxMeasure.toFloat()`)
- [x] Appliquer les couleurs de piste explicites : **plage active entre les 2 curseurs en Limetine (`OstinatiColors.Limetine`)**, zones hors boucle neutres (`MaterialTheme.colorScheme.outlineVariant`), poignées en Limetine
- [x] Conserver l'affichage tabulaire (`tnum`) `M.A – M.B` (+ nombre de mesures), autoriser `A == B` (boucle 1 mesure), ajouter un bouton **Réinitialiser** (toute la partition) et placer les micro-boutons `− / +` directement sous chaque extrémité (`M.A` / `M.B`) avec retour haptique léger pour ajuster à la mesure près sur les longs conducteurs (100+ mesures)

### 8.5. Modale Complète Scrollable pour le Contenu d'une Setlist (`PlaylistsScreen.kt`)
- [x] Remplacer le `Toast` au tap sur une carte Setlist dans `PlaylistsScreen.kt` par une **`ModalBottomSheet` (`SetlistDetailSheet`)** thématisée Obsidienne/Limetine
- [x] Afficher l'en-tête de la setlist (badge groupe, titre, compteur tabulaire `X morceaux • ~Y min`, action rapide « Gérer / Réordonner »), puis la **liste complète et scrollable** (`LazyColumn`) de tous les morceaux numérotés (tap sur un titre = lancement direct sur pupitre à cet index via `openSetlist(setlist, startIndex = idx)`)
- [x] Fixer en bas de la modale (au-dessus des insets `navigationBarsPadding()`) le bouton CTA pleine largeur Limetine **« Lancer sur pupitre → »**

### 8.6. Contrôles Écouteurs Bluetooth (`MediaSession` Play / Pause / Suivant / Précédent)
- [x] Créer `data/engine/OstinatiMediaSessionController.kt` adossé à **`android.media.session.MediaSession`** (natif API 29+, zéro dépendance externe supplémentaire), isolé hors `domain/`
- [x] Activer la `MediaSession` tant que le lecteur est ouvert, synchroniser `PlaybackState` (`PLAYING` / `PAUSED` / `STOPPED`) et `MediaMetadata` (titre + compositeur de la partition active)
- [x] Router les commandes AVRCP des écouteurs Bluetooth :
  - `onPlay()` / `onPause()` / `onStop()` / `KEYCODE_HEADSETHOOK` / `KEYCODE_MEDIA_PLAY_PAUSE` → lecture / pause / arrêt
  - `onSkipToNext()` / `KEYCODE_MEDIA_NEXT` → **morceau suivant** dans la Setlist (si active, sinon repère de section suivant)
  - `onSkipToPrevious()` / `KEYCODE_MEDIA_PREVIOUS` → retour début du morceau si > 3 s écoulées, sinon **morceau précédent** dans la Setlist
- [x] Compléter `PedalKeyHandler.kt` avec `KEYCODE_MEDIA_PLAY`, `KEYCODE_MEDIA_PAUSE`, `KEYCODE_MEDIA_NEXT`, `KEYCODE_MEDIA_PREVIOUS`, `KEYCODE_HEADSETHOOK`, ajouter un réglage d'activation (ON par défaut) dans `SettingsScreen` / `OstinatiPreferences`, et libérer proprement la session à la fermeture du lecteur

### 8.7. Métronome Autonome (Standalone) & Sons Batterie SoundFont (Temps 1 / Autres Temps)
- [x] **Domaine pur (`domain/playback/`)** : créer `MetronomeSoundCatalog.kt` (Clic synthétique classique par défaut + sélection musicale curatée de sons batterie GM — Woodblock aigu `76`/grave `77`, Rimshot `37`, Claves `75`, Cowbell `56`, Charley fermé `42`/pédale `44`, Shaker `69`, Triangle `80`, Caisse claire `38`, Grosse caisse `36`, Bongos `60`/`61` — + catalogue GM complet `35..81` dépliable) et `TapTempoCalculator.kt` (moyenne glissante 4–6 taps, reset auto après 2 s)
- [x] **Moteur C++ AAudio (`ostinati_audio_engine.h/.cpp`, `jni_bridge.cpp`, `TsfNativeAudioEngine.kt`, `ScoreAudioEngine`)** :
  - Pré-allouer hors thread RT un canal virtuel dédié `kMetronomeDrumChannel = kMaxVirtualTracks` (`flag_mididrums = 1`, banque 128 de la `.sf2` active — zéro sample WAV supplémentaire, 0 octet en plus dans l'APK)
  - Supporter `setMetronomeSounds(accentKey: Int, beatKey: Int)` (`-1` = clic PCM synthétique, `35..81` = note batterie SoundFont GM) partagé entre le **métronome autonome**, le **métronome du lecteur** et le **décompte**, ainsi que `previewMetronomeSound(soundKey)` (pré-écoute au tap)
  - Implémenter le mode **Métronome Autonome `sample-accurate`** (`startStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision)`, `updateStandaloneMetronome(...)`, `stopStandaloneMetronome()`) publiant sans verrou `currentStandaloneBeatAtomic` (animation des pastilles à 60 fps)
- [x] **UI (`ui/metronome/MetronomeScreen.kt` + persistance `OstinatiPreferences`)** :
  - Accès en 1 tap depuis l'en-tête de `LibraryScreen` (icône Métronome aux côtés de Paramètres/Infos, sans surcharger la barre basse) et raccourci depuis `LoopSheet`
  - Interface pupitre Obsidienne & Limetine : pastilles de temps animées (Temps 1 Limetine, tap sur une pastille pour basculer Accentué / Normal / Muet) + pulsation visuelle discrète autour du BPM, BPM géant tabulaire (`tnum`) `30..260 BPM` + `−5 / −1 / +1 / +5` + **Tap Tempo**, volume métronome dédié mémorisé séparément du mixer, chiffrages (`2/4`, `3/4`, `4/4`, `5/4`, `6/8`, `7/8`, `9/8`, `12/8`), subdivisions (noire / croche / triolet / double-croche), sélecteur indépendant **Son Temps 1** / **Son Autres temps** (`Clic PCM synthétique` `-1` par défaut, badge `SF2` sur sons SoundFont) avec pré-écoute instantanée + nom de la SoundFont active, coupure propre à l'ouverture d'une lecture partition, bouton rond central Limetine Démarrer/Arrêter, `keepScreenOn` actif en marche

### 8.8. Bibliothèque : Recherche Dépliable sur Bouton Loupe & Placeholder Compact 1 Ligne (`LibraryScreen.kt`)
- [x] Retirer le champ `OutlinedTextField` permanent en haut de `LibraryScreen.kt` (gain d'espace vertical immédiat) et placer un **bouton icône Loupe (`Icons.Rounded.Search`)** dans l'en-tête (teinté Limetine si un filtre texte est actif)
- [x] Ouvrir/replier un champ de recherche compact (`AnimatedVisibility` + `FocusRequester` auto-focus au tap sur la loupe, fermeture/effacement au tap sur `×` ou retour arrière)
- [x] Raccourcir `library_search_hint` dans les 5 langues (`Rechercher…`, `Search…`, `Suchen…`, `Buscar…`, `Procurar…`) et forcer `maxLines = 1` + `overflow = TextOverflow.Ellipsis` sur le placeholder pour garantir **1 seule ligne** sans retour à la ligne en FR

### 8.9. Finition, i18n (5 langues), Tests JVM, Build Release R8 & Assets Play Store (`1.2.0`)
- [x] Traduire toutes les nouvelles chaînes dans les 5 langues (`values/`, `values-fr/`, `values-de/`, `values-es/`, `values-pt/`)
- [x] Ajouter les tests unitaires JVM dédiés (percussions `<unpitched>` + `<midi-unpitched>` + `<notehead>` + portées 1/5 lignes, anacrouses `<Measure len>` & `<location>` dans `MuseScoreParser`, normalisation `<transpose>` multi-mesures & non-collision canal 10 sur 23 pistes, `MetronomeSoundCatalog`, `TapTempoCalculator`, mapping `PedalKeyHandler` media keys)
- [x] Valider sur appareil physique (avec écouteurs Bluetooth + conducteur 23 pistes + partition batterie/fanfare) : rendu percussions, justesse 23 pistes, synchro audio/affichage, `RangeSlider` Limetine, modale Setlist, recherche dépliable Bibliothèque, boutons BT Play/Pause/Suivant, métronome autonome & sons batterie `.sf2`
- [x] Mettre à jour `docs/ARCHITECTURE.md`, `docs/DECISIONS.md` (ADR-020+), `docs/MUSIC_ENGINES_SPEC.md`, `docs/UI_UX_SPEC.md`, `CHANGELOG.md`, `ReleaseNotesCatalog.kt`, monter en version **`1.2.0` (`versionCode = 3`)**, exécuter `./gradlew :app:generatePlayStoreAssets`, `:app:testDebugUnitTest`, `:app:assembleRelease` et `:app:bundleRelease` (R8 global + vérification ELF 16 Ko)

---

## Lot 9 (v1.3.0) : Retours Terrain — Fiabilité Verovio/Grands Conducteurs, Tactile (Tap-to-Seek & Boucle Glissée), Personnalisation Highlight, Métadonnées/Stats & Ergonomie Pupitre

### 9.1. Fiabilisation Changement de Partition & Performance Zoom / Rotation (Grands Conducteurs 23+ voix)
- [x] **Annulation de chargement & reset état (`ScoreReaderViewModel.kt`, `VerovioViewportEngine.kt`)** : annuler toute coroutine `openScoreJob` concurrente et appeler `viewportEngine.resetForLoading()` (vide `musicXml` / `displayMusicXml`, `layoutReady = false`, incrémente `revision`) dès le début de `openLibraryScore()`, `applyNearbySync()` et `closeReader()` pour éviter que `VerovioScoreHostView` n'affiche brièvement la partition précédente au montage
- [x] **Génération atomique `renderGen` anti-courses (`VerovioScoreHostView.kt`, `assets/verovio/index.html`)** : passer `renderGen` (`revision`) et `displayMusicXml` optionnel dans un seul appel atomique `renderMusicXml(b64, theme, zoom, gen, displayB64)` ; vérifier `gen === activeRenderGen` à chaque `yieldFrame`, dans `relayoutSvgOnly` et côté Kotlin dans `OstinatiBridge.onScoreRendered(gen, ...)` pour ignorer toute réponse obsolète
- [x] **Accélération du zoom et de la rotation (`assets/verovio/index.html`, `VerovioScoreHostView.kt`)** :
  - Utiliser `toolkit.redoLayout({ resetCache: false })` au lieu de `toolkit.loadData(svgXml)` lorsque le XML ne change pas (gain ~2×–3× en évitant le re-parsing XML)
  - Supprimer la boucle `O(N_notes)` appelant `toolkit.getPageWithElement(lookup)` des milliers de fois au profit du cache `measurePageMap[measureIndex]` (`O(M_measures)`, ~40× moins d'appels WASM) dans `relayoutSvgOnly` et `doRenderAudioAndTimemapStep`
  - Rendre uniquement `activePageNum` immédiatement, puis `activePageNum + 1` en différé (`setTimeout(..., 40)`) au lieu de forcer les pages 1 & 2
  - Relever le debounce `resize` à `260 ms` et exécuter le relayout derrière un `yieldFrame` en émettant `onRelayoutStarted` / `onRelayoutComplete` pour afficher `ScoreEngravingOverlay` sans gel apparent ni coupure AAudio

### 9.2. Tap-to-Seek Fiable Partout sur la Partition & Actif en Pause
- [x] **Hit-test géométrique complet (`assets/verovio/index.html`)** : remplacer `bindMeasureClicks` sur `<g class="measure">` (qui ignorait les taps sur les zones vides/blanches entre portées et notes faute de remplissage SVG) par un gestionnaire tactile délégué sur `#score-root` testant le rectangle complet de chaque mesure dans `pageGeomCache[pageNum].measures` (avec repli sur la mesure la plus proche du système tapé)
- [x] **Tap-to-Seek actif en pause (`ScoreReaderViewModel.kt`, `VerovioViewportEngine.kt`, `VerovioScoreHostView.kt`)** : introduire `syncCursorToTime(timeMs, autoScroll = false)` appelé depuis `onMeasureTapped()` afin de déplacer immédiatement le curseur visuel, le surlignage de mesure et `currentMeasureIndex` même en `PAUSED` / `READY` / `ENDED` (boucle `withFrameNanos` arrêtée à `0 FPS`), basculer `ENDED → PAUSED` si besoin, et ne plus masquer le curseur lorsqu'on tape la mesure 1 en pause

### 9.3. Sélection Tactile de Boucle par Appui Long + Glisser sur la Partition
- [x] **Automate tactile sans impact sur le scroll (`assets/verovio/index.html`)** : timer `380 ms` sur `touchstart` (1 doigt, hors zone nom d'instrument et hors Verrou anti-touche), annulé immédiatement si déplacement `> 10 px` pour préserver un scroll natif 100 % fluide
- [x] **Drag de boucle 60 fps depuis `pageGeomCache` & auto-scroll de bord maîtrisé** : au déclenchement (`380 ms`), verrouiller la mesure ancre `A`, déclencher le retour haptique (`OstinatiBridge.onHapticTick()`), bloquer temporairement le scroll (`ev.preventDefault()` sur `touchmove` `{ passive: false }`), mettre à jour à 60 fps (`requestAnimationFrame`) l'overlay CSS `#loop-overlay` (`min(A, hovered)..max(A, hovered)`) uniquement depuis `pageGeomCache` en RAM (zéro `getBoundingClientRect()`, zéro appel Verovio, zéro spam JNI) et afficher un badge flottant `M.A → M.B`. **Garde-fou auto-scroll** (éviter tout défilement incontrôlé vers le bas) : zone de bord étroite (`≤ 10 %` / `~56 px` haut/bas), déclenchement après maintien de `180 ms`, vitesse progressive douce plafonnée (`2..7 px/frame`, soit `~120–400 px/s` max), et arrêt instantané dès que le doigt sort de la zone ou se relève
- [x] **Activation directe au relâchement (`touchend`)** : valider immédiatement la boucle `[start..end]` via `OstinatiBridge.onLoopRangeSelected(start, end)` → `setLoopMeasures(start, end)` côté Kotlin dans **tous** les cas — si le doigt a glissé, toute la plage `min(A, hovered)..max(A, hovered)` est englobée ; si relâché sans glisser, la mesure unique `[A..A]` est activée directement (pas d'étape intermédiaire en attente d'un 2e tap)

### 9.4. Ergonomie Pupitre : Zoom en Modale Dissimulée, Centrage Vertical, Noms d'Instruments & Bouton Play/Pause Plein Écran
- [x] **Zoom déplacé en modale `ScoreDisplaySheet` (`ScoreReaderScreen.kt`)** : retirer `CompactZoomPill` flottante et ajouter un bouton discret `Affichage` dans la barre haute `48.dp` ouvrant une modale compacte regroupant Zoom (`60 %..180 %`, boutons `− / 100 % / +` + slider appliqué au relâchement `onValueChangeFinished` pour éviter les relayouts en rafale) avec affichage de `ScoreEngravingOverlay` pendant le recalcul, et le sélecteur d'affichage des noms d'instruments
- [x] **Centrage vertical adaptatif des systèmes (`assets/verovio/index.html`)** : remplacer `y - window.innerHeight * 0.22` par `(y + h / 2) - viewportH * 0.48` lorsque `h < viewportH * 0.88`, sinon caler proprement le haut du système à `y - 16 px`
- [x] **Masquage des noms d'instruments en tête de ligne** : ajouter `StaffLabelsMode` (`ALL_SYSTEMS`, `FIRST_SYSTEM_ONLY`, `HIDDEN`) — **réglage global par défaut dans `SettingsScreen` (`OstinatiPreferences`) + surcharge par partition mémorisée dans `PracticePreset`** (modifiable depuis `ScoreDisplaySheet`), appliqué dans `MusicXmlPartFilter.kt` en retirant/vidant `<part-abbreviation>` (`FIRST_SYSTEM_ONLY`) ou `<part-name>` + `<part-abbreviation>` (`HIDDEN`) dans `displayMusicXml` (sans altérer le MIDI) pour gagner de la largeur utile
- [x] **Appui long sur un nom d'instrument → `TrackQuickMixerSheet` (`assets/verovio/index.html`, `ScoreReaderScreen.kt`)** : détecter l'appui long (`380 ms`) sur `g.label`, `g.labelAbbr` ou la marge gauche/clé de la 1re mesure d'un système, résoudre la portée visible par proximité verticale `Y` avec `<g class="staff">` → `OstinatiBridge.onTrackHeaderLongPressed(visibleStaffIndex)` → mapper vers `trackIndex` et ouvrir une modale rapide (Focus, Solo, Mute, Afficher seul, Masquer cette piste, fader volume + raccourci Mixer complet)
- [x] **Play / Pause flottant en plein écran (`ScoreReaderScreen.kt`)** : pupitre ultra-épuré — **uniquement** le bouton flottant circulaire discret Play / Pause / Replay en bas au centre (`Alignment.BottomCenter`, `navigationBarsPadding().padding(bottom = 16.dp)`, même style semi-translucide que `FullscreenExit`) + le bouton Quitter (`FullscreenExit`) en haut à droite (aucun autre bouton flottant)

### 9.5. Couleur d'Accent / Highlight Personnalisable (Color Picker Modal + Reset Limetine 1 Clic)
- [x] **Préférence & thème dynamique (`OstinatiPreferences.kt`, `OstinatiTheme.kt`)** : persister `accentColorArgb: Int = 0xFFB4E619.toInt()`, exposer `LocalOstinatiAccent` / `OstinatiTheme.accent`, `onAccent` (luminance WCAG auto `Obsidian` vs `White`) et `accentTextOnLight` (contraste WCAG AA sur `#F6F7F4`), et migrer les usages hardcodés de `OstinatiColors.Limetine` dans `ui/` et `MainActivity.kt` vers le thème dynamique
- [x] **Propagation instantanée dans Verovio (`assets/verovio/index.html`, `VerovioScoreHostView.kt`)** : propager `accentArgb` via `ScoreDisplayOptions` → `OstinatiVerovio.setAccentColor(hex, r, g, b)` pour recolorer instantanément curseur, surlignage mesure et boîtes de boucle en CSS **sans re-gravure Verovio**
- [x] **Modale `AccentColorPickerDialog` (`SettingsScreen.kt`)** : 100 % Compose Canvas pur (zéro dépendance tierce) avec presets rapides, onglets **Teinte/Saturation (HSV)**, **RGB (3 sliders)** et **Hex (`#RRGGBB`)**, aperçu live (boutons + curseur Papier/Nuit) et bouton 1 clic **« Réinitialiser Limetine »**

### 9.6. Correction du Champ « Nom du Musicien » (et Nom de Salon Nearby)
- [x] **Édition fluide sans reset intempestif (`SettingsScreen.kt`, `NearbyLobbyScreen.kt`, `OstinatiPreferences.kt`)** : supprimer la réinitialisation de l'état local via `remember(settings.displayName)` (et `roomNameText`) pendant la saisie, sauvegarder la chaîne telle quelle (ou au blur / IME Done) et n'utiliser `"Musicien"` qu'en `placeholder` et comme fallback de lecture / diffusion Nearby si vide

### 9.7. Édition des Métadonnées & Statistiques de Lecture (`Room v3 → v4`)
- [x] **Migration Room explicite `v3 → v4` (`AppDatabase.kt`, `ScoreEntity.kt`, schéma `4.json`)** : ajouter `play_count: Int = 0`, `total_practice_sec: Long = 0L` et `last_played_at: Long = 0L` via `MIGRATION_3_4`
- [x] **Édition des métadonnées (`ScoreDao.kt`, `LibraryRepository.kt`, `LibraryViewModel.kt`, `EditScoreMetadataDialog`)** : permettre de modifier **Titre**, **Compositeur / Arrangeur**, **Groupe / Tag** (puces existantes) et **Instruments / Sous-titre** depuis le menu `⋮` de `LibraryScreen` et depuis le lecteur, avec synchronisation immédiate du titre dans `ScoreReaderScreen` et conservation dans l'export `.ostinati`
- [x] **Suivi fiable des statistiques (`ScoreReaderViewModel.kt`, `ScoreDao.kt`, `LibraryScreen.kt`)** : incrémenter `play_count` (`+1`) dès ≥ 10 s de lecture effective ou fin de morceau court (une fois par session / rewind), cumuler les secondes réellement jouées (`PlaybackStatus.PLAYING`) avec flush sur `pause` / `stop` / `ENDED` / `closeReader` / `onCleared`, afficher un badge discret `tnum` (ex. `▶ 10× • 42 min`) sur les cartes, exposer un tri compact dans `LibraryScreen` (*Récents* / *Plus travaillés* / *Titre A→Z*, conservé dans l'état / préférences) et l'action « Réinitialiser les stats » (avec confirmation)

### 9.8. Bibliothèque & Sécurité UI : Confirmations Destructives, Mémoire de Scroll & Compteur Filtré
- [x] **Composant `DestructiveConfirmDialog` (`ui/components/OstinatiDialogs.kt`)** : protéger toutes les actions destructives immédiates : suppression d'une partition individuelle (`LibraryScreen.kt`), suppression d'une Setlist (`PlaylistsScreen.kt`), suppression d'une SoundFont `.sf2` (`SettingsScreen.kt` & `MixerSheet.kt`), retrait d'un ami de confiance (`NearbyLobbyScreen.kt`), suppression d'une boucle nommée (`LoopBarOverlay.kt`) et réinitialisation de stats
- [x] **Persistance de l'historique de scroll (`MainActivity.kt`, `LibraryScreen.kt`, `PlaylistsScreen.kt`)** : hisser `rememberLazyListState()` pour `LibraryScreen` et `PlaylistsScreen` (ainsi que `searchExpanded`) au-dessus du branchement `if (showReader)` afin de conserver la position exacte au retour d'une partition ou d'un onglet
- [x] **Compteur dynamique des partitions filtrées (`LibraryScreen.kt`)** : afficher `filtered / total` (ex. `12 / 150 partitions` en `tnum`, nombre filtré mis en avant avec la couleur accent) dès qu'un filtre recherche / groupe / favoris est actif

### 9.9. Mise à Jour des Liens Réseaux Sociaux (`InfoScreen.kt`)
- [x] Mettre à jour les URLs : YouTube (`https://www.youtube.com/@crockforge`), Instagram (`https://www.instagram.com/crockforge/`), Facebook (`https://www.facebook.com/crockforge`)
- [x] Retirer X / Twitter (`URL_X` et `ic_social_x.xml` si inutilisé)
- [x] Ajouter **TikTok** (`https://www.tiktok.com/@crockforge`, `ic_social_tiktok.xml`) et **Spotify** (`https://open.spotify.com/user/crockstylie`, `ic_social_spotify.xml`) avec une mise en page adaptative propre (`FlowRow` centré ou `Row` compacte)

### 9.10. Finition, i18n (5 langues), Tests JVM, Build Release R8 & Assets Play Store (`1.3.0`)
- [x] Traduire toutes les nouvelles chaînes dans les 5 langues (`values/`, `values-fr/`, `values-de/`, `values-es/`, `values-pt/`)
- [x] Ajouter les tests unitaires JVM dédiés (`MusicXmlPartFilter` modes `StaffLabelsMode`, migration Room `MIGRATION_3_4` / `ScoreDao` stats & métadonnées, calcul contraste WCAG `onAccent` / `accentTextOnLight`, logique d'incrément stats ≥ 10 s, non-régression `PracticePresetCodec`)
- [ ] Valider sur appareil physique (grand conducteur 23 pistes + partition simple) : changement rapide de partitions sans artefact, zoom en modale + rotation sans freeze, tap-to-seek partout & en pause, boucle par appui long + glisser 60 fps, centrage vertical & masquage noms d'instruments, appui long nom d'instrument → mixeur rapide, plein écran Play/Pause, couleur accent custom + reset Limetine, confirmations destructives, scroll conservé, compteur `X / Y`, nom du musicien et liens `InfoScreen`
- [x] Mettre à jour `docs/ARCHITECTURE.md`, `docs/DECISIONS.md` (ADR-022+), `docs/UI_UX_SPEC.md`, `CHANGELOG.md`, `ReleaseNotesCatalog.kt`, monter en version **`1.3.0` (`versionCode = 4`)**, exécuter `./gradlew :app:generatePlayStoreAssets`, `:app:testDebugUnitTest`, `:app:assembleRelease` et `:app:bundleRelease` (R8 global + vérification ELF 16 Ko)

---

## Lot 10 (v1.4.0) : Retours Terrain — Alignement Pistes/Audio/UTF-8, Liaisons & Ornements/Staccato, Multi-Focus & Multi-Solo, Percussions, Saisie Prédictive & Finitions UX/UI

### 10.1. Alignement Strict Pistes Partition ↔ SVG ↔ Audio MIDI & Préservation UTF-8 (`LabrouettemalienneV2.1.mscz`)
> *Cause racine diagnostiquée sur `LabrouettemalienneV2.1.mscz` (22 pistes dont 3 vides/tacet : `Saxophone Soprano 3`, `Caisse claire`, `Grosses caisses`) : Verovio `6.5.0` émet bien 22 `MTrk` (plus `MTrk 0` tempo) mais remplace les accents UTF-8 par `?` (`Fl?te 1`, `M?lodica`), `smf_track_parser.h` écartait les `MTrk` sans notes (22 → 19) et filtrait les octets `> 0x7E`, et le fallback de `MixerGainCalculator.resolveMixerTracks` tronquait `tracks` à 19 (appui long HS sur les 3 dernières portées), décalait `partId` de +1 (Banjo → Mélodica, Trompette → Sax Baryton) et écrasait les noms UTF-8 propres.*
- [ ] **Conservation des pistes instrument vides & UTF-8 côté C++ (`app/src/main/cpp/smf_track_parser.h`)** : en SMF Type 1 (`numTracks > 1`), conserver toute piste `MTrk t >= 1` portant des notes **OU** un `TRACK_NAME` (`0x03`) **OU** un `PROGRAM_CHANGE` (`0xC0`) (n'ignorer que `MTrk 0` conducteur/tempo pur), et préserver les séquences UTF-8 valides dans `rawTrackNames` au lieu de filtrer `ch <= 0x7E`
- [ ] **Source de vérité visuelle immuable & mapping audio explicite (`ScoreDocument.kt`, `MixerGainCalculator.kt`, `ScoreReaderViewModel.kt`)** : garder `ScoreDocument.tracks` (expansé par `staffCount`) comme référentiel canonique immuable pour le nombre de pistes, les `partId` et les noms UTF-8 (ne jamais rétrécir la liste ni écraser un nom canonique non vide par `audio.midiTrackName`) ; introduire un `audioTrackIndex: Int?` explicite (`null` si piste sans flux MIDI) consommé par `pushMixerToAudio` afin d'éliminer définitivement tout décalage entre partition, appui long, modale rapide et mixeur
- [ ] **Fiabilisation appui long WebView & télémétrie (`assets/verovio/index.html`, `VerovioScoreHostView.kt`)** : vérifier le mapping de `findVisibleStaffIndexAtPoint` sur grands conducteurs et vues filtrées, et ajouter un log de contrôle `OstinatiTrackSyncDiag` (`docTrackCount`, `svgStaffCount`, `audioTrackCount`)

### 10.2. Fiabilisation des Liaisons (`Tie`) & `<location>` MuseScore — Fin des Liaisons Croisées & Notes « Squizzées » (`Le_triomphe_du_colosse.mscz`)
> *Cause racine diagnostiquée sur `Le_triomphe_du_colosse.mscz` (`Staff 7/8` Trompettes, M21–M32) : le `.mscx` contient des `<Spanner type="Tie">` non contigus hérités de MuseScore (sauts `3/16`, `1/4`, `2` mesures, jusqu'à `22` mesures par-dessus d'autres hauteurs). `MuseScoreParser.kt` posait aveuglément `tieStart`/`tieStop`, provoquant des liaisons croisées dans Verovio et la suppression auditive (`NOTE_ON` supprimé sur `<tie type="stop"/>` non contigu) de notes syncopées.*
- [ ] **Validation de contiguïté & `sanitizeTies()` (`MuseScoreParser.kt`)** : contrôler `<Spanner type="Tie"><next>/<prev><location>` et appliquer une passe post-parsing par partie et par voix sur toute la partition : une liaison `tieStart` sur une hauteur `p` à `(t, dur)` n'est conservée que si l'événement **immédiatement contigu** dans la même voix à `t + dur` est un `NoteGroup` (jamais un silence) contenant exactement la même hauteur `p` avec `tieStop = true` ; nettoyer tout `tieStart`/`tieStop` orphelin ou non adjacent (syntaxes MS2/MS3/MS4) avec `ImportWarning` non bloquant
- [ ] **Audit `<location>` négatif/positif (`MuseScoreParser.kt`)** : vérifier les 11 séquences `<location>` négatif + `<StaffText>`/`<Dynamic>` + `<location>` positif précédant un `<Chord>`/`<Rest>` dans `Le_triomphe_du_colosse.mscz` afin de garantir zéro décalage rythmique et zéro `<forward>` parasite
- [ ] **Invalidation automatique du cache MusicXML (`ScoreFileStorage.kt`)** : passer `CACHE_PREFIX` de `"cache_v4_"` à `"cache_v5_"` pour re-parser proprement les `.mscz` déjà présents en bibliothèque

### 10.3. Restitution Musicale des Ornements de Cornemuse (`Grace Notes`) & Notes Piquées (`Staccato` / Articulations) (`Kas ha barh.mscz` & `Le_triomphe_du_colosse.mscz`)
> *Causes racines vérifiées sur Verovio `6.5.0` WASM : (1) sur `<grace/>` sans `slash` (les 45 `<grace32/>` de `Kas ha barh.mscz`), Verovio `renderToMIDI()` joue une appoggiature sur le temps volant 50 % de la note principale au lieu d'une mini-note brève juste avant le temps ; (2) Verovio `renderToMIDI()` ignore totalement `<articulations>` (`staccato`, `staccatissimo`, `accent`, `strong-accent`, `tenuto`), jouant toutes les notes à 100 % de durée et vélocité fixe `90`.*
- [ ] **Typage fidèle des ornements & articulations (`ScoreDocument.kt`, `MuseScoreParser.kt`, `MusicXmlParser.kt`, `MusicXmlSerializer.kt`)** : distinguer dans `GraceType` les appoggiatures appuyées (`APPOGGIATURA`) des ornements brefs avant le temps (`ACCIACCATURA`, `GRACE_SHORT` pour `<grace32/>`/`<grace16/>`/`<grace8/>` et `<Events><Event><len>0</len>`) en conservant la gravure visuelle authentique dans le SVG (32nd sans barre oblique pour la cornemuse), et vérifier l'extraction/sérialisation de toutes les articulations (`staccato`, `staccatissimo`, `accent`, `strong-accent`, `tenuto`) en `.mscz` et `.musicxml`
- [ ] **Post-processeur MIDI d'expression pur Kotlin (`domain/playback/MidiExpressionProcessor.kt`, `ScoreReaderViewModel.kt`, `VerovioViewportEngine.kt`, `OstinatiPreferences.kt`, `SettingsScreen.kt`)** : post-traiter en Kotlin pur (100 % testable JVM) le flux SMF retourné par Verovio avant `audioEngine.loadMidi(...)`, **sans déplacer les `NOTE_ON` des notes principales ni la durée totale** (synchro `timemap`/curseur bit-exacte préservée) :
  - **Notes piquées & articulations (actif par défaut + réglage ON/OFF)** : raccourcir le `NOTE_OFF` (`staccato` → gate `~50 %` borné `40..180 ms`, `staccatissimo` → gate `~30 %` borné `30..110 ms`, `strong-accent`/marcato → gate `~75 %` + vélocité `+28`, `accent` → vélocité `+20`, `tenuto` → gate `~98 %`), avec une bascule dédiée dans `SettingsScreen` / `OstinatiPreferences` (ON par défaut) permettant de repasser en lecture métronomique neutre si souhaité
  - **Ornements de cornemuse & petites notes brèves (timing quasi fixe ~30 ms)** : réaliser les `grace32`/`grace16`/`acciaccatura` (profil `bagpipe` / `grace32`, y compris groupes consécutifs type doublé/grip) en attaques brèves quasi fixes (`~30 ms` par petite note, compensées face au tempo de travail pour rester naturelles même ralenti à `50–70 %`) calées immédiatement **avant** la note du thème (gestion propre du cas bord mesure 1 tick 0 sans retarder le temps suivant), en maintenant la note principale pile sur le temps

### 10.4. Détection & Icônes Complètes des Percussions (`Rokatanc.mscz`)
> *Cause racine diagnostiquée sur `Rokatanc.mscz` : `Low Roto-toms` et `High Roto-toms` sont encodés en `<StaffType group="pitched">`, `<instrumentId>drum.rototom</instrumentId>` et GM `program = 117` (Melodic Tom). `ScoreTrackInfo.resolveIconRes()` ne testait ni les programmes GM percussions (`8..15`, `47`, `108`, `112..119`), ni `<instrumentId>`, ni le vocabulaire des percussions accordées/ethniques.*
- [ ] **Identifiant organologique (`ScoreDocument.kt`, `MuseScoreParser.kt`, `MusicXmlParser.kt`)** : ajouter un champ optionnel `instrumentSoundId: String = ""` sur `ScoreTrackInfo` (alimenté depuis MuseScore `<instrumentId>` et MusicXML `<instrument-sound>`)
- [ ] **Résolution exhaustive des icônes percussions (`ui/components/InstrumentIconHelper.kt`)** : étendre `ScoreTrackInfo.resolveIconRes()` et `String.resolveInstrumentIconRes()` pour détecter toutes les percussions (non-accordées, claviers/maillets et percussions du monde) via `isPercussion`, préfixes `instrumentSoundId` (`drum.*`, `pitched-percussion.*`, `metal.*`, `wood.*`, `rattle.*`), programmes GM percussions (`8..15`, `47`, `108`, `112..119`) et mots-clés multilingues étendus (`roto-tom`, `tom`, `bongo`, `conga`, `djembé`, `cajón`, `surdo`, `taiko`, `bodhrán`, `darbouka`, `marimba`, `xylo`, `vibra`, `glockenspiel`, `carillon`, `cloche`, `bell`, `gong`, `tam-tam`, `triangle`, `shaker`, `maracas`, `claves`, `cowbell`, `woodblock`, `castagnet`, `güiro`, `agogô`, `tabla`, `celesta`, `steel drum`)

### 10.5. Mixer Acoustique Multi-Focus & Multi-Solo Non Destructif (« Mute tout sauf N instruments »)
> *Cause racine diagnostiquée (`MixerGainCalculator.kt`, `ScoreReaderViewModel.kt`) : `FocusModeState.Focus` et `Solo` n'acceptaient qu'un seul `trackIndex`, et `onTrackSoloToggled` mutait/démutait mécaniquement `TrackMixerState.muted` (détruisant les mutes manuels au « démute auto » et bloquant l'écoute simultanée de 2+ instruments).*
- [ ] **Modèle multi-pistes pur Kotlin (`MixerGainCalculator.kt`, `PracticePreset.kt`)** :
  - Faire évoluer `FocusModeState` vers `Focus(trackIndices: Set<Int>, duckDb: Float)` et `Solo(trackIndices: Set<Int>)`
  - **Multi-Focus additif** : taper `Focus` sur une piste l'ajoute/la retire de l'ensemble ; les $K$ pistes focalisées restent au premier plan en conservant leur fader utilisateur relatif (`1.0f` si fader à 0) et les $N$ pistes de fond actives restantes reçoivent la compensation $1/\sqrt{\max(1, N)}$ (`ADR-004`)
  - **Multi-Solo additif & orthogonal au Mute (standard DAW / MuseScore)** : supprimer le mute mécanique et le démute auto destructif — `Solo` n'écrase jamais `TrackMixerState.muted` ; activer `S` sur 2, 3 ou $K$ pistes permet d'isoler exactement ces $K$ instruments en $K$ taps, et désactiver tous les `S` restaure exactement les mutes manuels précédents
  - Sérialiser `focusTrackIndices: List<Int>` dans `PracticePresetCodec` en restant 100 % rétro-compatible avec l'ancien champ `focusTrackIndex: Int?`
- [ ] **UI & synchronisation visibilité (`ScoreReaderViewModel.kt`, `MixerSheet.kt`, `TrackQuickMixerSheet.kt`)** :
  - Synchroniser `autoHideOtherTracksOnFocus` sur l'ensemble multi-pistes actif (afficher toutes les voix du set Focus/Solo)
  - Ajouter dans l'en-tête de `MixerSheet` une puce récapitulative effaçable en 1 tap (`Focus (K) ×` / `Solo (K) ×`) ainsi que des actions globales compactes **`Tout muter` / `Tout démuter`**
  - Mettre à jour `TrackQuickMixerSheet` pour basculer l'appartenance au Multi-Focus / Multi-Solo sans annuler les autres pistes

### 10.6. Import Fichier / Dossier Unitaire : Pas d'Ouverture Auto & Proposition Groupe / Setlist
> *Cause racine diagnostiquée (`MainActivity.kt`, `LibraryViewModel.kt`) : `prepareBatchSources` court-circuitait `BatchImportOptionsDialog` dès que `sources.size == 1 && !zip` et appelait `importFileBytes(..., openAfterImport = true)`, ouvrant la partition directement sans proposer groupe ni setlist.*
- [ ] **Options systématiques & zéro ouverture automatique à l'import Bibliothèque (`MainActivity.kt`, `LibraryViewModel.kt`)** : supprimer le court-circuit 1 fichier dans `prepareBatchSources` afin d'ouvrir `BatchImportOptionsDialog` pour **tout** import depuis la Bibliothèque (dossier comme sélection de fichier unique ou multiple, avec libellé singulier/pluriel propre), et ne **jamais** ouvrir automatiquement la partition après import depuis la Bibliothèque (rester sur `LibraryScreen` avec rapport/confirmation ; conserver l'ouverture directe uniquement pour un `Intent.ACTION_VIEW` externe « Ouvrir avec Ostinati »)
- [ ] **Choix Setlist existante ou nouvelle (`BatchImportDialogs.kt`, `BatchImportModels.kt`, `LibraryViewModel.kt`)** : permettre dans `BatchImportOptionsDialog` soit d'**ajouter à une Setlist existante**, soit de **créer une nouvelle Setlist** (pré-remplie avec le nom du dossier si import dossier), en plus du choix de groupe prédictif

### 10.7. Saisie Prédictive des Groupes Existants & Finitions UX/UI Générales
- [ ] **Composant unifié `GroupTagAutocompleteField` (`ui/components/GroupTagAutocompleteField.kt`)** :
  - Saisie prédictive en temps réel sur les groupes existants (filtrage insensible à la casse et aux accents, priorité préfixe puis sous-chaîne, suggestions cliquables instantanées + puces rapides + bouton effacer `×` + action explicite « Créer « … » » + `ImeAction.Done`)
  - Déployer ce composant dans **toutes** les saisies de groupe : « Modifier le groupe » (`editingGroupScore`), `showBatchGroupDialog` et `showBatchSetlistDialog` (`LibraryScreen.kt`), `EditScoreMetadataDialog` (`OstinatiDialogs.kt`), `BatchImportOptionsDialog` (`BatchImportDialogs.kt`) et `CreatePlaylistDialog` (`PlaylistsScreen.kt`)
- [ ] **Finitions UX/UI & cohérence Design System Material 3** :
  - Achever la migration des usages résiduels de `OstinatiColors.Limetine` hardcodé dans `ui/` (`LibraryScreen`, `PlaylistsScreen`, `BatchImportDialogs`, `MixerSheet`, `TransposeSheet`, `MetronomeScreen`, `NearbyLobbyScreen`, `ShareScreen`, `SettingsScreen`, `ScoreReaderScreen`, `ScoreEngravingOverlay`, `InfoScreen`) vers `OstinatiTheme.accent` / `OstinatiTheme.onAccent` / `OstinatiTheme.accentTextOnLight` (couleur d'accent personnalisée et contraste Clair WCAG AA homogènes partout)
  - Remplacer le `showBatchDeleteConfirm` brut de `LibraryScreen.kt` par `DestructiveConfirmDialog`
  - Harmoniser formulaires & modales : `verticalScroll` anti-troncature clavier ouvert, `KeyboardOptions` (`Sentences`/`Words`) + `ImeAction`, boutons effacer `×`, chiffres tabulaires `tnum` généralisés (`TrackQuickMixerSheet`, `AddScoreToSetlistDialog`, badges boucle), et suppression des dernières chaînes non localisées (`"hidden"`, `"Loop ..."`, `"Réglages piste"`, `"Track X"`, statuts `LibraryViewModel`)
  - Moderniser `TrackQuickMixerSheet` (tokens d'accent Ostinati, affichage dB effectif + état Multi-Focus/Multi-Solo)

### 10.8. Validation Terrain (`test_sample_scores/`), i18n (5 langues), Tests JVM, Build Release R8 & Assets Play Store (`1.4.0`)
- [ ] Traduire toutes les nouvelles chaînes dans les 5 langues (`values/`, `values-fr/`, `values-de/`, `values-es/`, `values-pt/`)
- [ ] Ajouter les tests unitaires JVM dédiés :
  - `MuseScoreParser` : `sanitizeTies()` (liaisons non contiguës/croisées nettoyées sans perte de notes, liaisons valides conservées), `<location>` négatif/positif, `<grace32/>` cornemuse, `<instrumentId>` percussions
  - `MidiExpressionProcessorTest` : raccourcissement `staccato`/`staccatissimo`, vélocité `accent`/`marcato`, réalisation avant-temps `grace32`/`acciaccatura` (y compris mesure 1 tick 0) avec préservation bit-exacte des `NOTE_ON` principaux
  - `MixerGainCalculatorTest` : alignement partition ↔ audio avec pistes muettes + conservation UTF-8, Multi-Focus ($K$ pistes + compensation $1/\sqrt{N}$), Multi-Solo additif non destructif et rétro-compatibilité `PracticePresetCodec`
  - `InstrumentIconHelperTest` : roto-toms / GM `117` / percussions accordées & du monde → `ic_inst_percussion`
  - `GroupTagFilterTest` : filtrage prédictif insensible à la casse et aux accents
  - Tests locaux conditionnels (`Assume.assumeTrue`) sur les 4 fichiers `test_sample_scores/*.mscz` (restent exclus par `.gitignore` et non redistribués)
- [ ] Valider dans l'AVD / appareil physique (et Logcat `OstinatiTrackSyncDiag` / `OstinatiAudioDiag`) sur les 4 partitions `test_sample_scores/` :
  - `LabrouettemalienneV2.1.mscz` : 22 pistes alignées 1:1 (Trompette 2 affiche bien Trompette 2, Banjo → Banjo, appui long actif sur Mélodica / Caisse claire / Grosses caisses, accents `Flûte`/`Mélodica`/`Ténor`/`Si♭` intacts)
  - `Le_triomphe_du_colosse.mscz` : zéro liaison croisée sur les doubles croches syncopées de trompette, aucune note squizzée, notes piquées clairement audibles
  - `Kas ha barh.mscz` : petites notes 32nd de cornemuse gravées fidèlement et jouées brièvement juste avant la note du thème
  - `Rokatanc.mscz` : `Low Roto-toms` et `High Roto-toms` affichent bien l'icône de percussions
  - Multi-Focus (2+ pistes) & Multi-Solo (mute tout sauf 2+ pistes sans démute auto), import dossier 1 fichier (groupe + setlist), saisie prédictive des groupes et finitions UX/UI
- [ ] Mettre à jour `docs/ARCHITECTURE.md`, `docs/DECISIONS.md` (`ADR-022+`), `docs/UI_UX_SPEC.md`, `CHANGELOG.md`, `ReleaseNotesCatalog.kt`, monter en version **`1.4.0` (`versionCode = 5`)**, exécuter `./gradlew :app:generatePlayStoreAssets`, `:app:testDebugUnitTest`, `:app:assembleRelease` et `:app:bundleRelease` (R8 global + vérification ELF 16 Ko)

---

## Annexes — Évolutions Post-V1 (Ne pas implémenter en V1)

### V2 — Annotations Pupitre & Édition Légère
- [ ] Couche d'annotations pupitre (doigtés, respirations, coups d'archet, surlignages) sauvegardée dans `.ostinati`
- [ ] Éditeur léger de partitions directement sur `ScoreDocument` (correction de notes, ajout de mesures, export `.musicxml`)

### V3 — Générateur de Partition à l'Écoute (100 % Offline)
- [ ] Transcription monophonique offline via DSP Kotlin pur (détection pitch YIN/pYIN + onsets + quantification rythmique → `ScoreDocument`)
- [ ] Transcription polyphonique offline via modèle open source embarqué TFLite / ONNX Runtime (ex. *Basic Pitch*)
