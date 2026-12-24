# 📋 Changelog — Ostinati

Toutes les modifications notables apportées à ce projet sont documentées dans ce fichier.
Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/).

---

## [1.4.0] - Lot 10 (Alignement Pistes/UTF-8, Liaisons & Expression MIDI, Multi-Focus/Multi-Solo DAW, Percussions, Import Unifié & Finitions UX/UI)
- **Alignement strict pistes ↔ SVG ↔ audio & UTF-8 (10.1)** : `smf_track_parser.h` conserve les `MTrk t >= 1` sans notes (portant un nom ou `PROGRAM_CHANGE`) et les séquences UTF-8 valides ; `ScoreDocument.tracks` reste la source de vérité immuable avec `audioTrackIndex: Int?` explicite et remapping dans `pushMixerToAudio` (+ télémétrie `OstinatiTrackSyncDiag`).
- **Fiabilisation des liaisons MuseScore & cache v5 (10.2)** : nouvelle passe `MuseScoreParser.sanitizeTies()` par partie et par voix supprimant uniquement les `tieStart`/`tieStop` non contigus ou orphelins (liaisons enharmoniques MIDI identiques préservées, zéro note perdue) et invalidation cache `cache_v5_`.
- **Expression MIDI pur Kotlin (10.3)** : nouveau `MidiExpressionProcessor` conservant strictement les `NOTE_ON` des notes principales et la durée totale (`timemap` bit-exacte) : `staccato`, `staccatissimo`, `accent`, `strong-accent`, `tenuto` (actif par défaut, bascule ON/OFF dans `SettingsScreen`) et ornements brefs de cornemuse (`grace32`/`grace16`/`acciaccatura`) calés avant le temps à `~30 ms` compensés face au tempo.
- **Détection & icônes complètes des percussions (10.4)** : ajout de `instrumentSoundId` (`<instrumentId>` / `<instrument-sound>`) et extension d'`InstrumentIconHelper` (`drum.*`, `pitched-percussion.*`, GM `8..15`, `47`, `108`, `112..119`, roto-toms, marimba, etc.).
- **Multi-Focus & Multi-Solo DAW (10.5)** : `FocusModeState` évolue vers `Set<Int>` additif (faders relatifs conservés, fond compensé $1/\sqrt{N}$, Multi-Solo orthogonal au Mute), rétro-compatibilité `PracticePresetCodec` (`focusTrackIndices` + legacy `focusTrackIndex`), puce effaçable `Focus (K) ×` / `Solo (K) ×` et boutons `Tout muter / Tout démuter`.
- **Import unifié Bibliothèque (10.6)** : suppression du court-circuit 1 fichier et de l'ouverture auto depuis la Bibliothèque (`Intent.ACTION_VIEW` externe inchangé) ; `BatchImportOptionsDialog` propose systématiquement le groupe prédictif et le choix Setlist existante ou nouvelle.
- **Saisie prédictive & finitions UX/UI (10.7)** : nouveau `GroupTagAutocompleteField` déployé dans toutes les modales de groupe, migration `OstinatiColors.Limetine` dans `MixerSheet`/`TrackQuickMixerSheet`/`BatchImportDialogs`/`PlaylistsScreen`, `DestructiveConfirmDialog` pour la suppression par lot et modernisation de `TrackQuickMixerSheet`.
- **Version `1.4.0` (`versionCode = 5`)** : traductions 5 langues, `Lot10FeaturesTest` + `MidiExpressionProcessorTest` (129/129 tests verts incluant tests conditionnels locaux `test_sample_scores/`), assets Play Store régénérés et build Release R8 global aligné 16 Ko.

---

