# 📋 Changelog — Ostina

Toutes les modifications notables apportées à ce projet sont documentées dans ce fichier.
Le format est basé sur [Keep a Changelog](https://keepachangelog.com/fr/1.0.0/).

---

## [Unreleased] - Initialisation des Sources de Vérité
- Définition complète de l'architecture et des sources de vérité (`AGENTS.md`, `docs/ARCHITECTURE.md`, `docs/MUSIC_ENGINES_SPEC.md`, `docs/CODING_STANDARDS.md`, `docs/DECISIONS.md`, `docs/ROADMAP.md`, `README.md`, `PLAY_STORE.md`, `POLITIQUE_DE_CONFIDENTIALITE.md`).
- Spécification du socle découplé `ScoreDocument` + parseurs MusicXML & MuseScore (`.mscz/.mscx` v3/v4) derrière `ScoreViewportEngine` et `ScoreAudioEngine` (V1 AlphaTab + AlphaSynth, V2-ready Verovio + `tsf.h`).
- Spécification du Mixer acoustique logarithmique avec Focus 1 clic compensé en énergie ($1/\sqrt{N}$), de la SoundFont hybride (`.sf2` embarquée + import libre), du Transposition Helper organologique avec contrôle de tessiture (`±8va`), des boucles A/B progressives, de la bibliothèque/setlists Room, du confort pupitre (pédales Bluetooth, thème Papier/Nuit) et du partage local hors-ligne Google Nearby Connections (`P2P_STAR`).
- Identité **Ostina** (`fr.antoinehory.ostina`), licence **GNU GPLv3**, direction artistique **Obsidienne & Limetine (`#B4E619`)**, 5 langues (`en`, `fr`, `de`, `es`, `pt`) et générateur automatisé Play Store.
