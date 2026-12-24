# AGENTS.md — Source de Vérité Principale (Ostinati)

> **RÈGLE CRITIQUE POUR L'AGENT IA (ANTIGRAVITY) :**
> Ce fichier est ton point d'entrée obligatoire. Pour préserver ta fenêtre de contexte et garantir un code cohérent, **ne lis pas l'intégralité du codebase à l'aveugle**. Consulte d'abord cet index et uniquement le fichier de documentation ou le Skill correspondant à ta tâche.

---

## 1. Index des Sources de Vérité

| Fichier | Rôle | Quand le lire / mettre à jour ? |
| :--- | :--- | :--- |
| [`AGENTS.md`](./AGENTS.md) | Règles globales, stack technique, skills, garde-fous, règle d'or d'architecture | Au début de chaque tâche |
| [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md) | Architecture Clean MVVM, 7 écrans, découplage `ScoreViewportEngine`/`ScoreAudioEngine`, Room, Nearby, ergonomie pupitre, cartographie des fichiers | Avant de créer/modifier une classe ou l'architecture |
| [`docs/UI_UX_SPEC.md`](./docs/UI_UX_SPEC.md) | Référentiel Design System & UX/UI : tokens Obsidienne/Limetine + Clair WCAG AA, typographie `tnum`, navigation 3 onglets, spécifications écran par écran & BottomSheets | Avant d'implémenter ou retoucher tout écran Compose, thème, navigation ou asset Play Store |
| [`docs/UI_UX_PROTOTYPE.html`](./docs/UI_UX_PROTOTYPE.html) | Prototype HTML interactif de référence validé (écrans, interactions 1 main, thème Papier/Nuit, Mixer Focus, Transpo/tessiture, Nearby PIN) | Pour vérifier visuellement un parcours, une hiérarchie ou une micro-interaction avant de coder l'UI |
| [`docs/MUSIC_ENGINES_SPEC.md`](./docs/MUSIC_ENGINES_SPEC.md) | Spécification exhaustive des moteurs musicaux : parseurs MusicXML & `.mscz/.mscx` (v3/v4), table TPC, `InstrumentCatalog`, transposition & tessitures, mixer dB & $1/\sqrt{N}$, **Verovio** (SVG SMuFL + `timemap` 100 % offline), **TinySoundFont (`tsf.h`) + `tml.h` + AAudio C/C++ aligné 16 Ko**, format `.ostinati` & protocole Nearby | Avant d'implémenter tout module musical, audio, transposition, boucle ou partage |
| [`docs/CODING_STANDARDS.md`](./docs/CODING_STANDARDS.md) | Standards Kotlin/Compose/NDK, isolation `domain/`, audio C/C++ `sample-accurate` aligné 16 Ko, hôte Verovio isolé, Room, Nearby, batterie pupitre & R8 | Avant d'écrire ou refactoriser du code |
| [`docs/ROADMAP.md`](./docs/ROADMAP.md) | Découpage strict en 6 lots V1 + Lot 7 v1.1.0 + Lot 8 v1.2.0 + Lot 9 v1.3.0 + Lot 10 v1.4.0 (+ annexes V2/V3), état d'avancement (`[x]` / `[/]` / `[ ]`) | Au début et à la fin de chaque fonctionnalité |
| [`docs/DECISIONS.md`](./docs/DECISIONS.md) | Journal des décisions techniques (ADR-001 à ADR-021) | Lors d'un choix technique ou d'un arbitrage |
| [`README.md`](./README.md) | Présentation générale d'Ostinati, licence GNU GPLv3, fonctionnalités, stack et commandes Gradle | Lors d'un changement majeur de fonctionnalité ou de build |
| [`CHANGELOG.md`](./CHANGELOG.md) | Historique des versions et nouveautés | À chaque livraison de version ou de lot |
| [`PLAY_STORE.md`](./PLAY_STORE.md) | Textes Google Play Console traduits en 5 langues (`en`, `fr`, `de`, `es`, `pt`) + specs assets | Régénéré/vérifié avant chaque publication |
| [`docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt`](./docs/play_store_assets/RELEASE_NOTES_PLAY_CONSOLE.txt) | Notes de version Google Play Console multi-locales (15 balises XML, ≤ 500 car. / locale) | Régénéré à chaque montée de version ou livraison de Lot |
| [`POLITIQUE_DE_CONFIDENTIALITE.md`](./POLITIQUE_DE_CONFIDENTIALITE.md) | Politique de confidentialité officielle (100 % offline, zéro pub, zéro Firebase, zéro Google Play Jeux, Nearby optionnel) | En cas d'évolution touchant aux données ou permissions |