## [1.3.0] - Lot 9 Clôturé (Fiabilité Verovio/Grands Conducteurs, Tactile, Accent Personnalisable, Métadonnées/Stats & Ergonomie Pupitre)
- **Fiabilité changement de partition & perf zoom/rotation (9.1)** : annulation `openScoreJob`, `resetForLoading()`, appel atomique `renderMusicXml(..., gen, displayB64)` anti-courses, `toolkit.redoLayout({ resetCache: false })`, cache `measurePageMap` (`O(M)`), rendu différé `N+1` et debounce `resize` à `260 ms` avec `ScoreEngravingOverlay`.
- **Tap-to-Seek complet & actif en pause (9.2)** : hit-test géométrique délégué sur `#score-root` (y compris zones blanches) et `syncCursorToTime(timeMs, autoScroll = false)` actif en pause / `READY` / `ENDED`.
- **Boucle tactile appui long + glisser 60 fps (9.3)** : timer `380 ms` (annulé si `> 10 px`), overlay `#loop-overlay` mis à jour depuis `pageGeomCache` en RAM, badge flottant `M.A → M.B`, auto-scroll de bord strict (`≤ 10 %` / `~56 px`, dwell `180 ms`, vitesse plafonnée `2..7 px/frame`) et activation directe au relâchement (`[A..A]` si sans glisser).
- **Ergonomie pupitre (9.4)** : retrait de `CompactZoomPill` au profit de `ScoreDisplaySheet` (slider appliqué sur `onValueChangeFinished`), centrage vertical adaptatif des systèmes, `StaffLabelsMode` (`ALL_SYSTEMS` / `FIRST_SYSTEM_ONLY` / `HIDDEN`, global + surcharge partition), appui long sur nom d'instrument → `TrackQuickMixerSheet`, et mode plein écran ultra-épuré (Play/Pause/Replay flottant en bas au centre + Quitter en haut à droite).
- **Couleur d'accent personnalisable (9.5)** : `accentColorArgb` DataStore, `AccentContrast` WCAG pur Kotlin (`OstinatiTheme.accent` / `onAccent` / `accentTextOnLight`), CSS dynamique `OstinatiVerovio.setAccentColor(...)` sans re-gravure, et `AccentColorPickerDialog` Compose Canvas pur avec reset Limetine 1 clic.
- **Formulaires fluides (9.6)** : correction du reset intempestif de « Nom du musicien » (`SettingsScreen`) et « Nom du salon » (`NearbyLobbyScreen`).
- **Migration Room v3 → v4, métadonnées & stats (9.7)** : `MIGRATION_3_4` (`play_count`, `total_practice_sec`, `last_played_at`), `EditScoreMetadataDialog`, `PracticeStatsTracker` (règle `≥ 10 s` ou fin de morceau court), badge `tnum`, tri compact (*Récents* / *Plus travaillés* / *Titre A→Z*) et reset confirmé.
- **Sécurité UI & confort (9.8)** : `DestructiveConfirmDialog` sur toutes les actions destructives, `LazyListState` & `searchExpanded` hissés au-dessus de `if (showReader)`, compteur dynamique `filtered / total`.
- **Réseaux sociaux (9.9)** : `InfoScreen` mis à jour (`@crockforge`, retrait X/Twitter, ajout TikTok et Spotify ; icônes en 2 lignes 4+3, agrandies et teintées accent).
- **Finitions post-Lot 9 (boucles, mixeur, exemples & Play Store)** : sélection de boucle fiable dans la WebView (sélection native désactivée), cadre uniforme sans fond, bandeau `LoopBarOverlay` avec bouton Supprimer, saut au début de boucle sur Play, curseur monotone sur les silences, 128 instruments GM avec icônes & recherche multilingue (dont guitare), reset complet des réglages d'une partition (métadonnées conservées), sortie plein écran sans flicker, bouton d'import des partitions d'exemple sur bibliothèque vide (retrait d'`Allemande IV.mscz`, ajout de *Belle qui tient ma vie* en CC0) et modale Google Play In-App Update.
- **Version `1.3.0` (`versionCode = 4`)** : traductions 5 langues, tests JVM `Lot9FeaturesTest` (116/116), notes Play Console régénérées et build Release R8 global.

---

## [Unreleased] - Rebranding complet « Ostina » → « Ostinati »
- Renommage intégral en **Ostinati** : `applicationId`/`namespace` `fr.antoinehory.ostinati`, format portable `.ostinati`, bibliothèque native `libostinati_audio.so`, pont JNI, base Room `ostinati.db`, DataStore `ostinati_preferences`, service Nearby `fr.antoinehory.ostinati.nearby.v1`, classes et ressources internes `Ostinati*`.
- Régénération du wordmark vectoriel **Ostinati** dans `ic_splash_logo.xml` depuis `plus_jakarta_sans_bold.ttf` (emblème adaptatif « O » inchangé).
- Régénération des textes, notes de version (`<= 500` car. / locale) et visuels Play Store (`OSTINATI V1.2`, titre allemand `Ostinati — Offline-Notenpult`).

## [1.2.0] - Lot 8 Clôturé (Percussions officielles, Conducteurs 23+ voix, Synchro Bluetooth, Métronome autonome & Ergonomie pupitre)
- **Percussions officielles Verovio (`ADR-020`)** :
  - `DrumKitMapping` (positions `<line>` → `<display-step>/<display-octave>` sur portées 1/3/5 lignes, têtes de notes `x`/`circle-x`/`diamond`/`triangle`/`slash`, table de repli GM `35..81`).
  - `MusicXmlSerializer` émet `<score-instrument>`, `<midi-instrument>` avec `<midi-unpitched>` **1-based**, `<staff-lines>`, `<unpitched>`, `<notehead>`, `<stem>` et omet `<key>` sur les percussions.
  - Correction `MusicXmlParser` : la 10e piste mélodique sans `<midi-channel>` n'est plus jamais classée batterie (`canal 10`).
  - Cache disque invalidé proprement (`cache_v3_`).
- **Grands conducteurs d'harmonie 23+ pistes** :
  - `MuseScoreParser` supporte les anacrouses `<Measure len="a/b">`, `<Rest><duration>a/b</duration>`, `<location><fractions>` (`<forward>`), et les clés octaviées (`G8va`/`G8vb`/`F8vb`).
  - `MusicXmlTransposeNormalizer` normalise les changements `<transpose>` après la mesure 1 et `<sound transpose="..."/>` ignorés par Verovio `6.5.0`.
  - Moteur C++ AAudio : `kMaxVoices = 160`, headroom adaptatif (`-15 dB` ≤ 8 pistes → `-20 dB` > 16 pistes), filtrage `Bank Select` parasites et diagnostic `OstinatiHarmonieDiag`.
- **Synchro audio / affichage & latence Bluetooth A2DP** :
  - Plafond `maxInFlight` relevé à `0.5 s` + offset fin `-250..+250 ms` dans `SettingsScreen` (boutons rapides `0 ms / -120 ms / -180 ms` + latence brute AAudio).
  - Boucle curseur `withFrameNanos` unifiée, ré-association `timemap` en vue filtrée, `cachePageGeometry()` ciblé et pré-rendu asynchrone de la page `N+1`.
