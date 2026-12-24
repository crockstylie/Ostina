# DECISIONS.md — Journal des Décisions Techniques (ADR) — Ostinati

> Ce fichier consigne les arbitrages structurants d'architecture, de moteurs musicaux, d'acoustique, d'ergonomie, de confidentialité et de distribution pour **Ostinati**.

---

## ADR-001 : Identité du Projet — « Ostinati » (`fr.antoinehory.ostinati`) & Licence GNU GPLv3
- **Date** : 2026-12-21
- **Contexte** : Concevoir une alternative open source, ergonomique et 100 % hors-ligne aux lecteurs de partitions lourds ou fermés, compréhensible à l'international dans 5 langues (`en`, `fr`, `de`, `es`, `pt`).
- **Décision** : Nommer l'application **Ostinati** (dérivé d'*ostinato*, 8 / 30 car. Play Store), package `fr.antoinehory.ostinati`, extension portable `.ostinati`, sous licence **GNU GPLv3** (*copyleft* protégeant la communauté contre toute réappropriation fermée, compatible MPL-2.0 et LGPLv3).
- **Conséquences** : Identité forte, mémorable et juridiquement protectrice pour un projet musical libre.

## ADR-002 : Règle d'Or — Découplage Domaine Pur (`ScoreDocument`) vs Moteurs (`ScoreViewportEngine` / `ScoreAudioEngine`)
- **Date** : 2026-12-21
- **Contexte** : La gravure musicale et la synthèse audio sont les deux composants les plus complexes et les plus critiques d'un lecteur de partitions.
- **Décision** : Isoler intégralement le modèle `ScoreDocument`, les parseurs MusicXML & `.mscz/.mscx`, la transposition organologique, le calcul de mix et la gestion de boucles dans `domain/` (Kotlin pur, zéro import moteur ou Android), et placer le rendu et l'audio derrière deux interfaces strictes `ScoreViewportEngine` et `ScoreAudioEngine`. *(Voir `ADR-015` : cette isolation a permis d'écarter sans aucune perte de code métier le prototype initial AlphaTab dès le jalon du Lot 1 au profit de Verovio + TinySoundFont `tsf.h` C/C++ natif).*
- **Conséquences** : Zéro verrouillage technologique, testabilité JVM à 100 % du cœur musical et interchangeabilité totale des moteurs.

## ADR-003 : Horloge Audio `sample-accurate` Maître du Temps (`AtomicLong`)
- **Date** : 2026-12-21
- **Contexte** : Piloter la lecture musicale depuis l'UI Compose expose à des micro-saccades, dérives de métronome et coupures audio lors des recompositions ou du défilement.
- **Décision** : Le moteur audio est l'unique maître de l'horloge musicale et publie le tick courant dans un `AtomicLong`. L'UI Compose se contente de lire cette valeur à 60 fps (`withFrameNanos`, uniquement pendant la lecture) pour déplacer le curseur.
- **Conséquences** : Lecture rock-solid sans décrochage audio, 0 FPS inutile au repos.

## ADR-004 : Mixer Logarithmique (dB) & Focus 1 Clic avec Compensation d'Énergie ($1/\sqrt{N}$)
- **Date** : 2026-12-21
- **Contexte** : Un gain linéaire naïf à `20 %` (`-14 dB`) sur toutes les autres pistes fonctionne en duo, mais échoue dans un ensemble de 10 voix où la somme acoustique remonte à `-4 dB` et masque la voix étudiée.
- **Décision** : Implémenter dans `MixerGainCalculator` une courbe de faders logarithmique en dB et calculer le niveau des $N$ pistes de fond en mode Focus par $g_{\text{lin}} = 10^{\text{focusDuckDb}/20} / \sqrt{N}$ (`focusDuckDb = -14 dB` par défaut, réglable). Un second tap bascule en Solo pur (`-∞ dB`).
- **Conséquences** : Niveau d'accompagnement perceptuellement constant qu'il y ait 2 voix ou 15 pupitres de fanfare.

