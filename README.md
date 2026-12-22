# 🎵 Ostinati

**Ostinati** est un compagnon de répétition musicale et lecteur de partitions Android **open source (GNU GPLv3)**, **100 % hors-ligne**, sans publicité et sans serveur tiers — pensé pour être plus simple, plus rapide et plus pratique sur pupitre au quotidien.

---

## ✨ Fonctionnalités principales (V1)

### 🎼 Import Multi-Formats & Bibliothèque Organisée
* **Import direct** de fichiers **MusicXML** (`.musicxml`, `.xml`, `.mxl`), **MuseScore 3 & 4** (`.mscz`, `.mscx`) et paquets portables **`.ostinati`**.
* **Bibliothèque & Setlists** : filtrage par **Groupes/Tags** (*Fanfare*, *Médiéval*, *Perso*…), création de **Playlists / Setlists** ordonnées et enchaînement rapide sur pupitre.
* **Mémorisation par partition** : chaque partition conserve son propre mix, sa piste Focus, son tempo, ses boucles nommées et sa transposition.

### 🎚️ Mixer Acoustique « Focus 1 Clic » & Audio Haute Précision
* **Focus 1 clic** : met instantanément votre voix au premier plan (`0 dB`) et abaisse toutes les autres voix en fond de manière homogène grâce à une courbe logarithmique (dB) et une **compensation automatique d'énergie ($1/\sqrt{N}$)** — aussi naturel à 2 voix qu'à 15 pupitres. Un second tap bascule en **Solo pur**.
* **Horloge audio `sample-accurate`** : le moteur audio reste maître du temps pour zéro décrochage.
* **SoundFont hybride** : banque General MIDI libre embarquée pour jouer immédiatement hors-ligne, + **import libre de votre propre SoundFont (`.sf2`)** dès la V1.

### 🔁 Entraînement en Boucle & Transposition Intelligente
* **Boucles A/B instinctives** : sélection mesure à mesure, par repère de section (`A`, `B`, `Refrain`) ou morceau entier, avec **Boucle progressive** (ex. `70 % → 100 %` par paliers de `+5 %`).
* **Tempo à la volée (`25 %..200 %`)**, **Métronome** intégré et **Décompte (Count-in)** 1 ou 2 mesures.
* **Transposition Helper organologique** : décalage libre `±12` demi-tons ou assistant *« Partition écrite pour [X] → Je joue sur [Y] »* (ex. Tuba en Ut clé de Fa → Euphonium en Sib clé de Sol), avec changement de clé, armure enharmonique propre, **alerte de tessiture** et correction `±8va` en 1 clic.

### 🎛️ Confort Pupitre & Partage Local Hors-Ligne
* **Direction Artistique Minimaliste** : thème Sombre **Obsidienne & Limetine (`#B4E619`)** ou Clair, avec **thème de partition indépendant** (**Papier classique** ou **Nuit inversé**).
* **Mode Scène** : maintien d'écran allumé (`keepScreenOn`) avec dimming batterie intelligent, verrou anti-touche et **support natif des pédales tourne-page Bluetooth**.
* **Pupitre Partagé Local (Google Nearby Connections)** : partagez une partition ou une Setlist complète en répétition sans Internet (salon Ouvert ou Privé par PIN à 4 chiffres, mode **Lecture seule / Chef** ou **Collaboratif**, **Synchro Pupitre** optionnelle et carnet local d'amis de confiance).
* **5 langues intégrées** : Anglais (`en`), Français (`fr`), Allemand (`de`), Espagnol (`es`), Portugais (`pt`).

---

## 🛠️ Stack Technique

* **Package / Application ID** : `fr.antoinehory.ostinati`
* **Licence** : GNU General Public License v3.0 (`GNU GPLv3`)
* **Langage & Natif** : Kotlin `2.2.10` (`jvmTarget = 11`) + C/C++17 (Android NDK / CMake aligné 16 Ko `-Wl,-z,max-page-size=16384`)
* **UI** : Jetpack Compose (Material 3, BOM `2026.02.01`), Edge-to-Edge, `core-splashscreen`, police *Plus Jakarta Sans*.
* **Architecture** : Clean Architecture + MVVM (`domain` Kotlin pur découplé des moteurs `ScoreViewportEngine` & `ScoreAudioEngine`)
* **Moteurs V1** : **Verovio** (LGPLv3, gravure vectorielle SVG SMuFL + MIDI + `timemap` 100 % hors-ligne) + **TinySoundFont (`tsf.h`) / TinyMidiLoader (`tml.h`) / AAudio** en C/C++ natif aligné 16 Ko + SoundFont libre **`TimGM6mb.sf2`** (GPLv2).
* **Persistance** : Room (`2.8.5`, KSP `2.3.13`) + DataStore (`1.3.0`)
* **Proximité locale (optionnel)** : Google Nearby Connections (`P2P_STAR`, zéro Internet).

---

## 🚀 Compilation, Tests & Générateur d'Assets Play Store

### Prérequis
* **Android Studio** (Meerkat ou plus récent)
* **JDK 17+**
* **Android SDK 37** (`minSdk = 29` / Android 10+)

### Commandes Gradle
```bash
# Compiler l'APK de debug
./gradlew :app:assembleDebug

# Lancer tous les tests unitaires JVM (parseurs MusicXML/.mscz, transposition, mixer, boucles, Nearby loopback)
./gradlew :app:testDebugUnitTest

# Générer à la volée tous les assets Play Store
# (icône 512x512, bannière 1024x500, screenshots 5 langues, PLAY_STORE.md, RELEASE_NOTES_PLAY_CONSOLE.txt)
./gradlew :app:generatePlayStoreAssets

# Compiler le bundle Release optimisé R8
./gradlew :app:bundleRelease
```

---

## 🔒 Confidentialité & Open Source

**Ostinati** est **100 % utilisable hors-ligne**, sans publicité, sans compte, sans Firebase et sans aucun service cloud payant. Consultez la [Politique de Confidentialité](POLITIQUE_DE_CONFIDENTIALITE.md).

---

## 👤 Auteur

Développé par **Antoine « Crock » Hory**
* 🌐 Site web : [antoinehory.fr](https://antoinehory.fr)
* 📧 Contact : [contact@antoinehory.fr](mailto:contact@antoinehory.fr)
* ☕ Soutenir le projet : [PayPal.me/kuroku](https://paypal.me/kuroku)
