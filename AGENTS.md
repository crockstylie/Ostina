# AGENTS.md — Source de Vérité Principale (Ostina)

> **RÈGLE CRITIQUE POUR L'AGENT IA (ANTIGRAVITY) :**
> Ce fichier est ton point d'entrée obligatoire. Pour préserver ta fenêtre de contexte et garantir un code cohérent, **ne lis pas l'intégralité du codebase à l'aveugle**. Consulte d'abord cet index et uniquement le fichier de documentation ou le Skill correspondant à ta tâche.

---

## 1. Index des Sources de Vérité

| Fichier | Rôle | Quand le lire / mettre à jour ? |
| :--- | :--- | :--- |
| [`AGENTS.md`](./AGENTS.md) | Règles globales, stack technique, skills, garde-fous, règle d'or d'architecture | Au début de chaque tâche |
| [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md) | Architecture Clean MVVM, 7 écrans, découplage `ScoreViewportEngine`/`ScoreAudioEngine`, Room, Nearby, ergonomie pupitre, cartographie des fichiers | Avant de créer/modifier une classe ou l'architecture |
| [`docs/MUSIC_ENGINES_SPEC.md`](./docs/MUSIC_ENGINES_SPEC.md) | Spécification exhaustive des moteurs musicaux : parseurs MusicXML & `.mscz/.mscx` (v3/v4), table TPC, `InstrumentCatalog`, transposition & tessitures, mixer dB & $1/\sqrt{N}$, AlphaTab/AlphaSynth, format `.ostina`, protocole Nearby & piste V2 Verovio/TSF | Avant d'implémenter tout module musical, audio, transposition, boucle ou partage |
| [`docs/CODING_STANDARDS.md`](./docs/CODING_STANDARDS.md) | Standards Kotlin/Compose, isolation `domain/`, audio `sample-accurate`, wrapping `AndroidView` AlphaTab, Room, Nearby, batterie pupitre & R8 | Avant d'écrire ou refactoriser du code |
| [`docs/ROADMAP.md`](./docs/ROADMAP.md) | Découpage strict en 6 lots V1 (+ annexes V2/V3), état d'avancement (`[x]` / `[/]` / `[ ]`) | Au début et à la fin de chaque fonctionnalité |
| [`docs/DECISIONS.md`](./docs/DECISIONS.md) | Journal des décisions techniques (ADR-001 à ADR-014) | Lors d'un choix technique ou d'un arbitrage |
| [`README.md`](./README.md) | Présentation générale d'Ostina, licence GNU GPLv3, fonctionnalités, stack et commandes Gradle | Lors d'un changement majeur de fonctionnalité ou de build |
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
4. **Jalon critique de fin de Lot 1** : Valider impérativement le rendu et la lecture AlphaTab sur un jeu de 3 à 4 partitions de référence variées (multi-voix fanfare, polyphonie médiévale/classique, fichier `.mscz` MuseScore 4) avant de verrouiller la suite.
5. **Mise à jour continue** :
   - Dès qu'un nouveau fichier Kotlin est créé ou déplacé, mets à jour la cartographie dans [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md).
   - Dès qu'une étape est validée, coche-la dans [`docs/ROADMAP.md`](./docs/ROADMAP.md).
   - Dès qu'une décision structurante est prise, ajoute une entrée concise dans [`docs/DECISIONS.md`](./docs/DECISIONS.md).
   - À chaque livraison de Lot ou nouvelle version, mets à jour [`CHANGELOG.md`](./CHANGELOG.md), `ReleaseNotesCatalog.kt` et relance `./gradlew :app:generatePlayStoreAssets` pour régénérer à la volée les assets, textes et release notes Play Console.

---

## 3. Skills Agentiques à Activer selon la Tâche

Avant d'implémenter l'un des sujets ci-dessous, **lis le fichier `SKILL.md` correspondant** via `read_file` pour appliquer les patterns officiels Android Studio :

