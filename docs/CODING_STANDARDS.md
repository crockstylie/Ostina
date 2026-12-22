# CODING_STANDARDS.md — Standards de Code & Best Practices (Ostinati)

> Conventions de code, idiomes Kotlin/Compose/NDK, découplage moteur musical, audio C++ `sample-accurate` aligné 16 Ko, hôte Verovio SVG isolé, batterie pupitre et règles de qualité obligatoires pour **Ostinati**.

---

## 1. Conventions Kotlin & Pureté du Domaine

- **Langue du code** :
  - Identifiants (classes, fonctions, propriétés, colonnes SQL, clés JSON) en **anglais** clair (`ScoreDocument`, `MuseScoreParser`, `InstrumentCatalog`, `MusicXmlTransposer`, `MixerGainCalculator`, `LoopController`).
  - Documentation KDoc et commentaires explicatifs en **français**.
- **Pureté absolue de `domain/`** :
  - **Zéro import** `android.*`, `androidx.*`, `com.google.*`, `webkit.*` ou JNI dans `domain/`.
  - Tous les parseurs (MusicXML, `.mscz/.mscx`), le transposeur, la table TPC, le calculateur de tessiture, le mixer logarithmique ($1/\sqrt{N}$) et la machine à états des boucles doivent tourner en quelques millisecondes sous `./gradlew :app:testDebugUnitTest`.
- **Immuabilité & Null-safety** :
  - Privilégier `val` et collections immuables (`List`, `Set`, `Map`) dans tous les `UiState` et modèles `domain/`.
  - Proscrire `!!`. Utiliser `?:`, `let`, `require(...)` ou des retours anticipés.
- **Injection des sources non-déterministes** :
  - Injecter `Clock`, `UuidProvider` et `CoroutineDispatcher` dans les constructeurs avec valeurs par défaut pour garantir des tests déterministes à 100 %.
- **Gestion des erreurs** :
  - Utiliser des `sealed interface` explicites (`ScoreImportResult`, `SoundFontValidationError`, `TranspositionError`, `NearbySessionError`).
  - Ne jamais avaler une `CancellationException`.

---

## 2. Audio `sample-accurate`, Threading & Zéro ANR

- **Main Thread réservé à l'UI** :
  - Parsing XML/ZIP (`.mxl`, `.mscz`, `.ostinati`), transposition MusicXML, chargement de SoundFonts `.sf2` (parfois 10 à 35 Mo !), opérations Room, DataStore et sérialisation Nearby s'exécutent **impérativement** sur `Dispatchers.IO` ou `Dispatchers.Default`.
- **Règle d'or de l'horloge audio (`ADR-003`) & Alignement NDK 16 Ko (`ADR-015`)** :
  - Le callback audio temps réel C++ (`AAudio` + `tsf.h` + `tml.h` / `smf_track_parser.h`) est l'unique maître du temps et met à jour sans verrou `currentTimeMsAtomic` et `currentTickAtomic` (`std::atomic<int64_t>` / `AtomicLong`).
  - Compiler avec `-O3` **sans `-ffast-math`** (stabilité DSP IEEE-754) et zéro allocation mémoire / zéro mutex bloquant dans `AAudioStream_dataCallback`.
  - Tout binaire natif CMake (`libostinati_audio.so`) doit impérativement lier avec `-Wl,-z,max-page-size=16384` pour une compatibilité totale avec les appareils Android 15+ à pages mémoire de **16 Ko** sur Google Play.
  - L'UI observe l'horloge à `~60 fps` uniquement quand `isPlaying == true` (**0 FPS au repos**).
- **Validation des SoundFonts `.sf2`** :
  - Avant copie ou chargement JNI, vérifier sur `Dispatchers.IO` la signature binaire RIFF (`bytes[0..3] == "RIFF"` et `bytes[8..11] == "sfbk"`) et une taille raisonnable pour éviter les OOM sur fichiers corrompus.
- **Libération stricte des ressources audio & déconnexion casque** :
  - Gérer l'`AudioFocus` Android (`AudioManager.AUDIOFOCUS_GAIN`), `ACTION_AUDIO_BECOMING_NOISY`, la pause sur `ON_STOP`, le démarrage/arrêt paresseux du stream AAudio et le `errorCallback` d'`AAudio` (`AAUDIO_ERROR_DISCONNECTED`) ; libération propre dans `onCleared()`.

---

## 3. Jetpack Compose, Isolation de l'Hôte Verovio SVG & Ergonomie Pupitre

- **State Hoisting strict** :
  - Séparer `XxxRoute(viewModel)` (`collectAsStateWithLifecycle()`) et `XxxScreen(uiState, onEvent, modifier)`.
- **Isolation de `VerovioScoreHostView` dans Compose (100 % Offline)** :
  - Encapsuler la `WebView` locale Verovio dans **un seul composable dédié** (`VerovioScoreHostView.kt`) utilisant `WebViewAssetLoader` sur `appassets.androidplatform.net` avec `blockNetworkLoads = true` et `allowFileAccess = false` (sécurité maximale & 100 % hors-ligne).
  - Ne jamais recharger le MusicXML dans le bloc `update` à chaque recomposition : comparer explicitement `ScoreRenderRequest.renderKey` ; pour un simple changement de thème Papier/Nuit, basculer uniquement la classe CSS sans re-parser ni regénérer le MIDI.
  - Piloter le curseur Limetine et l'auto-scroll vertical sans provoquer aucune recomposition de `ScoreReaderScreen`.
