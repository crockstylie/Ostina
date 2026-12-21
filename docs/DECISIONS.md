# DECISIONS.md — Journal des Décisions Techniques (ADR) — Ostina

> Ce fichier consigne les arbitrages structurants d'architecture, de moteurs musicaux, d'acoustique, d'ergonomie, de confidentialité et de distribution pour **Ostina**.

---

## ADR-001 : Identité du Projet — « Ostina » (`fr.antoinehory.ostina`) & Licence GNU GPLv3
- **Date** : 2026-12-21
- **Contexte** : Concevoir une alternative open source, ergonomique et 100 % hors-ligne aux lecteurs de partitions lourds ou fermés, compréhensible à l'international dans 5 langues (`en`, `fr`, `de`, `es`, `pt`).
- **Décision** : Nommer l'application **Ostina** (dérivé d'*ostinato*, 6 / 30 car. Play Store), package `fr.antoinehory.ostina`, extension portable `.ostina`, sous licence **GNU GPLv3** (*copyleft* protégeant la communauté contre toute réappropriation fermée, compatible MPL-2.0 et LGPLv3).
- **Conséquences** : Identité forte, mémorable et juridiquement protectrice pour un projet musical libre.

## ADR-002 : Règle d'Or — Découplage Domaine Pur (`ScoreDocument`) vs Moteurs (`ScoreViewportEngine` / `ScoreAudioEngine`)
- **Date** : 2026-12-21
- **Contexte** : La gravure musicale et la synthèse audio sont les deux composants les plus complexes et les plus susceptibles d'évoluer (AlphaTab vs Verovio + TinySoundFont).
- **Décision** : Isoler intégralement le modèle `ScoreDocument`, les parseurs MusicXML & `.mscz/.mscx`, la transposition organologique, le calcul de mix et la gestion de boucles dans `domain/` (Kotlin pur, zéro import moteur ou Android), et placer le rendu et l'audio derrière deux interfaces `ScoreViewportEngine` et `ScoreAudioEngine`. Choisir **AlphaTab + AlphaSynth** pour une V1 rapide, 100 % Kotlin/JVM sans friction NDK (avec support Guitar Pro en bonus), tout en laissant la porte grande ouverte à **Verovio + `tsf.h`** en V2.
- **Conséquences** : Zéro verrouillage technologique, testabilité JVM à 100 % du cœur musical, et validation précoce de la gravure dès la fin du Lot 1.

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

## ADR-008 : Social Maîtrisé 100 % Hors-Ligne (Nearby `P2P_STAR` + `.ostina`, Zéro Cloud, Zéro Play Jeux)
- **Date** : 2026-12-21
- **Contexte** : Offrir le partage de partitions/playlists entre amis et groupes (ouvert/privé, lecture seule/écriture) sans aucun serveur tiers payant, sans compte obligatoire, sans exposition juridique UGC public et avec un usage d'Internet quasi nul.
- **Décision** : Retirer totalement Google Play Jeux et tout backend Cloud/Firebase. S'appuyer exclusivement sur **Google Nearby Connections (`Strategy.P2P_STAR`)** pour les Pupitres Partagés Locaux (PIN 4 chiffres, modes Lecture seule / Collaboratif, Synchro Pupitre, carnet local d'amis de confiance Room) et sur des paquets portables `.ostina` (ZIP) pour le partage hors-session.
- **Conséquences** : Coût d'infrastructure nul, vie privée exemplaire, zéro besoin de modération serveur, fonctionnement garanti en salle de répétition sans réseau.

## ADR-009 : Direction Artistique Minimaliste Obsidienne & Limetine + Thème Partition Indépendant
- **Date** : 2026-12-21
- **Contexte** : Concilier une identité visuelle moderne et sobre (**Obsidienne `#0B0D10` + Limetine `#B4E619` + Plus Jakarta Sans**) avec les habitudes variées des musiciens sur pupitre (scène sombre vs répétition en plein jour).
- **Décision** : Proposer un thème UI Sombre (défaut) / Clair / Système, et **dissocier explicitement** le thème de rendu de la partition (**Papier classique** vs **Nuit inversé**), accessible en 1 tap depuis le lecteur.
- **Conséquences** : Lisibilité optimale sur pupitre dans toutes les conditions d'éclairage et économie d'énergie sur écrans OLED.

## ADR-010 : Optimisation R8 Globale sans `packageScope` Partiel
- **Date** : 2026-12-21
- **Contexte** : Sous AGP 9, restreindre l'optimisation R8 via un `packageScope` partiel provoque des crashs Release ART (`IllegalAccessError` sur `kotlin.sequences.*`).
- **Décision** : Activer l'optimisation R8 globale (`optimization { enable = true }`) en Release sans restriction `packageScope`, conserver `EdgeToEdge.enable*` + règles `kotlinx.serialization` / `alphaTab` dans `app/src/main/keepRules/rules.keep`, et contraindre `androidx.fragment:fragment:1.9.1+`.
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
- **Décision** : Soumettre 3 à 5 suggestions ciblées avant de coder chaque Lot, et intégrer le modèle `InfoScreen` (Antoine « Crock » Hory, `antoinehory.fr`, `contact@antoinehory.fr`, `paypal.me/kuroku`, notation 5 ⭐, 6 icônes réseaux sociaux) enrichi de la mention de licence **GNU GPLv3** et des crédits open source (AlphaTab, SoundFont, Plus Jakarta Sans).
- **Conséquences** : Qualité homogène sur l'ensemble du catalogue et conformité open source transparente.