- **Boucle A/B `RangeSlider` Limetine, Modale Setlist & Loupe dépliable** :
  - `LoopSheet` utilise un unique `RangeSlider` Material 3 Limetine avec micro-boutons `− / +` haptiques et bouton `Réinitialiser`.
  - `PlaylistsScreen` remplace le `Toast` par une `ModalBottomSheet` (`SetlistDetailSheet`) scrollable avec bouton CTA fixe Limetine et lancement direct au morceau touché.
  - `LibraryScreen` remplace le champ de recherche permanent par un bouton icône Loupe dépliable (`AnimatedVisibility` + `FocusRequester`) et un placeholder 1 ligne dans les 5 langues.
- **Contrôles écouteurs Bluetooth (`MediaSession`) & Métronome autonome** :
  - `OstinatiMediaSessionController` (API 29+ natif) + touches média AVRCP dans `PedalKeyHandler`.
  - Nouvel écran `MetronomeScreen` (horloge `sample-accurate` C++ AAudio, canal virtuel batterie dédié `kMetronomeDrumChannel`, sons GM de la `.sf2` active + clic synthétique par défaut, Tap Tempo, volume dédié, pastilles Accentué/Normal/Muet, `keepScreenOn`).
- **Version `1.2.0` (`versionCode = 3`)** : traductions 5 langues, tests unitaires JVM `Lot8RegressionTest`, assets Play Store régénérés et build Release R8 global.

---

## [1.1.0] - Lot 7 Clôturé (Gravure expressive, Mixer accordéon, Chargement progressif & Icônes d'instruments)
- **Mixer accordéon & visibilité globale (`ADR-019`)** :
  - Contrôles globaux **`Tout afficher` / `Tout masquer`** en 1 tap + retrait du blocage sur la dernière piste visible.
  - Geste **appui long sur l'œil** (« Isoler ma voix — afficher seule ») et tri optionnel *Visibles en tête*.
  - Cartes pistes en **accordéon fluide** (`animateContentSize` + `AnimatedVisibility`) repliées sur 1 ligne compacte (`~48.dp`) quand masquées.
  - État vide non destructif sur `ScoreReaderScreen` lorsque toutes les pistes sont masquées (audio préservé).
- **Chargement progressif Verovio sans flash blanc (`ADR-019`)** :
  - `ScoreLoadingStage` exposé via `ScoreViewportEngine` / `OstinatiBridge.onLoadingStage`.
  - Fond `WebView` immédiatement synchronisé sur `SheetThemeMode` (`?theme=PAPER|NIGHT`), texte brut `"Loading Verovio..."` supprimé et étapes WASM découpées de façon asynchrone (`requestAnimationFrame` + `setTimeout(0)`).
  - Overlay Compose **`ScoreEngravingOverlay`** : portées squelettes animées (shimmer déclenché après `150 ms`, coupé à `0 FPS` dès `READY`), barre Limetine par étape, message rassurant `> 2,5 s` et fondu sortant `graphicsLayer`.
- **Icônes vectorielles individuelles d'instruments (`ADR-019`)** :
  - 26 icônes vectorielles XML monochromes `24×24 dp` (`res/drawable/ic_inst_*.xml`) couvrant chaque profil d'`InstrumentCatalog`, dont **Cornemuse** (`bagpipe`, ajout au catalogue) et **Percussions**.
  - Intégrées dans `MixerSheet`, `TransposeSheet`, `SettingsScreen` et `NearbyLobbyScreen` via `InstrumentIconHelper.kt`.
- **Fidélité musicale & gravure expressive (`ADR-018`)** :
  - **Ties & Slurs** : `ScoreNote` par note individuelle (correction `<chord/>`), émission double `<tie/>` + `<notations><tied/></notations>`, support `<Spanner type="Tie">` (MS3/MS4) **et** `<Tie id>`/`<endSpanner>` (MS2/MS3), slurs multi-mesures/imbriqués `1..6`.
  - **Grace notes, n-olets & ornements** : petites notes à `0` tick (sans `<duration>`, hors `<backup>`), `TupletInfo` (`<time-modification>` + `<notations><tuplet/>`), support `128th`, ornements/articulations/trémolos/glissandos.
  - **Marqueurs système & cache `cache_v2_`** : migration sans doublon des reprises/voltas/repères/tempo/Segno/Coda dans `MusicXmlPartFilter.kt`, nuances/soufflets/sauts/repères MuseScore et invalidation transparente du cache disque (`cache_v2_`, zéro migration Room).
- **Version `1.1.0` (`versionCode = 2`)** : traductions 5 langues, nouveaux tests unitaires JVM (`Lot7EngravingFidelityTest`), assets Play Store régénérés et build Release R8 global vert.

---

## [1.0.0] - Lot 6 Clôturé (Finition, 4 onglets, `ShareScreen`, `SettingsScreen`, `InfoScreen`, i18n 5 langues & Play Store)
- **Navigation basse à 4 onglets & `ShareScreen` dédié** :
  - Nouvel onglet `SHARE` (*Partage*) entre *Setlists* et *Nearby* avec 4 onglets (*Partitions / Setlists / Groupes / Sauvegarde complète*), recherche instantanée, export `.ostinati` toujours disponible et envoi Nearby P2P actif si des pairs sont connectés.
  - `NearbyLobbyScreen` allégé pour rester focalisé à 100 % sur la session P2P, avec lien discret vers `SettingsScreen` pour modifier le profil musicien.