## ADR-005 : Stratégie SoundFont Hybride (Embarquée Légère + Import `.sf2` Libre dès la V1)
- **Date** : 2026-12-21
- **Contexte** : Des banques `.sf2` de haute qualité pèsent 30 à 200 Mo (inadapté à un APK léger), mais obliger un téléchargement au premier lancement casserait la promesse 100 % hors-ligne.
- **Décision** : Embarquer une SoundFont General MIDI libre et compacte (~3 à 6 Mo) pour un fonctionnement immédiat hors-ligne (APK < 15 Mo) et offrir dès la V1 l'import SAF de n'importe quelle `.sf2` personnelle dans le stockage privé de l'application (avec validation d'en-tête RIFF `sfbk`).
- **Conséquences** : Zéro friction au premier lancement + qualité studio à la demande pour les musiciens exigeants.

## ADR-006 : Convertisseur `.mscz` / `.mscx` (MuseScore 3 & 4) vers MusicXML Canonique en Kotlin Pur
- **Date** : 2026-12-21
- **Contexte** : Les musiciens échangent massivement des fichiers `.mscz` bruts sans toujours penser à exporter en MusicXML, alors qu'aucune bibliothèque Android native ne parse `.mscz`.
- **Décision** : Développer `MuseScoreParser` en Kotlin pur dans `domain/parser/` supportant les syntaxes MuseScore 3 et 4 (incluant la table officielle Tonal Pitch Class `tpc` pour préserver l'enharmonie), convertissant vers `ScoreDocument` puis MusicXML canonique, avec journalisation douce (`ImportWarning`) des éléments exotiques.
- **Conséquences** : Import direct en 1 clic des fichiers MuseScore existants, vérifiable intégralement par tests unitaires JVM.

## ADR-007 : Transposition Helper Organologique & Contrôle Automatique de Tessiture
- **Date** : 2026-12-21
- **Contexte** : Passer d'une partition écrite pour un instrument (ex. Tuba en Ut clé de Fa) à un autre (ex. Euphonium en Sib clé de Sol) cumule décalage chromatique, changement de clé, réécriture enharmonique de l'armure et risque de sortie de tessiture.
- **Décision** : Intégrer un `InstrumentCatalog` complet et un `MusicXmlTransposer` pur Kotlin exécuté *avant* le moteur de rendu, combinant intervalle diatonique/chromatique, changement de clé, normalisation enharmonique sur le cercle des quintes (`[-6, +6]`) et détection hors tessiture avec bouton `±8va` en 1 clic.
- **Conséquences** : Outil immédiatement pratique en répétition, 100 % indépendant du moteur de gravure.

## ADR-008 : Social Maîtrisé 100 % Hors-Ligne (Nearby `P2P_STAR` + `.ostinati`, Zéro Cloud, Zéro Play Jeux)
- **Date** : 2026-12-21
- **Contexte** : Offrir le partage de partitions/playlists entre amis et groupes (ouvert/privé, lecture seule/écriture) sans aucun serveur tiers payant, sans compte obligatoire, sans exposition juridique UGC public et avec un usage d'Internet quasi nul.
- **Décision** : Retirer totalement Google Play Jeux et tout backend Cloud/Firebase. S'appuyer exclusivement sur **Google Nearby Connections (`Strategy.P2P_STAR`)** pour les Pupitres Partagés Locaux (PIN 4 chiffres, modes Lecture seule / Collaboratif, Synchro Pupitre, carnet local d'amis de confiance Room) et sur des paquets portables `.ostinati` (ZIP) pour le partage hors-session.
- **Conséquences** : Coût d'infrastructure nul, vie privée exemplaire, zéro besoin de modération serveur, fonctionnement garanti en salle de répétition sans réseau.

## ADR-009 : Direction Artistique Minimaliste Obsidienne & Limetine + Thème Partition Indépendant
- **Date** : 2026-12-21
- **Contexte** : Concilier une identité visuelle moderne et sobre (**Obsidienne `#0B0D10` + Limetine `#B4E619` + Plus Jakarta Sans**) avec les habitudes variées des musiciens sur pupitre (scène sombre vs répétition en plein jour).
- **Décision** : Proposer un thème UI Sombre (défaut) / Clair / Système, et **dissocier explicitement** le thème de rendu de la partition (**Papier classique** vs **Nuit inversé**), accessible en 1 tap depuis le lecteur.
- **Conséquences** : Lisibilité optimale sur pupitre dans toutes les conditions d'éclairage et économie d'énergie sur écrans OLED.

