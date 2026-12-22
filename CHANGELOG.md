# 📋 Changelog — Ostina

Toutes les modifications notables apportées à ce projet sont documentées dans ce fichier.
Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/).

---

## [Unreleased] - Lot 1 Clôturé (Domaine Pur, Verovio 6.5.0 Offline Paginé & TinySoundFont/AAudio 16 Ko)
- **Socle Android & Direction Artistique** : Projet `fr.antoinehory.ostina` (SDK 37, AGP 9.5.3, Kotlin 2.2.10, R8 global `ADR-010`, règles R8 JNI & `@JavascriptInterface`), thème **Obsidienne & Limetine (`#B4E619`)** Sombre/Clair, polices OFL **Plus Jakarta Sans** (4 graisses + `tnum`), icône adaptative XML, Splash Screen Android 12+ et SoundFont libre **`TimGM6mb.sf2`** (5,9 Mo, GPLv2).
- **Domaine Musical Pur Kotlin (`domain/`)** :
  - `ScoreDocument`, `MusicXmlParser` (propagation `divisions`, clé initiale stable en `partwise` & `timewise`, `<sound tempo>` direct, `<unpitched>`).
  - `ScoreArchiveExtractor` (`.mxl`/`.mscz`, protection Zip Slip, limite 25 Mo).
  - `MuseScoreParser` (MuseScore 3 & 4, `DIVISIONS = 480` exact pour 32nd/64th/pointées/triolets/quintolets, table TPC complète, multi-portées `<Part>`, fallback `<VBox>` titre/compositeur, liaisons `<Spanner type="Tie">`, détection percussions & saut du canal 10).
  - `MusicXmlSerializer` (émission `<backup>` obligatoire entre voix multiples).
  - **Tests unitaires JVM : 16/16 verts** (suppression `ExampleUnitTest.kt`, ajout `ScoreArchiveExtractorTest`, non-régression sur les 4 partitions `sample_scores/*.xml` + vrai fichier `.mscz` MuseScore 4 `05_musescore4_piano_polyphony.mscz`).
- **Moteur Gravure & Synchro Verovio `6.5.0` (100 % Hors-Ligne)** :
  - Embarqué via `androidx.webkit:webkit:1.18.0` / `WebViewAssetLoader` (`blockNetworkLoads = true`, zéro permission `INTERNET`).
  - **Pagination progressive fenêtrée** (`IntersectionObserver` + `getPageWithElement`, éviction ±8 pages au-delà de 12 pages, normalisation des IDs de reprises `-rend\d+`), extraction unique `renderToMIDI()` + `renderToTimemap()`, bascule instantanée Papier/Nuit CSS, curseur Limetine 60 fps (`O(log M)`), auto-scroll anticipé et Tap-to-Seek.
- **Moteur Audio Natif C/C++17 (`libostina_audio.so` — NDK r28c / CMake `3.31.6`, 16 Ko)** :
  - **TinySoundFont (`tsf.h`, MIT)** + **TinyMidiLoader (`tml.h`, ZLIB)** + parseur SMF `MTrk` (`smf_track_parser.h`) + **AAudio** (`-O3`, **sans `-ffast-math`**).
  - Mapping **1 piste musicale `MTrk` → 1 canal virtuel `tsf.h`** (0-based jusqu'à 64 pistes, piste méta/tempo `MTrk 0` ignorée).
  - Headroom **`-15.0 dB`**, plafond **64 voix**, **soft-clipper transparent** linéaire jusqu'à `0.75f` (compression douce `0.75..0.98f`), `AAUDIO_PERFORMANCE_MODE_NONE` avec buffer `burst × 4` (borné à la capacité), panoramique `tsf_channel_set_pan` branché, sous-blocs 64 frames et `memset` systématique.
  - Cycle de vie batterie complet : flux AAudio paresseux, `AudioFocus` (`AUDIOFOCUS_GAIN`), `ACTION_AUDIO_BECOMING_NOISY` (casque débranché), pause sur `ON_STOP` et reconnexion auto `AAUDIO_ERROR_DISCONNECTED`.
  - Télémétrie hors thread audio **`OstinaAudioDiag`** validée sur *Joplin Elite Syncopations* (`xRunCount = 0`, `maxPeakBeforeLimiter = 0.131..0.221`).
- **Build & Conformité Release** :
  - **APK Release (R8 global)** : `11,33 Mo` | **AAB Release (`bundleRelease`)** : `11,65 Mo`.
  - **Alignement ELF 16 Ko (`0x4000`)** confirmé sur tous les segments `LOAD` des 7 `.so` Release (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