---

## 2. Protocole d'Économie de Contexte & Pilotage

1. **Ciblage chirurgical** : Utilise la cartographie dans [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md) pour identifier directement le fichier concerné sans scanner tout le projet.
2. **Lectures partielles** : Utilise les outlines de fichiers (`view_file_outline`) ou des plages de lignes sur les fichiers volumineux.
3. **Avancement strict par Lot & Suggestions pré-Lot** :
   - Ne démarre pas le Lot `N+1` tant que les tests unitaires et la checklist du Lot `N` dans [`docs/ROADMAP.md`](./docs/ROADMAP.md) ne sont pas validés.
   - **Avant de coder un nouveau Lot**, propose brièvement à l'utilisateur 3 à 5 suggestions d'améliorations pertinentes (ergonomie pupitre, précision musicale, UX 1 main, finition) pour ce lot afin qu'il valide le périmètre exact.
4. **Jalon critique de fin de Lot 1** : Valider impérativement la gravure vectorielle **Verovio** (SVG SMuFL + `timemap`), la synthèse C/C++ native **TinySoundFont (`tsf.h`) + AAudio (alignée 16 Ko)** et la synchro curseur 60 fps sur un jeu de 3 à 4 partitions de référence variées (classique/piano Chopin, polyphonie Bach, multi-voix fanfare, `.mscz` MuseScore 4) avant d'entamer le Lot 2.
5. **Mise à jour continue** :
   - Dès qu'un nouveau fichier Kotlin est créé ou déplacé, mets à jour la cartographie dans [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md).
   - Dès qu'une étape est validée, coche-la dans [`docs/ROADMAP.md`](./docs/ROADMAP.md).
   - Dès qu'une décision structurante est prise, ajoute une entrée concise dans [`docs/DECISIONS.md`](./docs/DECISIONS.md).
   - À chaque livraison de Lot ou nouvelle version, mets à jour [`CHANGELOG.md`](./CHANGELOG.md), `ReleaseNotesCatalog.kt` et relance `./gradlew :app:generatePlayStoreAssets` pour régénérer à la volée les assets, textes et release notes Play Console.

---

## 3. Skills Agentiques à Activer selon la Tâche

Avant d'implémenter l'un des sujets ci-dessous, **lis le fichier `SKILL.md` correspondant** via `read_file` pour appliquer les patterns officiels Android Studio :

| Domaine d'intervention | Skill à activer | Portée |
| :--- | :--- | :---: |
| **Audio temps réel C++/DSP** (AAudio, `tsf.h`, `tml.h`, `.sf2`, Mixer dB & $1/\sqrt{N}$, AudioFocus, 16 Ko ELF) | `android-realtime-audio-dsp` | Global |
| **Gravure Verovio & Domaine Musical** (WebView offline, `renderToTimemap()`, curseur, pagination SVG, MusicXML/`.mscz`, transposition) | `verovio-musicxml-engraving` | Project |
| **Insets & Affichage plein écran** (Barres système, Edge-to-Edge sur pupitre) | `edge-to-edge` | Global |
| **Performance UI Compose** (Stabilité, isolation hôte Verovio SVG, curseur sans recomposition) | `jetpack-compose-performance` | Global |
| **Audit ANR, Threading & Profiling** (Parsing XML/ZIP, `.sf2`, Room, Nearby, diagnostic frames/CPU) | `anr-audit-and-fix` + `android-profiler` | Global |
| **UI Adaptative & Navigation** (Portrait 1 main, Paysage/Tablette pupitre, retour prédictif) | `adaptive` + `navigation-event` | Global |
| **Sécurité Intents & Permissions** (SAF, Intent `VIEW` `.mscz`/`.ostinati`, Zip Slip, Nearby `neverForLocation`) | `android-intent-security` + `android-permissions-security` | Global |
| **Tests, R8 Release & Play Console** (JUnit JVM, règles `rules.keep` JNI/WebView, conformité Play Store) | `testing-setup` + `r8-analyzer` + `play-policy-insights` | Global |

---

## 4. Stack Technique de Référence