## ADR-010 : Optimisation R8 Globale sans `packageScope` Partiel
- **Date** : 2026-12-21
- **Contexte** : Sous AGP 9, restreindre l'optimisation R8 via un `packageScope` partiel provoque des crashs Release ART (`IllegalAccessError` sur `kotlin.sequences.*`).
- **Décision** : Activer l'optimisation R8 globale (`optimization { enable = true }`) en Release sans restriction `packageScope`, conserver `EdgeToEdge.enable*`, les méthodes JNI `native` et les règles `kotlinx.serialization` dans `app/src/main/keepRules/rules.keep`, et contraindre `androidx.fragment:fragment:1.9.1+`.
- **Conséquences** : AAB/APK Release stable, compact et conforme aux contrôles Play Console API 35+.

## ADR-011 : Stratégie Batterie Pupitre & Support Natif Pédales Bluetooth HID
- **Date** : 2026-12-21
- **Contexte** : Un téléphone ou une tablette sur pupitre reste allumé 1 à 2 heures en répétition, mains occupées par l'instrument.
- **Décision** : Activer `keepScreenOn` uniquement sur `ScoreReaderScreen`, couper toute boucle d'animation au repos (`0 FPS`), appliquer un dimming doux (`120 s` en pause) avec premier tap non destructif, proposer un verrou anti-touche et intercepter nativement les événements clavier HID des pédales tourne-page Bluetooth standards.
- **Conséquences** : Autonomie maîtrisée et mains libres en concert/répétition sans SDK propriétaire.

## ADR-012 : Internationalisation Native en 5 Langues (`en`, `fr`, `de`, `es`, `pt`)
- **Date** : 2026-12-21
- **Contexte** : Assurer une diffusion naturelle auprès des musiciens francophones, anglophones, germanophones et hispano/lusophones avec le vrai vocabulaire musical local (*Takt*, *Tonart*, *Compás*, *Armure*, *Key Signature*).
- **Décision** : Supporter nativement 5 langues (`en` par défaut Play Store, `fr`, `de`, `es`, `pt`) avec `locales_config.xml` et `LocaleHelper` in-app.
- **Conséquences** : Adoption internationale fluide et cohérence complète avec le pipeline Play Store.

## ADR-013 : Générateur d'Assets Play Store à la Volée via Gradle / Tests JVM
- **Date** : 2026-12-21
- **Contexte** : Maintenir à jour l'icône, la bannière, les 25 screenshots localisés, `PLAY_STORE.md` et les 15 locales de Release Notes à chaque version sans travail manuel répétitif.
- **Décision** : Intégrer une suite JVM déterministe (`PlayStoreAssetGeneratorTest`) déclenchée par `./gradlew :app:generatePlayStoreAssets`, validant automatiquement tous les quotas texte et dimensions PNG.
- **Conséquences** : Publications reproductibles et zéro erreur de format sur la Google Play Console.

## ADR-014 : Protocole de Suggestions Pré-Lot & Alignement `InfoScreen` Développeur
- **Date** : 2026-12-21
- **Contexte** : Maintenir un pilotage collaboratif rigoureux lot par lot et une signature cohérente avec le catalogue développeur (`pub:Crock`).
- **Décision** : Soumettre 3 à 5 suggestions ciblées avant de coder chaque Lot, et intégrer le modèle `InfoScreen` (Antoine « Crock » Hory, `antoinehory.fr`, `contact@antoinehory.fr`, `paypal.me/kuroku`, notation 5 ⭐, 6 icônes réseaux sociaux) enrichi de la mention de licence **GNU GPLv3** et des crédits open source (Verovio, TinySoundFont, `TimGM6mb.sf2`, Plus Jakarta Sans).
- **Conséquences** : Qualité homogène sur l'ensemble du catalogue et conformité open source transparente.

## ADR-015 : Abandon d'AlphaTab dès le Lot 1 au Profit de la Stack de Référence Verovio (Offline SVG + Timemap) + TinySoundFont (`tsf.h` + `tml.h` + AAudio C/C++ Aligné 16 Ko)
- **Date** : 2026-12-21
- **Contexte** : Le test terrain du jalon critique du Lot 1 sur des partitions réelles (Bach *Air* à 4 cordes, Chopin piano double portée, Clementi, Joplin) avec `net.alphatab:alphaTab-android:1.3.0` a révélé trois blocages rédhibitoires :
  1. **Désynchronisation musicale & dérives de tempo** : conçu historiquement pour la tablature Guitar Pro, l'importeur MusicXML d'AlphaTab `1.3.0` gère mal les constructions multi-voix classiques (`<backup>` / `<forward>`), les doubles portées piano et certains changements de tempo internes, décalant l'audio par rapport à la partition gravée après quelques mesures.
  2. **Limites du synthétiseur JVM transpilé (`AlphaSynth`)** et bogues internes du wrapper Android d'AlphaTab (`AndroidAudioWorker` / `AndroidUiFacade`).
  3. **Non-conformité Google Play 16 KB Page Size** : le binaire précompilé `libalphaskiajni.so` inclus dans l'AAR AlphaTab `1.3.0` n'a pas ses segments ELF `LOAD` alignés sur `16 Ko`, ce qui bloque toute soumission sur Google Play pour les appareils Android 15+ (`targetSdk = 37`).