- **Direction Artistique Obsidienne & Limetine (référentiel : [`docs/UI_UX_SPEC.md`](./UI_UX_SPEC.md) & [`docs/UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html))** :
  - Palette sombre par défaut (Obsidienne) : `background #0B0D10`, `surface #141820`, `surfaceElevated #1B202B`, `outline #232A36`, `onSurface #F2F5F8`, `onSurfaceVariant #8B95A6`, `primary #B4E619`, `onPrimary #0B0D10`, `accentText #B4E619`, `accentSoft rgba(180,230,25,0.14)`, `warning #F59E0B`, `error #EF4444`.
  - Palette claire (Papier & Encre WCAG AA) : `background #F6F7F4`, `surface #FFFFFF`, `surfaceElevated #F0F2EC`, `outline #E2E6DE`, `onSurface #111317`, `onSurfaceVariant #5C6675`, `primary #B4E619`, `onPrimary #0B0D10`, `accentText #4D6600`, `warning #F59E0B`, `error #EF4444`.
  - Thème partition indépendant (`SheetThemeMode`) : `PAPER` (`#FAFBF8` / `#111317`) ou `NIGHT` (`#0B0D10` / `#ECEFF4`), commuté par CSS uniquement sans re-parser le MusicXML.
  - Police **Plus Jakarta Sans** (`Regular`, `Medium`, `SemiBold`, `Bold`, `ExtraBold`) embarquée en ressources (`res/font/`), avec `fontFeatureSettings = "tnum"` obligatoire sur compteurs de mesures, BPM, pourcentages tempo, valeurs dB, compteur de pistes et code PIN Nearby.
  - Rayons de courbure : cartes `16.dp`, boutons/inputs `12.dp`, BottomSheets `24.dp` (coins supérieurs), puces & FAB `CircleShape` (`999.dp`).
  - Navigation basse limitée à **3 onglets max** (`LIBRARY`, `PLAYLISTS`, `NEARBY`) ; `MixerSheet` plafonné à **~62 % de hauteur** et `TransposeSheet` à **~65 % de hauteur** pour garder la partition visible au-dessus du scrim.
- **UI Adaptative (Portrait 1 main & Paysage/Tablette Pupitre)** :
  - En Portrait (smartphone) : partition maximale en haut, dock de transport et boutons rapides (Play/Pause, Tempo, Boucle, Mixer, Transposition) accessibles au pouce en bas.
  - En Paysage / Tablette (`WindowWidthSizeClass.Expanded`) : possibilité d'afficher le Mixer ou la liste de la Setlist en panneau latéral rétractable sans masquer la partition.
  - Respect strict de `WindowInsets.safeDrawing` et `enableEdgeToEdge()` avant `super.onCreate()`.
- **Batterie & Pupitre (`keepScreenOn`)** :
  - `Modifier.keepScreenOn()` uniquement sur `ScoreReaderScreen` lorsque le réglage est actif.
  - En pause, dimming doux (`screenBrightness = 0.15f`) après `120 s` d'inactivité (option Éco Pupitre), restauré au premier tap (`BRIGHTNESS_OVERRIDE_NONE`) sans déclencher d'action involontaire.

---

## 4. Persistance Room & Social Hors-Ligne Nearby

- **Room (Single Source of Truth)** :
  - Séparation stricte `@Entity` (`data/local/entity/`) et modèles `domain/`.
  - Exporter les schémas (`ksp { arg("room.schemaLocation", "$projectDir/schemas") }`) et écrire des `Migration` explicites dès toute évolution v1 → v2 (jamais de `fallbackToDestructiveMigration` en production).
  - Ne pas stocker les blobs XML/binaires lourds dans SQLite : stocker les fichiers dans `context.filesDir/scores/` et uniquement les chemins relatifs + métadonnées indexées dans Room.
- **Nearby Connections (`NearbyTransport`)** :
  - Demander les permissions de proximité (`BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `NEARBY_WIFI_DEVICES` avec `android:usesPermissionFlags="neverForLocation"`, `ACCESS_FINE_LOCATION` limité à `maxSdkVersion="30"`) **uniquement** à l'ouverture de `NearbyLobbyScreen`, avec écran pédagogique préalable.
  - Toujours appeler `stopAdvertising()`, `stopDiscovery()` et `stopAllEndpoints()` à la fermeture de session et dans `onCleared()`.
  - Valider la taille et le contenu ZIP des paquets `.ostinati` reçus (protection Zip Slip : vérifier `canonicalPath.startsWith(targetDir.canonicalPath)` !).

---

## 5. Générateur d'Assets Play Store & Build Release R8

- **Générateur déterministe sur JVM** :
  - `./gradlew :app:generatePlayStoreAssets` tourne sur Windows/Linux/macOS sans émulateur.
  - Assertions JUnit obligatoires sur les quotas Google Play (`title ≤ 30`, `short ≤ 80`, `full ≤ 4000`, `releaseNotes ≤ 500` sur les 15 locales XML) et sur les dimensions exactes des PNG générés.
- **Build Release R8 (`ADR-010`)** :
  - `optimization { enable = true }` global en Release (**jamais de `packageScope` partiel** sous AGP 9).
  - Conserver `EdgeToEdge.enable*`, les méthodes JNI `native`, `@android.webkit.JavascriptInterface` et les classes `@Serializable` dans `app/src/main/keepRules/rules.keep`.
  - Contraindre `androidx.fragment:fragment:1.9.1+` et vérifier l'alignement ELF 16 Ko de `libostinati_audio.so` pour la conformité Play Console API 35+.