- **Nom de l'application** : `Ostinati`
- **Package racine / Namespace** : `fr.antoinehory.ostinati`
- **Licence Open Source** : **GNU GPLv3** (copyleft communautaire, 100 % compatible Verovio LGPLv3, TinySoundFont MIT, TinyMidiLoader ZLIB, `TimGM6mb.sf2` GPLv2 et Plus Jakarta Sans OFL)
- **SDK** : `minSdk = 29`, `targetSdk = 37`, `compileSdk = 37`
- **Langage & Build** : Kotlin `2.2.10`, AGP `9.5.3`, KSP `2.3.13`, Java 11, Version Catalog (`gradle/libs.versions.toml`)
- **Langues supportées (5)** : Anglais (`en`, langue par défaut Play Store), Français (`fr`), Allemand (`de`), Espagnol (`es`), Portugais (`pt`) — avec sélecteur in-app et `locales_config.xml`.
- **UI & Direction Artistique (Minimaliste × Obsidienne & Limetine)** :
  - Jetpack Compose (BOM `2026.02.01`), Material 3, Edge-to-Edge activé (`OstinatiTheme`).
  - Palette identitaire : **Obsidienne** (`#0B0D10`, surfaces `#141820`) + accent **Limetine** (`#B4E619`), avec **mode Sombre** (défaut) et **mode Clair** (papier `#F6F7F4` + encre `#111317` + contraste WCAG AA).
  - **Thème de partition indépendant** du thème de l'UI : **Papier classique** (noir sur blanc doux) ou **Nuit inversé** (encre claire sur obsidienne).
  - Typographie OFL embarquée : **Plus Jakarta Sans** + chiffres tabulaires (`tnum`) sur BPM, mesures et compteurs de boucles.
  - Icône adaptative XML (« O » boucle de reprise avec points `:` en Limetine sur Obsidienne) + Splash Screen Android 12+ (`androidx.core:core-splashscreen:1.2.0`).