- **Icônes vectorielles XML** : 5 icônes monochromes par famille d'instrument (`ic_instrument_*.xml` + `InstrumentIconHelper`) et 6 icônes réseaux sociaux pour `InfoScreen`.
- **`SettingsScreen` complet branché sur `OstinatiPreferences`** :
  - Aperçu instantané des thèmes (*Obsidienne / Clair* + *Papier / Nuit*).
  - Profil musicien centralisé avec sélecteur `InstrumentCatalog` (30 instruments / 5 familles + recherche + champ libre).
  - Affichage & thèmes, pupitre & batterie (`keepScreenOn`, Mode Éco dimming 15 % après 120 s, verrou anti-touche).
  - Audio & travail : gestion `.sf2` avec taille en Mo + **Test rapide (`La 440`)** via `SoundFontTestTone`, liens navigateur externes vers SoundFonts open source (*GeneralUser GS*, *FluidR3 GM*, *MuseScore*), ducking Focus, décompte, métronome, enharmonie et mapping pédale Bluetooth HID configurable.
  - Sauvegardes & restauration `.ostinati` avec rappel doux Limetine (> 30 jours ou ≥ 10 partitions sans sauvegarde).
  - Sélecteur de langue in-app (`SYS | FR | EN | DE | ES | PT`) et réinitialisation propre (DataStore uniquement).
- **`InfoScreen`** : standard Antoine « Crock » Hory (`antoinehory.fr`, `contact@antoinehory.fr`, PayPal, Play Store 5⭐, catalogue `pub:Crock`, 6 réseaux sociaux, version dynamique `BuildConfig.VERSION_NAME`, confidentialité 100 % offline, licence GNU GPLv3 et crédits open source).
- **i18n intégrale (5 langues)** : `values/` (EN), `values-fr/`, `values-de/`, `values-es/`, `values-pt/`, `res/xml/locales_config.xml` et `LocaleHelper`.
- **Générateur Play Store à la volée (`:app:generatePlayStoreAssets`)** : suite JVM `tools/` générant icône `512×512`, bannière `1024×500`, 5×5 screenshots `1080×1920`, 5 planches de revue, `PLAY_STORE.md`, `metadata/` et `RELEASE_NOTES_PLAY_CONSOLE.txt` (15 balises XML).
- **Version `1.0.0`** : **81/81 tests unitaires JVM verts**, `:app:generatePlayStoreAssets`, `:app:bundleRelease` et `:app:assembleRelease` R8 verts.

---

## [Unreleased] - Affinements Lot 5 / Pré-Lot 6 (Finition Nearby, DataStore & Confort Bibliothèque)
- **Permissions découplées & robustesse Nearby** :
  - Les exports/sauvegardes `.ostinati` restent accessibles même sans permissions Bluetooth/Wi-Fi ; seule la radio P2P (*Créer un pupitre* / *Rejoindre*) les requiert.
  - `GoogleNearbyTransport` purge désormais les fichiers temporaires `ostinati_send_*.ostinati` après transfert, échec, annulation ou `stopAllEndpoints()`.
  - `NearbySessionController` borne la reconnexion douce à **3 tentatives** (`MAX_RECONNECT_ATTEMPTS = 3`).
- **UX `NearbyLobbyScreen` & Persistance DataStore** :
  - Ajout du socle `OstinatiPreferences` (`androidx.datastore:datastore-preferences:1.3.0`) persistant `peerId`, profil musicien (*Nom • Instrument*), nom du salon, mode Privé/Ouvert et rôle Chef/Collab.
  - Correctif clavier (`imePadding()` + `BringIntoViewRequester`) sur les champs *Nom*, *Instrument* et *Nom du salon*.
  - `ShareOrBackupDialog` remplacé par un sélecteur complet à 4 onglets (**Partitions / Setlists / Groupes / Sauvegarde**) avec liste défilante.
  - Suppression de l'ancien `NearbyPlaceholderScreen.kt`, personnalisation du nom du salon, et affichage permanent du carnet des **Amis de confiance** même hors session (avec suppression).
- **Synchro Pupitre active** :
  - Branchement de `NearbyUiEvent.SyncReceived` dans `MainActivity` → `ScoreReaderViewModel.applyNearbySync` (ouverture du morceau via `activeScoreHash`, saut à la mesure, boucle A/B et tempo).
- **Bonus Bibliothèque & Setlists** :
  - Renommage atomique d'un groupe (`ScoreDao` + `PlaylistDao` en `@Transaction`) depuis les puces de `LibraryScreen` et d'une setlist depuis `PlaylistsScreen`.
  - Bascule dynamique **`Tout / Aucun`** sur la barre de sélection multiple de `LibraryScreen`.

---

## [Unreleased] - Lot 5 Clôturé (Nearby P2P `P2P_STAR` 100 % Hors-Ligne & Sauvegarde/Restauration Complète)
- **Dépendances & Permissions Android 10–16** :
  - Ajout de `com.google.android.gms:play-services-nearby:19.3.0` et `kotlinx-coroutines-play-services:1.11.0`.
  - Permissions Nearby déclarées avec `neverForLocation` (API 31+, zéro GPS dès Android 12) et demandées uniquement à l'ouverture de `NearbyLobbyScreen`.