- **Décision** : Purger intégralement AlphaTab dès la fin du Lot 1 (zéro impact sur `domain/` et l'UI grâce à `ADR-002`) et adopter directement pour la V1 la stack open-source de référence :
  1. **Gravure & Synchronisation (`VerovioViewportEngine`)** : **Verovio `6.5.0`** (LGPLv3, compatible GPLv3) embarqué à **100 % hors-ligne** dans `assets/verovio/` via `androidx.webkit:webkit:1.18.0` / `WebViewAssetLoader` (zéro réseau) avec **pagination progressive fenêtrée** (`IntersectionObserver` + `getPageWithElement`, éviction au-delà de ±8 pages sur les conducteurs > 12 pages). Verovio génère à la fois le **SVG vectoriel SMuFL** (Papier/Nuit, zoom infini), le **MIDI exact (`renderToMIDI`)** et la **`timemap` (`renderToTimemap`)** associant chaque mesure et chaque note SVG à sa milliseconde exacte — rendant toute désynchronisation image/son impossible.
  2. **Synthèse Audio Temps Réel (`TsfNativeAudioEngine` / `libostinati_audio.so`)** : **TinySoundFont (`tsf.h`, MIT)** + **TinyMidiLoader (`tml.h`, ZLIB)** + parseur SMF `MTrk` (`smf_track_parser.h`) + **AAudio** compilés en vrai C/C++17 natif (`-O3`, sans `-ffast-math`) via **Android NDK r28c (`28.2.13676358`) / CMake `3.31.6`** avec le flag obligatoire **`-Wl,-z,max-page-size=16384`** (100 % conforme Google Play 16 Ko), alimentés par la SoundFont libre **`TimGM6mb.sf2`** (GPLv2) ou toute `.sf2` utilisateur. Routage **1 piste musicale `MTrk` → 1 canal virtuel `tsf.h`** (0-based jusqu'à 64 pistes, en ignorant la piste méta/tempo `MTrk 0` sans notes), headroom `-15 dB`, `64` voix max, soft-clipper transparent à seuil (`0.75..0.98`), `AAUDIO_PERFORMANCE_MODE_NONE` (`burst × 4`), flux AAudio paresseux et gestion complète d'`AudioFocus` / `ACTION_AUDIO_BECOMING_NOISY`.
- **Conséquences** : Gravure classique/ensemble irréprochable, synchronisation partition ↔ audio mathématiquement verrouillée, performances audio C++ natives propres sans écrêtage ni XRun, support natif des fanfares >16 voix, et conformité 16 Ko Google Play garantie de bout en bout.

## ADR-016 : Transposition Double Mode (Instrument par Piste à Audio Concert Intact vs Tonalité Globale) & Transformation MusicXML *In-Place*
- **Date** : 2026-12-22
- **Contexte** : Dans un ensemble multi-voix (fanfare, harmonie, orchestre), transposer une partie d'un instrument à un autre (ex. *Tuba Ut → Euphonium Sib clé de Sol*) doit adapter la lecture visuelle de cette piste sans désaccorder l'audio par rapport aux autres voix, alors qu'une transposition de tonalité globale doit déplacer toute l'œuvre (visuel + audio). De plus, re-sérialiser un MusicXML riche depuis `ScoreDocument` détruirait des éléments graphiques fins (nuances, liaisons, doigtés, paroles, grilles `<harmony>`).
- **Décision** : Implémenter `MusicXmlTransposer` comme transformation **DOM XML *in-place* sans perte** prenant en charge deux modes explicites :
  1. **Mode Instrument (par piste)** : transforme les hauteurs, clés, armures et altérations accidentelles de la piste ciblée (pré-ciblée sur la piste en Focus) et met à jour `<transpose>` afin que Verovio `renderToMIDI()` continue de jouer les sons réels au diapason concert.
  2. **Mode Global (tonalité)** : transpose toutes les pistes mélodiques (et `<harmony>`) en excluant automatiquement les pistes de percussions (`<unpitched>`), avec normalisation enharmonique configurable (`Auto | ♯ | ♭`) et rapport de tessiture enrichi (plage réelle, mesures critiques, test `-8va / 0 / +8va`).
- **Conséquences** : Justesse musicale irréprochable en ensemble, 100 % de la gravure d'origine préservée et confort immédiat sur pupitre.

## ADR-017 : Séparation Gravure Compacte vs Timeline Audio/Timemap Déroulée pour les Reprises et Voltas (`1.` / `2.`)
- **Date** : 2026-12-22
- **Contexte** : Les retours terrain ont révélé qu'une partition comportant une reprise avec crochets `1.` (2 mesures) et `2.` ne sautait pas la boîte `1.` au 2e passage : (1) `MuseScoreParser` consignait `<Spanner type="Volta">` en simple avertissement `VOLTA_APPROX` sans émettre `<barline><ending>` dans le MusicXML ; (2) Verovio `renderToMIDI()` / `renderToTimemap()` sans expansion déroule linéairement les mesures ; (3) l'indexation des mesures dans `index.html` ne dédoublonnait pas les mesures gravées lors des passages multiples.
- **Décision** :
  1. Modéliser et sérialiser intégralement les crochets de reprise (`<Spanner type="Volta">` ↔ `<barline><ending type="start|stop|discontinue" number="..."/>`) dans `ScoreMeasure`, `MuseScoreParser`, `MusicXmlParser` et `MusicXmlSerializer`.
  2. Conserver la **gravure SVG compacte** (non dépliée, avec barres `|: :|` et crochets `1.`/`2.`), mais générer le **MIDI et la `timemap` déroulés** (via l'expansion Verovio / dérouleur de reprises & voltas déterministe) avec correspondance vers les IDs SVG gravés et **dédoublonnage des index de mesures gravées** pour le Tap-to-Seek et les boucles A/B.
- **Conséquences** : Lecture fidèle des reprises et voltas multi-mesures (retour au signe de reprise puis saut automatique de la boîte `1.` vers la boîte `2.`), tout en conservant une partition compacte et des boucles A/B exactes.

## ADR-018 : Gravure Expressive Complète (Liaisons Ties/Slurs, Petites Notes, N-olets, Ornements, Nuances), Préservation des Marqueurs Système & Cache XML Versionné (`cache_v2_`)
- **Date** : 2026-12-22
- **Contexte** : Les retours terrain sur partitions réelles (fanfare multi-voix, cornemuse, trompette, clarinette) ont mis en évidence quatre pertes de fidélité dans le pipeline d'import/filtrage : (1) `MusicXmlSerializer` n'émettait pas `<notations><tied/>` ni les slurs, et `tieStart`/`tieStop` étaient portés par accord plutôt que par note individuelle ; (2) les petites notes (`<acciaccatura/>`, `<appoggiatura/>`, `<grace*/>`), n-olets (`<time-modification>` / `<notations><tuplet/>`), durées `128th`, ornements, articulations et glissandos étaient perdus ou faussaient la durée des mesures ; (3) `MusicXmlPartFilter` supprimait les marqueurs de niveau système portés par `P1` (reprises, voltas, nuances, repères, tempo, Segno/Coda) lors du masquage des autres voix ; (4) les fichiers `.mscz`/`.mscx` déjà mis en cache restaient figés sur l'ancien MusicXML généré.
- **Décision** :
  1. Étendre `ScoreDocument` (`ScoreNote` par note individuelle, `GraceType` à durée `0` tick, `TupletInfo`, slurs, ornements, articulations, glissandos, nuances, soufflets, sauts/repères) et mettre à jour `MuseScoreParser` (MS2/3/4), `MusicXmlParser` et `MusicXmlSerializer` pour produire un MusicXML complet lisible par Verovio (SVG et MIDI).
  2. Dans `MusicXmlPartFilter`, migrer sans doublon les marqueurs système depuis les `<part>` masquées vers la nouvelle première `<part>` visible et préserver les `<direction>` système/partagées lors du filtrage multi-portées `<staff>`.
  3. Versionner le préfixe du cache disque MusicXML (`cache_v2_`) dans `ScoreFileStorage` / `LibraryRepository` pour régénérer automatiquement le XML enrichi depuis les fichiers sources `.mscz`/`.mscx` intacts, sans migration Room ni ré-import manuel.
- **Conséquences** : Gravure et lecture fidèles des liaisons, ornements, petites notes et traits rapides, conservation intégrale des reprises/nuances/repères en vue partie seule et mise à niveau transparente de la bibliothèque existante.

## ADR-019 : Mixer Accordéon avec Visibilité Globale (« Tout afficher / Tout masquer »), Icônes Individuelles par Instrument & Chargement Progressif Verovio
- **Date** : 2026-12-22
- **Contexte** : Sur les grands ensembles (fanfares 12–15 voix), masquer une à une les pistes en conservant des cartes pleines rendait `MixerSheet` verbeux, l'absence de « Tout masquer / Tout afficher » ralentissait l'isolement d'une voix, les 5 icônes génériques par famille ne permettaient pas de distinguer visuellement chaque pupitre, et l'écran blanc `"Loading Verovio..."` pendant l'initialisation WASM donnait l'impression d'un gel.
- **Décision** :
  1. Autoriser le masquage complet des pistes (`setAllTracksVisible`), afficher un état vide non destructif sur `ScoreReaderScreen` (audio préservé), et replier chaque piste masquée en **une seule ligne compacte accordéon** (`~48.dp`) animée (`animateContentSize` + `AnimatedVisibility`).
  2. Créer des icônes vectorielles XML monochromes `24×24 dp` individuelles (`res/drawable/ic_inst_*.xml`) pour chaque profil d'`InstrumentCatalog` (+ Cornemuse & Percussions, avec fallback par famille).
  3. Synchroniser le fond de la `WebView` sur `SheetThemeMode`, céder des frames entre les étapes WASM (`setTimeout(0)` / `requestAnimationFrame`), exposer `ScoreLoadingStage` via `OstinatiBridge.onLoadingStage` et superposer l'overlay Compose thématisé **`ScoreEngravingOverlay`** (portées squelettes animées + barre Limetine + message rassurant > 2,5 s).
- **Conséquences** : Ergonomie pupitre rapide à 1 main sur grands conducteurs, lisibilité immédiate de chaque instrument et disparition complète du flash blanc / doute de freeze au chargement.

## ADR-020 : Percussions Officielles Verovio, Grands Conducteurs 23+ Voix (160 Voix / Headroom Adaptatif), Synchro Bluetooth & Métronome Autonome Natif
- **Date** : 2026-12-22
- **Contexte** : Les retours terrain de la v1.1.0 ont révélé plusieurs axes majeurs : (1) la notation de percussions était sérialisée en `<pitch>` au lieu d'`<unpitched>` + `<midi-unpitched>` 1-based, et la 10e piste mélodique sans `<midi-channel>` recevait le canal 10 ; (2) les grands conducteurs d'harmonie (23+ voix) souffraient d'anacrouses/locations non gérées, de `<transpose>` ignorés après la mesure 1 par Verovio `6.5.0`, de vol de voix (`kMaxVoices = 64`) et de plafonnement `maxInFlight` face à la latence Bluetooth A2DP ; (3) l'ergonomie pupitre bénéficie d'un `RangeSlider` Limetine unique, d'une modale Setlist scrollable, d'une recherche dépliable sur icône Loupe, des contrôles écouteurs AVRCP (`MediaSession`) et d'un métronome autonome `sample-accurate` réutilisant les sons batterie GM de la SoundFont `.sf2` active.
- **Décision** :
  1. Introduire `DrumKitMapping` (portées 1/3/5 lignes, têtes `notehead`, table GM `35..81`), `<midi-unpitched>` 1-based, correction canal 10 auto et invalidation du cache `cache_v3_`.
  2. Étendre `MuseScoreParser` (`<Measure len>`, `<Rest><duration>`, `<location>`, clés octaviées `G8va/G8vb/F8vb`), ajouter `MusicXmlTransposeNormalizer` en pré-traitement pur Kotlin, porter `kMaxVoices` à `160` avec headroom adaptatif (`-15 dB` ≤ 8 pistes → `-20 dB` > 16 pistes), filtrer les CC `Bank Select` parasites et logger `OstinatiHarmonieDiag`.
  3. Relever `maxInFlight` à `0.5 s` + offset fin Bluetooth `-250..+250 ms` dans `SettingsScreen`, unifier la boucle curseur sur `withFrameNanos`, préserver la synchro note-à-note en vue filtrée et pré-rendre `N+1` de façon asynchrone.
  4. Ajouter `OstinatiMediaSessionController` (API 29+ natif) + touches média dans `PedalKeyHandler`, ainsi que le métronome autonome sur un canal virtuel batterie dédié `kMetronomeDrumChannel = kMaxVirtualTracks` (0 octet supplémentaire dans l'APK).
- **Conséquences** : Fidélité complète des percussions et grands conducteurs d'harmonie, latence Bluetooth maîtrisée, zéro dépendance tierce supplémentaire et conformité ELF 16 Ko préservée.

## ADR-021 : Rebranding complet « Ostina » → « Ostinati » (`fr.antoinehory.ostinati`)
- **Date** : 2026-12-22
- **Contexte** : Le nom initial « Ostina » n'était pas disponible ; l'application n'étant pas encore publiée sur Google Play, un rebranding intégral immédiat est sans impact utilisateur et évite toute dette de nommage.
- **Décision** : Renommer intégralement le projet en **Ostinati** : `namespace`/`applicationId` `fr.antoinehory.ostinati`, extension portable `.ostinati` (sans rétro-compatibilité `.ostina`), bibliothèque native `libostinati_audio.so`, pont JNI, service Nearby `fr.antoinehory.ostinati.nearby.v1`, base Room `ostinati.db` / schémas, DataStore `ostinati_preferences`, classes/ressources internes `Ostinati*`, wordmark vectoriel `ic_splash_logo.xml` et assets Play Store.
- **Conséquences** : Identité cohérente de bout en bout (l'emblème adaptatif « O » sans texte reste inchangé). La mise à jour du dépôt GitHub (`crockstylie/Ostinati`) et du dossier local reste à finaliser par l'utilisateur.

## ADR-022 : Alignement immuable Pistes/Audio, Post-processeur MIDI d'expression & Multi-Focus/Multi-Solo DAW (Lot 10)
- **Date** : 2026-12-24
- **Contexte** : Les retours terrain sur 4 partitions réelles (`LabrouettemalienneV2.1.mscz`, `Le_triomphe_du_colosse.mscz`, `Kas ha barh.mscz`, `Rokatanc.mscz`) ont révélé : (1) perte des pistes instrument vides et des accents UTF-8 dans `smf_track_parser.h`, (2) liaisons MuseScore non contiguës produisant des liaisons croisées et des notes supprimées, (3) ignorance des articulations (`staccato`/`accent`/`marcato`) et des `<grace32/>` de cornemuse par Verovio `renderToMIDI()`, (4) lacunes d'icônes percussions (`drum.rototom`, GM `117`), et (5) besoin d'un Multi-Focus / Multi-Solo DAW non destructif.
- **Décision** :
  1. Conserver les pistes `MTrk t >= 1` portant des notes, un `TRACK_NAME` ou un `PROGRAM_CHANGE` ainsi que les séquences UTF-8 valides dans `smf_track_parser.h` ; garder `ScoreDocument.tracks` (expansé) comme source de vérité immuable avec `audioTrackIndex: Int?` explicite.
  2. Nettoyer les liaisons non contiguës/orphelines par partie et par voix dans `MuseScoreParser.sanitizeTies()` (comparaison enharmonique par hauteur MIDI pour préserver les liaisons légitimes `C#` ↔ `Db`) et passer le cache à `cache_v5_`.
  3. Ajouter `domain/playback/MidiExpressionProcessor.kt` (pur Kotlin) post-traitant le SMF Verovio sans déplacer aucun `NOTE_ON` de note principale ni la durée totale (`timemap` bit-exacte) : articulations (ON/OFF dans Réglages, ON par défaut) et ornements brefs de cornemuse `~30 ms` compensés face au tempo.
  4. Faire évoluer `FocusModeState` vers `Set<Int>` additif (faders relatifs conservés en Multi-Focus + compensation $1/\sqrt{N}$, Multi-Solo orthogonal à `TrackMixerState.muted`), avec rétro-compatibilité `PracticePresetCodec`.
- **Conséquences** : Alignement 1:1 fiable sur les grands conducteurs avec pistes tacet, expressivité musicale accrue sans désynchronisation de curseur, mixeur conforme aux standards DAW et conformité ELF 16 Ko préservée.