- **Moteur de Gravure & Audio Natif (Découplé — Règle d'Or `ADR-002` & `ADR-015`)** :
  - **Domaine métier pur (`domain/`)** : `ScoreDocument`, parseurs **MusicXML (`.xml/.musicxml/.mxl`)** et **MuseScore (`.mscz/.mscx` v3 & v4)**, sérialiseur MusicXML canonique, `InstrumentCatalog`, `MusicXmlTransposer`, `MixerGainCalculator` (courbe dB + compensation $1/\sqrt{N}$), `LoopController`.
  - **Interfaces abstraites** : `ScoreViewportEngine` et `ScoreAudioEngine`.
  - **Implémentation V1 Gravure & Timemap (`VerovioViewportEngine`)** : **Verovio `6.5.0`** (LGPLv3, bundle WASM/JS officiel embarqué à **100 % hors-ligne** dans `assets/verovio/` via `androidx.webkit:webkit:1.18.0` / `WebViewAssetLoader` local, zéro permission `INTERNET`) — produit à la fois la gravure vectorielle SVG SMuFL paginée progressivement (Papier / Nuit, zoom vectoriel infini), le flux MIDI exact (`renderToMIDI`) et la `timemap` milliseconde ↔ note/mesure (`renderToTimemap`) rendant toute désynchronisation mathématiquement impossible.
  - **Implémentation V1 Audio Natif C/C++ (`TsfNativeAudioEngine`)** : **TinySoundFont (`tsf.h`, MIT)** + **TinyMidiLoader (`tml.h`, ZLIB)** + parseur SMF `MTrk` (`smf_track_parser.h`) + **AAudio** compilés via **Android NDK r28c (`28.2.13676358`) / CMake `3.31.6` (`-O3`, sans `-ffast-math`)** avec alignement mémoire obligatoire **16 Ko Google Play** (`-Wl,-z,max-page-size=16384`), routage **1 `MTrk` → 1 canal virtuel `tsf.h`**, headroom `-15 dB`, 64 voix, soft-clipper transparent (`0.75..0.98`), gains/pan lissés par piste (0-based), métronome PCM natif, `AudioFocus` et flux AAudio paresseux.
  - **SoundFont hybride 100 % offline** : SoundFont GM libre **`TimGM6mb.sf2`** (5,9 Mo, GPLv2) embarquée dans `assets/soundfonts/TimGM6mb.sf2` + import libre de **SoundFont personnalisée (`.sf2`)** dès la V1 via SAF.
  - **Horloge audio `sample-accurate`** : le callback audio temps réel C++ AAudio est l'unique maître du temps ; il publie sans verrou `currentTimeMsAtomic` et `currentTickAtomic` (`AtomicLong`) lus à 60 fps pour animer le curseur Limetine et l'auto-scroll sans jamais faire sauter l'audio.
- **Persistance Locale (100 % Offline, Zéro Firebase, Zéro Google Play Jeux)** :
  - AndroidX Room (`2.8.5` via KSP) : bibliothèque de partitions, playlists/setlists ordonnées, presets mémorisés par partition (mix, focus, tempo, boucles nommées, transposition), groupes/tags, carnet local d'amis de confiance.
  - AndroidX DataStore Preferences (`1.3.0`) : thème UI, thème partition par défaut, SoundFont active, ducking Focus par défaut (`-14 dB`), décompte/métronome, `keepScreenOn` & dimming pupitre, réglages pédale Bluetooth, langue active.
- **Social Maîtrisé 100 % Hors-Ligne** :
  - **Google Nearby Connections** (`com.google.android.gms:play-services-nearby:19.3.0`, `Strategy.P2P_STAR`, service `fr.antoinehory.ostinati.nearby.v1`) : salons Ouverts ou Privés (PIN 4 chiffres), droits **Lecture seule (Chef)** ou **Collaboratif (Écriture)**, transfert de partitions/setlists et **Synchro Pupitre** optionnelle.
  - **Paquets portables `.ostinati`** (archive ZIP : partition + réglages de travail JSON) partageables via SAF / feuille de partage système.
- **Générateur d'Assets Play Store à la volée** :
  - Tâche Gradle `./gradlew :app:generatePlayStoreAssets` exécutant une suite JVM (`app/src/test/.../tools/PlayStoreAssetGeneratorTest.kt`) générant : icône `512×512`, bannière `1024×500`, 5 screenshots `1080×1920` dans les 5 langues, planches de revue, `PLAY_STORE.md` + `metadata/` et `RELEASE_NOTES_PLAY_CONSOLE.txt` (15 balises locales).

---

## 5. Garde-Fous Critiques (Résumé)

> Pour le détail complet des règles de code, consulter [`docs/CODING_STANDARDS.md`](./docs/CODING_STANDARDS.md).

1. **Règle d'or du découplage moteur (`ADR-002` & `ADR-015`)** : Aucun ViewModel, aucun écran Compose et aucune classe `domain/` ne doit dépendre directement de l'implémentation Verovio (`WebView`) ou JNI (`TsfNativeBridge`). Toute interaction passe exclusivement par `ScoreViewportEngine` et `ScoreAudioEngine`.
2. **Isolation stricte du domaine (`domain/`)** : `ScoreDocument`, parseurs MusicXML & `.mscz/.mscx`, sérialiseur MusicXML, `InstrumentCatalog`, `MusicXmlTransposer`, `MixerGainCalculator`, `LoopController` et `OstinatiPackageManifest` doivent être du **Kotlin pur sans aucun import `android.*`**, testables à 100 % sur JVM.
3. **Intégrité acoustique du Focus 1 clic (`ADR-004`)** : Toujours utiliser une échelle logarithmique (dB) et appliquer la compensation d'énergie $1/\sqrt{N}$ sur les $N$ pistes de fond actives en mode Focus (jamais un gain linéaire naïf à `20 %`).
4. **Audio C++ maître du temps (`ADR-003`)** : Ne jamais piloter la lecture audio depuis une coroutine UI ou un `LaunchedEffect`. Le callback natif AAudio met à jour sans verrou `currentTimeMsAtomic` / `currentTickAtomic` lus en lecture seule par l'UI.
5. **Conformité Google Play 16 KB Page Size (`ADR-015`)** : Toute bibliothèque native C/C++ compilée via NDK/CMake (`libostinati_audio.so`) doit impérativement activer `-Wl,-z,max-page-size=16384` (NDK r28+) et n'embarquer aucun `.so` tiers non aligné 16 Ko.
6. **Zéro Cloud payant, Zéro Firebase, Zéro Google Play Jeux, Zéro Pub** : Aucun SDK publicitaire, aucun Analytics tiers, aucun Play Games Services, aucun serveur distant, aucune permission `INTERNET`. Tout fonctionne 100 % hors-ligne ; Nearby Connections est le seul module réseau local (P2P de proximité, permissions demandées uniquement à l'ouverture du salon).
7. **R8 complet en Release (`ADR-010`) & Build direct** : Activer l'optimisation R8 globale (`optimization { enable = true }`) **sans jamais restreindre `packageScope`** dans `app/build.gradle.kts`, et vérifier `:app:testDebugUnitTest` + `:app:bundleRelease` à chaque jalon.