- **Couche `data/nearby/`** :
  - `NearbyPermissions`, `NearbyProtocol` (codec pur Kotlin `MiniJson`, zéro réflexion R8), `NearbyTransport` (`Strategy.P2P_STAR`, `fr.antoinehory.ostinati.nearby.v1`) & `InMemoryNearbyTransport` (loopback JVM).
  - `NearbySessionController` : salons **Ouvert** / **Privé (PIN 4 chiffres)**, rôles **Chef (Lecture seule)** / **Collaboratif (Écriture)**, profil *Nom • Instrument*, **Amis de confiance** (`TrustedPeerEntity`), **Delta Sync SHA-256**, transfert `.ostinati` avec progression, **Synchro Pupitre** et reconnexion douce aux micro-coupures.
- **Sauvegarde complète, Export granulaire & Restauration 1 clic (`.ostinati` v2 rétro-compatible v1)** :
  - `OstinatiPackageManifest` / `OstinatiPackageZip` étendus (`GROUP`, `LIBRARY_BACKUP`, `playlists`, `trustedPeers`, `isFavorite`, `contentHash`, `lastMeasureIndex`).
  - `LibraryRepository` : `exportGroupPackage`, `exportFullLibraryBackup`, `buildOstinatiBytesForHashes` (Delta Sync), et restauration sans perte avec déduplication SHA-256, remapping des IDs de setlists et préservation du groupe parent.
- **UI `NearbyLobbyScreen` & Pilule Synchro `ScoreReaderScreen`** :
  - Remplacement de `NearbyPlaceholderScreen` par `NearbyLobbyScreen` (aligné `UI_UX_SPEC.md` §2.7) avec CTA **`Partager…`** (*Partition / Setlist / Groupe / Bibliothèque*).
  - Pilule discrète **`Synchronisé avec [Chef]`** dans `ScoreReaderScreen` avec pause locale en 1 tap et bouton **`↻ Rejoindre`**.
- **Tests & Build** : `NearbyProtocolTest`, `OstinatiBackupRestoreTest` et `NearbyLoopbackTest` (hôte ↔ 2 clients en mémoire) — **80/80 tests unitaires JVM verts**, `:app:assembleRelease` R8 & `:app:assembleDebug` verts.

---

## [Unreleased] - Pré-Lot 5 Clôturé (Stockage Hybride, Migration Room v1→v2, Importeur en Lot & Nuances MIDI CC11)
- **Stockage hybride sans perte (`ScoreFileStorage` & `LibraryRepository`)** :
  - Conservation intégrale du fichier source original (`.mscz`/`.mscx`/`.mxl`/`.musicxml`) + cache MusicXML canonique (`cache_<id>.musicxml`, colonne `cached_xml_path`) généré à l'import pour une ouverture instantanée.
  - Suppression propre des deux fichiers lors d'une suppression dans la bibliothèque.
- **Migration Room v1 → v2 (`MIGRATION_1_2`) & Déduplication SHA-256** :
  - Ajout de `content_hash` (SHA-256 indexé via `ContentHasher.kt`) et `cached_xml_path` dans `ScoreEntity` / `ScoreDao` / `AppDatabase` (`version = 2`, zéro `fallbackToDestructiveMigration`).
  - Schéma JSON `app/schemas/fr.antoinehory.ostinati.data.local.AppDatabase/2.json` exporté + test `migration1To2_addsContentHashAndCachedXmlPath` dans `AppDatabaseTest`.
- **Importeur en lot (99+ partitions en 1 fois)** :
  - Sélection multiple SAF (`OpenMultipleDocuments`) **et** import d'un dossier complet SAF (`OpenDocumentTree`) ignorant les fichiers non musicaux.
  - Support des archives `.zip` multi-partitions (`ScoreArchiveExtractor.extractAllScoreEntries` anti Zip Slip / Zip Bomb) et des paquets `.ostinati`.
  - Options pré-import (`BatchImportOptionsDialog` : tag de groupe commun + case « Regrouper dans une nouvelle Setlist »), barre de progression (`Import X / N…`) et rapport récapitulatif détaillé (`BatchImportReportDialog`).
- **Correctif nuances MIDI CC11 (`ostinati_audio_engine.cpp` / `.h`)** :
  - Découplage de `midiTrackExpression_[vt]` (`TML_EXPRESSION_MSB`, CC 11) vis-à-vis de `smoothedGain_[vt]` afin d'appliquer `midiTrackVolume_[vt] * midiTrackExpression_[vt] * smoothedGain_[vt]` sans écraser les nuances/crescendos ni le Mixer/Focus.
  - Tests JVM de non-régression ajoutés (`ContentHasherAndBatchTest`, `DynamicsAndExpressionRegressionTest`) : **73/73 tests unitaires JVM verts**, `:app:assembleRelease` R8 & `:app:assembleDebug` verts, déployé sur `R5GYA1HSSRN`.

---