| Domaine d'intervention | Skill à activer | Chemin du Skill |
| :--- | :--- | :--- |
| **Insets & Affichage plein écran** (Barres système, gestion Edge-to-Edge sur pupitre) | `edge-to-edge` | `~/.android-studio/skills/edge-to-edge/SKILL.md` |
| **Performance UI Compose** (Stabilité, isolation `AndroidView` AlphaTab, lecture curseur `60 fps` sans recomposition) | `jetpack-compose-performance` | `~/.android-studio/skills/jetpack-compose-performance/SKILL.md` |
| **Audit ANR & Threading** (Parsing XML/ZIP, audio `sample-accurate`, SoundFonts `.sf2`, Room, Nearby) | `anr-audit-and-fix` | `~/.android-studio/skills/anr-audit-and-fix/SKILL.md` |
| **UI Adaptative** (Portrait 1 main sur smartphone ET mode Paysage / Tablette sur pupitre) | `adaptive` | `~/.android-studio/skills/adaptive/SKILL.md` |
| **Tests Unitaires & UI** (JUnit parseurs MusicXML/`.mscz`, transposition, mixer dB/$1/\sqrt{N}$, boucles, Room, Nearby loopback) | `testing-setup` | `~/.android-studio/skills/testing-setup/SKILL.md` |

---

## 4. Stack Technique de Référence

- **Nom de l'application** : `Ostina`
- **Package racine / Namespace** : `fr.antoinehory.ostina`
- **Licence Open Source** : **GNU GPLv3** (copyleft communautaire, compatible AlphaTab MPL-2.0 et futur Verovio LGPLv3)
- **SDK** : `minSdk = 29`, `targetSdk = 37`, `compileSdk = 37`
- **Langage & Build** : Kotlin `2.2.10`, AGP `9.5.3`, KSP `2.3.13`, Java 11, Version Catalog (`gradle/libs.versions.toml`)
- **Langues supportées (5)** : Anglais (`en`, langue par défaut Play Store), Français (`fr`), Allemand (`de`), Espagnol (`es`), Portugais (`pt`) — avec sélecteur in-app et `locales_config.xml`.
- **UI & Direction Artistique (Minimaliste × Obsidienne & Limetine)** :
  - Jetpack Compose (BOM `2026.02.01`), Material 3, Edge-to-Edge activé (`OstinaTheme`).
  - Palette identitaire : **Obsidienne** (`#0B0D10`, surfaces `#141820`) + accent **Limetine** (`#B4E619`), avec **mode Sombre** (défaut) et **mode Clair** (papier `#F6F7F4` + encre `#111317` + contraste WCAG AA).
  - **Thème de partition indépendant** du thème de l'UI : **Papier classique** (noir sur blanc doux) ou **Nuit inversé** (encre claire sur obsidienne).
  - Typographie OFL embarquée : **Plus Jakarta Sans** + chiffres tabulaires (`tnum`) sur BPM, mesures et compteurs de boucles.
  - Icône adaptative XML (« O » boucle de reprise avec points `:` en Limetine sur Obsidienne) + Splash Screen Android 12+ (`androidx.core:core-splashscreen:1.2.0`).