## [Unreleased] - Lot 4 Clôturé (Room v1, Bibliothèque, Setlists, Paquets `.ostinati` & Confort Pupitre)
- **Base de données locale Room v1 (`2.8.5` + KSP `2.3.16`)** :
  - `AppDatabase` (`ostinati.db`, export schémas JSON dans `app/schemas/`), `ScoreEntity`/`ScoreDao` (pré-calcul à l'import de `measureCount`, `estimatedDurationSec`, `instrumentsSummary` et `preset_json`), `PlaylistEntity`/`PlaylistItemEntity`/`PlaylistDao` (FK cascade + réordonnancement atomique) et `TrustedPeerEntity`/`TrustedPeerDao` (préparé Lot 5).
  - Codec JSON pur Kotlin (`MiniJson.kt`, `PracticePreset.kt`, `PracticePresetCodec`) persistant automatiquement `hiddenTrackIndices`, `zoomScale`, `autoHideOtherTracksOnFocus`, mix, focus, tempo, métronome, count-in, boucles nommées, thème partition et transposition.
- **Navigation basse 3 onglets & Écrans Bibliothèque / Setlists (`UI_UX_SPEC.md` §2.1–2.3)** :
  - `OstinatiTab` (`LIBRARY` / `PLAYLISTS` / `NEARBY` stub Lot 5) + FAB étendu Limetine `＋ Importer`.
  - `LibraryScreen` : en-tête logo vectoriel + compteur tabulaire, recherche instantanée, puces Groupes/Tags, carte Hero « Reprendre la répétition », pastilles de presets actifs, menus groupe / ajout setlist / export `.ostinati` / suppression.
  - `PlaylistsScreen` : création, duplication, réorganisation ↑/↓, suppression, export `.ostinati` et CTA **« Lancer sur pupitre → »**.
- **Paquets portables `.ostinati` & Protection Zip Slip / Zip Bomb** :
  - `OstinatiPackageManifest.kt` / `OstinatiPackageZip` (validation stricte des chemins relatifs, blocage `../`, chemins absolus, backslashes, octets nuls, plafonds nombre/taille).
  - `ScoreFileStorage` + `FileProvider` (`res/xml/file_paths.xml`) pour export/partage sécurisé de partitions ou Setlists complètes.
- **Alignement `ScoreReaderScreen` / `MixerSheet` & Confort Pupitre** :
  - Barre haute `48.dp` (Retour, titre + `Mes. X / Y` tabulaire, Papier/Nuit, verrou anti-touche Limetine), dock inférieur 1 main à 5 emplacements (`Tempo`, `Boucle`, `Play/Pause` rond Limetine `48.dp`, `Mixer` + pastille Focus, `Transpo`).
  - `MixerSheet` plafonné à **~62 % hauteur** (Portrait) avec option de synchronisation automatique **`FOCUS` → « Afficher ma voix seule »** et bascule 1 tap *Toutes / Voix en Focus*.
  - `keepScreenOn`, **Mode Éco Pupitre** (dimming `0.15f` après `120 s` en pause + 1er tap non destructif), panneau latéral Setlist en Paysage/Tablette, **préchargement N+1** en arrière-plan et **`PedalKeyHandler`** Bluetooth HID (cooldown anti-rebond `300 ms`).
- **Tests & Build Release** : **68/68 tests unitaires JVM verts** (16 suites dont `OstinatiPackageTest`, `ZipSlipProtectionTest`, `PracticePresetCodecTest`), `AppDatabaseTest` instrumenté Room ajouté, `:app:assembleRelease` R8 vert & `:app:assembleDebug` vert.

---

## [Unreleased] - Itération UX Lecteur (Pré-Lot 4)
- **Sélection tactile de boucle — Feedback immédiat & annulation** :
  - Highlight `#loop-overlay` affiché dès le **1er tap** sur la mesure A (fond Limetine pâle + bordures gauche/droite `3px`) sans attendre la mesure B.
  - Re-tap sur la mesure A pendant la sélection pour annuler immédiatement (`LoopController.onMeasureTap` + test unitaire `measureTap_retappingPendingA_cancelsSelection`).
- **Adaptation Landscape sans coupure audio & Zoom manuel (`60 %..180 %`)** :
  - Re-gravure **SVG uniquement** (`relayoutSvgOnly` dans `index.html`) sur changement de largeur `> 10 %` (rotation Portrait ↔ Landscape) et lors des changements de zoom, **sans rappeler `loadMidi` ni couper le stream AAudio**.
  - Échelle Verovio adaptée au ratio paysage (`computeScale`) pour afficher plus de mesures par système, avec repositionnement auto du scroll et du curseur sur la mesure en cours.
  - Contrôle de zoom manuel compact (`CompactZoomPill` `− 100% +`, `60 %..180 %`) superposé en haut à droite de la partition.
- **Affichage sélectif des voix / pistes (SVG-only, Focus 1 clic intact)** :
  - Nouveau filtre DOM MusicXML *in-place* pur Kotlin [`MusicXmlPartFilter.kt`](app/src/main/java/fr/antoinehory/ostinati/domain/music/MusicXmlPartFilter.kt) (suppression des `<part-group>` vides, filtrage `<staff>` piano 2 portées avec recalcul `<attributes>`/`<clef>`/`<backup>`).
  - Icône visibilité (œil ON/OFF) par piste dans `MixerSheet` (avec garde empêchant de masquer la dernière voix visible) et propagation via `ScoreRenderRequest.displayMusicXml` / `setDisplayXml` sans recharger le MIDI.
- **Correctif curseur bloqué sur la 1re note de chaque mesure (reprises/voltas & pistes filtrées)** :
  - Conservation des `noteIds` SVG compacts de la Passe 1 Verovio par `(measureIdx, relQ)` lors du dépliage audio des reprises/voltas (`index.html`).
  - Progression linéaire fluide sur la largeur de la mesure (`getMeasureOccurrenceBounds` + `fromFallback`) lorsque les IDs de notes ne sont pas présents dans le SVG filtré (voix masquées).
- **Tests, Build Release & Appareil** : **56/56 tests unitaires JVM verts** (`MusicXmlPartFilterTest` + `LoopControllerTest`), `:app:assembleRelease` R8 vert, et déploiement debug vérifié sur `R5GYA1HSSRN`.

---

## [Unreleased] - Lot 3 Clôturé (Reprises & Voltas 1./2., Transposition Helper Organologique & Tessiture)
- **Correctif Reprises & Voltas (`1.` / `2.`) (`ADR-017`)** :
  - Support complet des crochets de reprise mono- et multi-mesures dans `ScoreMeasure`, `MuseScoreParser` (`<Spanner type="Volta">` MS3/MS4, suppression de `VOLTA_APPROX`), `MusicXmlParser` et `MusicXmlSerializer` (`<barline><ending type="start|stop|discontinue" number="..."/>`).
  - Ajout de `RepeatVoltaUnfolder.kt` (Kotlin pur) et séparation dans Verovio (`index.html` & `VerovioViewportEngine`) entre la **gravure SVG compacte** (`|: :|` et crochets `1.`/`2.`) et la **timeline audio MIDI + `timemap` déroulée**, avec dédoublonnage des index de mesures gravées pour le Tap-to-Seek et les boucles A/B.
- **Transposition Helper Organologique & Tessiture (`ADR-016`)** :
  - `InstrumentCatalog.kt` : cuivres, bois, cordes, accordéon diatonique, guitare, voix SATB + auto-détection de l'instrument source (`<part-name>`, `<clef>`, `<transpose>`, programme MIDI).
  - `PitchMath.kt` : normalisation enharmonique `[-6, +6]` (`Auto | ♯ | ♭`), intervalles chromatique/diatonique exacts et `MeasureAccidentalTracker` par mesure et par octave.
  - `MusicXmlTransposer.kt` : transformation DOM XML *in-place* sans perte (préserve nuances, liaisons, articulations, paroles et mise en page Verovio ; insère `<alter>` avant `<octave>`), mode **Instrument par piste** (préservant l'audio concert via `<transpose>`) et mode **Global (`-12..+12`)** excluant les percussions et transposant `<harmony>`.
  - `TessituraReport.kt` : plage réelle concert, `% Confort / Tendu / Hors`, mesures critiques et recommandation automatique `±8va`.
- **UI `TransposeSheet` & Intégration Lecteur** :
  - Feuille modale `TransposeSheet.kt` (onglets `Mon instrument` / `Tonalité globale`, recherche, favoris, aperçu Avant → Après, jauge de tessiture, `-8va | 0 | +8va`, `Auto | ♯ | ♭`, `Réinitialiser 0`), branchée dans `ScoreReaderViewModel` & `ScoreReaderScreen` avec indicateur Limetine actif dans le dock + chaînes EN/FR.
- **Tests & Build Release** : **50/50 tests unitaires JVM verts** (`RepeatVoltaPlaybackTest`, `InstrumentCatalogTest`, `MusicXmlTransposerTest`, `TessituraReportTest`) & `:app:assembleRelease` R8 vert.

---

## [Unreleased] - Lot 2 Clôturé (Mixer Acoustique Focus 1 Clic, Boucles A/B & Speed Trainer, Tempo/Métronome/Décompte, SoundFonts `.sf2`)
- **Mixer Acoustique Pur Kotlin (`domain/mixer/MixerGainCalculator.kt`)** :
  - Courbe logarithmique dB (`-48 dB .. 0 dB`) + **Focus 1 clic** avec compensation d'énergie acoustique $1/\sqrt{N}$ (cible `-14 dB` par défaut, réglable `-24..-6 dB`) + cycle tactile `Focus → Solo → Normal`, Mute, Solo, Pan et réassignation de programme MIDI.
  - **Alignement strict 0-based `MTrk` ↔ `MixerSheet`** (`resolveMixerTracks`, `AudioTrackDescriptor`, `ScoreTrackInfo.staffCount`) : lecture des noms SMF (`meta 0x03`, assainis ASCII imprimable) et drapeaux `isDrum` depuis `libostinati_audio.so`, gestion des partitions piano 2 portées (`<staves>`), et élimination des pistes fantômes.
- **Contrôleur de Boucles & Speed Trainer (`domain/playback/LoopController.kt`)** :
  - Sélection tactile **Mesure A → Mesure B**, sélection en 1 tap d'une section (`RehearsalSection`) ou du morceau entier, boucles nommées multiples et **Boucle progressive (Speed Trainer)**.
  - Surlignage **Limetine** dynamique via CSS (`setLoopRange`) dans Verovio sans re-gravure, et `setLoopTimeMs(startMs, endMs)` aligné directement sur la `timemap`.
- **Garde-fous Audio Temps Réel C++17 (`ostinati_audio_engine.cpp`, `smf_track_parser.h`)** :
  - **Persistance `midiProgramOverride`** : préservation de l'instrument forcé dans `preallocateVirtualChannelsLocked()`, `processSeek()` (retour de boucle A/B / `seekToTimeMs`) et `TML_PROGRAM_CHANGE`.
  - **Signature rythmique active & `Count-in` réel (1–2 mesures)** : décodage du méta-événement SMF `0x58` (`Time Signature`), calcul exact de l'intervalle de temps et de l'accentuation du 1er temps, décompte audible même si le métronome continu est à 0 %, curseur figé pendant le décompte et garde contre le double-clic au tick 0.
- **SoundFonts personnalisées (`.sf2`)** (`SoundFontStorage.kt`) : import SAF asynchrone sur `Dispatchers.IO`, validation binaire `RIFF....sfbk` et garde-fou mémoire, stockage privé, sélection et suppression (protection de `TimGM6mb.sf2`).
- **Tests & Build Release** :
  - **Tests unitaires JVM : 36/36 verts** (incluant `MixerGainCalculatorTest` énergie constante `1..16` pistes + `resolveMixerTracks` piano 2 portées, `LoopControllerTest`, `SoundFontValidatorTest` et non-régression Joplin `staffCount == 2`).
  - **Build Release R8 global (`:app:assembleRelease`)** validé sans erreur avec NDK CMake.

---

## [Unreleased] - Lot 1 Clôturé (Domaine Pur, Verovio 6.5.0 Offline Paginé & TinySoundFont/AAudio 16 Ko)
- **Socle Android & Direction Artistique** : Projet `fr.antoinehory.ostinati` (SDK 37, AGP 9.5.3, Kotlin 2.2.10, R8 global `ADR-010`, règles R8 JNI & `@JavascriptInterface`), thème **Obsidienne & Limetine (`#B4E619`)** Sombre/Clair, polices OFL **Plus Jakarta Sans** (4 graisses + `tnum`), icône adaptative XML, Splash Screen Android 12+ et SoundFont libre **`TimGM6mb.sf2`** (5,9 Mo, GPLv2).
- **Domaine Musical Pur Kotlin (`domain/`)** :
  - `ScoreDocument`, `MusicXmlParser` (propagation `divisions`, clé initiale stable en `partwise` & `timewise`, `<sound tempo>` direct, `<unpitched>`).
  - `ScoreArchiveExtractor` (`.mxl`/`.mscz`, protection Zip Slip, limite 25 Mo).
  - `MuseScoreParser` (MuseScore 3 & 4, `DIVISIONS = 480` exact pour 32nd/64th/pointées/triolets/quintolets, table TPC complète, multi-portées `<Part>`, fallback `<VBox>` titre/compositeur, liaisons `<Spanner type="Tie">`, détection percussions & saut du canal 10).
  - `MusicXmlSerializer` (émission `<backup>` obligatoire entre voix multiples).
  - **Tests unitaires JVM : 16/16 verts** (suppression `ExampleUnitTest.kt`, ajout `ScoreArchiveExtractorTest`, non-régression sur les 4 partitions `sample_scores/*.xml` + vrai fichier `.mscz` MuseScore 4 `05_musescore4_piano_polyphony.mscz`).
- **Moteur Gravure & Synchro Verovio `6.5.0` (100 % Hors-Ligne)** :
  - Embarqué via `androidx.webkit:webkit:1.18.0` / `WebViewAssetLoader` (`blockNetworkLoads = true`, zéro permission `INTERNET`).
  - **Pagination progressive fenêtrée** (`IntersectionObserver` + `getPageWithElement`, éviction ±8 pages au-delà de 12 pages, normalisation des IDs de reprises `-rend\d+`), extraction unique `renderToMIDI()` + `renderToTimemap()`, bascule instantanée Papier/Nuit CSS, curseur Limetine 60 fps (`O(log M)`), auto-scroll anticipé et Tap-to-Seek.
- **Moteur Audio Natif C/C++17 (`libostinati_audio.so` — NDK r28c / CMake `3.31.6`, 16 Ko)** :
  - **TinySoundFont (`tsf.h`, MIT)** + **TinyMidiLoader (`tml.h`, ZLIB)** + parseur SMF `MTrk` (`smf_track_parser.h`) + **AAudio** (`-O3`, **sans `-ffast-math`**).
  - Mapping **1 piste musicale `MTrk` → 1 canal virtuel `tsf.h`** (0-based jusqu'à 64 pistes, piste méta/tempo `MTrk 0` ignorée).
  - Headroom **`-15.0 dB`**, plafond **64 voix**, **soft-clipper transparent** linéaire jusqu'à `0.75f` (compression douce `0.75..0.98f`), `AAUDIO_PERFORMANCE_MODE_NONE` avec buffer `burst × 4` (borné à la capacité), panoramique `tsf_channel_set_pan` branché, sous-blocs 64 frames et `memset` systématique.
  - Cycle de vie batterie complet : flux AAudio paresseux, `AudioFocus` (`AUDIOFOCUS_GAIN`), `ACTION_AUDIO_BECOMING_NOISY` (casque débranché), pause sur `ON_STOP` et reconnexion auto `AAUDIO_ERROR_DISCONNECTED`.
  - Télémétrie hors thread audio **`OstinatiAudioDiag`** validée sur *Joplin Elite Syncopations* (`xRunCount = 0`, `maxPeakBeforeLimiter = 0.131..0.221`).
- **Build & Conformité Release** :
  - **APK Release (R8 global)** : `11,33 Mo` | **AAB Release (`bundleRelease`)** : `11,65 Mo`.
  - **Alignement ELF 16 Ko (`0x4000`)** confirmé sur tous les segments `LOAD` des 7 `.so` Release (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