- **Moteur de Gravure & Audio (Découplé — Règle d'Or)** :
  - **Domaine métier pur (`domain/`)** : `ScoreDocument`, parseurs **MusicXML (`.xml/.musicxml/.mxl`)** et **MuseScore (`.mscz/.mscx` v3 & v4)**, sérialiseur MusicXML canonique, `InstrumentCatalog`, `MusicXmlTransposer`, `MixerGainCalculator` (courbe dB + compensation $1/\sqrt{N}$), `LoopController`.
  - **Interfaces abstraites** : `ScoreViewportEngine` et `ScoreAudioEngine`.
  - **Implémentation V1** : **AlphaTab (`alphaTab-android`) + AlphaSynth** (native Kotlin/JVM, rendu Canvas, bonus support Guitar Pro `.gp3..gp5/.gpx/.gp`).
  - **SoundFont hybride 100 % offline** : SoundFont GM légère libre embarquée par défaut (~3 à 6 Mo pour garder l'APK < 15 Mo) + import libre de **SoundFont personnalisée (`.sf2`)** dès la V1 via SAF.
  - **Horloge audio `sample-accurate`** : le moteur audio est maître du temps ; Compose lit un `AtomicLong` (tick courant) à 60 fps pour animer le curseur sans jamais faire sauter l'audio.
- **Persistance Locale (100 % Offline, Zéro Firebase, Zéro Google Play Jeux)** :
  - AndroidX Room (`2.8.5` via KSP) : bibliothèque de partitions, playlists/setlists ordonnées, presets mémorisés par partition (mix, focus, tempo, boucles nommées, transposition), groupes/tags, carnet local d'amis de confiance.
  - AndroidX DataStore Preferences (`1.3.0`) : thème UI, thème partition par défaut, SoundFont active, ducking Focus par défaut (`-14 dB`), décompte/métronome, `keepScreenOn` & dimming pupitre, réglages pédale Bluetooth, langue active.
- **Social Maîtrisé 100 % Hors-Ligne** :
  - **Google Nearby Connections** (`com.google.android.gms:play-services-nearby:19.3.0`, `Strategy.P2P_STAR`, service `fr.antoinehory.ostina.nearby.v1`) : salons Ouverts ou Privés (PIN 4 chiffres), droits **Lecture seule (Chef)** ou **Collaboratif (Écriture)**, transfert de partitions/setlists et **Synchro Pupitre** optionnelle.
  - **Paquets portables `.ostina`** (archive ZIP : partition + réglages de travail JSON) partageables via SAF / feuille de partage système.
- **Générateur d'Assets Play Store à la volée** :
  - Tâche Gradle `./gradlew :app:generatePlayStoreAssets` exécutant une suite JVM (`app/src/test/.../tools/PlayStoreAssetGeneratorTest.kt`) générant : icône `512×512`, bannière `1024×500`, 5 screenshots `1080×1920` dans les 5 langues, planches de revue, `PLAY_STORE.md` + `metadata/` et `RELEASE_NOTES_PLAY_CONSOLE.txt` (15 balises locales).

---

## 5. Garde-Fous Critiques (Résumé)

> Pour le détail complet des règles de code, consulter [`docs/CODING_STANDARDS.md`](./docs/CODING_STANDARDS.md).

1. **Règle d'or du découplage moteur (`ADR-002`)** : Aucun ViewModel, aucun écran Compose et aucune classe `domain/` ne doit importer directement une classe `alphaTab.*`. Toute interaction passe exclusivement par `ScoreViewportEngine` et `ScoreAudioEngine`, permettant de brancher **Verovio + TinySoundFont (`tsf.h`)** en V2 sans refactor applicatif.
2. **Isolation stricte du domaine (`domain/`)** : `ScoreDocument`, parseurs MusicXML & `.mscz/.mscx`, sérialiseur MusicXML, `InstrumentCatalog`, `MusicXmlTransposer`, `MixerGainCalculator`, `LoopController` et `OstinaPackageManifest` doivent être du **Kotlin pur sans aucun import `android.*`**, testables à 100 % sur JVM.
3. **Intégrité acoustique du Focus 1 clic (`ADR-004`)** : Toujours utiliser une échelle logarithmique (dB) et appliquer la compensation d'énergie $1/\sqrt{N}$ sur les $N$ pistes de fond actives en mode Focus (jamais un gain linéaire naïf à `20 %`).
4. **Audio maître du temps (`ADR-003`)** : Ne jamais piloter la lecture audio depuis une coroutine UI ou un `LaunchedEffect`. Le moteur audio expose un `AtomicLong` (tick courant) lu en lecture seule par l'UI.
5. **Zéro Cloud payant, Zéro Firebase, Zéro Google Play Jeux, Zéro Pub** : Aucun SDK publicitaire, aucun Analytics tiers, aucun Play Games Services, aucun serveur distant. Tout fonctionne 100 % hors-ligne ; Nearby Connections est le seul module réseau local (P2P de proximité, permissions demandées uniquement à l'ouverture du salon).
6. **R8 complet en Release (`ADR-010`)** : Activer l'optimisation R8 globale (`optimization { enable = true }`) **sans jamais restreindre `packageScope`** dans `app/build.gradle.kts` pour éviter tout `IllegalAccessError` sur `kotlin.sequences.*` sous AGP 9.
7. **Build direct en Release / Git SSH** : Ne pas introduire de configuration spécifique à des builds debug obligatoires pour des services tiers ; s'assurer que `:app:testDebugUnitTest` et `:app:bundleRelease` (R8 global) passent au vert à chaque jalon.
