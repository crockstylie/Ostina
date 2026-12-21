# MUSIC_ENGINES_SPEC.md — Spécification Technique des Moteurs Musicaux, Audio & Nearby (Ostina)

> Référentiel technique détaillé pour les 5 briques les plus complexes d'**Ostina** :
> 1. Import MusicXML & convertisseur MuseScore (`.mscz` / `.mscx` v3 & v4)
> 2. Catalogue organologique (`InstrumentCatalog`), Transposition & Contrôle de Tessiture
> 3. Mixer acoustique logarithmique & Focus 1 clic ($1/\sqrt{N}$)
> 4. Contrat `ScoreViewportEngine` / `ScoreAudioEngine` (V1 AlphaTab + AlphaSynth, V2 Verovio + `tsf.h`)
> 5. Paquets portables `.ostina` & Protocole Social Hors-Ligne Nearby (`P2P_STAR`)

---

## 1. Pipeline d'Import : MusicXML & MuseScore (`.mscz` / `.mscx` v3 & v4)

### 1.1. Formats supportés en V1

| Extension | Type | Traitement dans Ostina |
| :--- | :--- | :--- |
| `.musicxml`, `.xml` | MusicXML brut (partwise / timewise) | Parse vers `ScoreDocument` + stockage MusicXML canonique |
| `.mxl` | Archive ZIP MusicXML compressée | Lecture de `META-INF/container.xml` → extraction `.musicxml` → parse `ScoreDocument` |
| `.mscx` | Projet XML MuseScore non compressé (v3 & v4) | Parseur `MuseScoreParser` (Kotlin pur) → `ScoreDocument` → export MusicXML canonique |
| `.mscz` | Archive ZIP MuseScore (v3 & v4) | Extraction du fichier `*.mscx` interne → `MuseScoreParser` → `ScoreDocument` → MusicXML canonique |
| `.gp3`, `.gp4`, `.gp5`, `.gpx`, `.gp` | Guitar Pro (bonus natif AlphaTab) | Stockage direct + lecture métadonnées/pistes via adaptateur AlphaTab |
| `.ostina` | Paquet portable Ostina (ZIP) | Extraction de la partition + restauration `PracticePreset` (mix, focus, boucles, transposition) |

### 1.2. Spécificités Critiques du Convertisseur MuseScore (`MuseScoreParser.kt`)

Un fichier `.mscz` est un ZIP contenant un fichier `.mscx` XML (référencé dans `META-INF/container.xml` ou premier `*.mscx` à la racine). Le parseur Kotlin pur (`XmlPullParser` ou parseur SAX/DOM JVM standard `javax.xml.parsers` pour rester 100 % sans dépendance Android) doit gérer **explicitement** les différences entre MuseScore 3 (`version="3.xx"`) et MuseScore 4 (`version="4.xx"`) :

1. **Structure générale** :
   - `<museScore version="...">` → `<Score>` → `<Part>` (métadonnées instrument, `<Staff id="1">`, `<Instrument>`, `<Channel><program value="..."/>`) puis `<Staff id="1">` contenant la séquence des `<Measure>`.
   - En MuseScore 4, certaines propriétés sont regroupées différemment (`<KeySig><concertKey>` en MS4 vs `<KeySig><accidental>` en MS3). Supporter les deux balises avec fallback propre.
2. **Conversion Tonal Pitch Class (`<tpc>`) — CRITIQUE pour l'orthographe musicale** :
   - MuseScore encode chaque note avec `<pitch>` (note MIDI `0..127`) **et** `<tpc>` (Tonal Pitch Class, entier de `-1` à `33`) qui conserve l'enharmonie exacte (`Do#` vs `Réb`).
   - Table de correspondance canonique `TPC -> (Step, Alter)` (basée sur la quinte : `tpc = 14` est `C` naturel) :
     - `6..12` = double bémols (`Fbb, Cbb, Gbb, Dbb, Abb, Ebb, Bbb` → `alter = -2`)
     - `7` (`Cbb`) .. `13` (`Fb` = `6`..`12` selon base `-1 = Fbb`) — **Formule mathématique exacte de MuseScore** :
       - `tpc = 14` → `C` (`alter = 0`)
       - `stepIndexInFifths = tpc - 14` (`0 = C, +1 = G, +2 = D, +3 = A, +4 = E, +5 = B, -1 = F`)
       - Plus simplement, utiliser la table de lookup explicite MuseScore officielle :
         - `-1..5` : `Fbb, Cbb, Gbb, Dbb, Abb, Ebb, Bbb` (`alter = -2`)
         - `6..12` : `Fb, Cb, Gb, Db, Ab, Eb, Bb` (`alter = -1`)
         - `13..19` : `F, C, G, D, A, E, B` (`alter = 0`)
         - `20..26` : `F#, C#, G#, D#, A#, E#, B#` (`alter = +1`)
         - `27..33` : `F##, C##, G##, D##, A##, E##, B##` (`alter = +2`)
   - **Calcul de l'octave exacte** depuis `(midiPitch, step, alter)` :
     $$\text{octave} = \left\lfloor \frac{\text{midiPitch} - \text{alter} - \text{semitoneOfNaturalStep}(\text{step})}{12} \right\rfloor - 1$$
     *(Vérification : `C4` = MIDI 60, `step = C (0)`, `alter = 0` → `60 / 12 - 1 = 4`. `B#3` = MIDI 60, `step = B (11)`, `alter = +1` → `(60 - 1 - 11) / 12 - 1 = 48/12 - 1 = 3`. `Cb4` = MIDI 59, `step = C (0)`, `alter = -1` → `(59 - (-1) - 0) / 12 - 1 = 4`.)*
3. **Rythme, Voix & Tempo** :
   - `<Measure>` contient 1 à 4 balises `<voice>`.
   - `<Chord>` contient `<durationType>` (`measure`, `whole`, `half`, `quarter`, `eighth`, `16th`, `32nd`, `64th`), optionnel `<dots>`, `<Tuplet>` (`<normalNotes>`, `<actualNotes>`), et 1+ `<Note>`.
   - `<Rest>` avec `<durationType>measure</durationType>` génère un silence de mesure complète calculé sur la signature rythmique active (`divisions * 4 * sigN / sigD`).
   - `<Tempo><tempo>` en MuseScore est exprimé en **noires par seconde** (`BPM = round(tempoValue * 60.0)`). Ex. `2.0` → `120 BPM`.
4. **Reprises, Sections & Nuances** :
   - `<startRepeat/>`, `<endRepeat>`, `<Spanner type="Volta">` (crochets 1./2.), `<RehearsalMark><text>` (extraits dans `ScoreDocument.sections` pour la sélection de boucles en 1 tap !), `<Dynamic><subtype>` (`pp..ff`), `<Spanner type="Tie">`.
5. **Résilience (Zéro crash sur élément exotique)** :
   - Tout élément non reconnu ou ornement complexe est ignoré proprement et consigné dans `List<ImportWarning>` (affiché discrètement dans un badge « Détails d'import » si non vide).

---

## 2. Transposition Organologique & Contrôle de Tessiture (`domain/music/`)

### 2.1. Modèle Mathématique de Transposition

Chaque instrument dans `InstrumentCatalog` est défini par :
- `id: String` (ex. `"tuba_c"`, `"euphonium_bb_treble"`, `"euphonium_bb_bass_concert"`)
- `writtenOffsetSemitones: Int` : nombre de demi-tons ajoutés au **son réel (concert)** pour obtenir la **note écrite**.
- `writtenOffsetDiatonic: Int` : nombre de degrés diatoniques correspondants (garantit l'orthographe juste : une 2de majeure = `+2` demi-tons / `+1` degré, jamais une 3ce diminuée !).
- `defaultClef: ClefType` (`TREBLE`, `BASS`, `ALTO`, `TENOR`, `TREBLE_8VB`)
- `comfortRangeMidi: IntRange` (tessiture de jeu confortable, en **sons réels MIDI**)
- `extremeRangeMidi: IntRange` (tessiture jouable mais exigeante, en **sons réels MIDI**)

### 2.2. Catalogue Organologique de Référence (`InstrumentCatalog.kt`)

| Instrument | Convention d'écriture | `writtenOffsetSemitones` | `writtenOffsetDiatonic` | Décalage armure (quintes) | Clé par défaut | Tessiture confortable (MIDI concert) |
| :--- | :--- | :-: | :-: | :-: | :---: | :---: |
| **Piano / Ut (Concert)** | Ut (sons réels) | `0` | `0` | `0` | Sol / Fa | `21..108` (`A0..C8`) |
| **Tuba en Ut** | Ut (sons réels) | `0` | `0` | `0` | Fa (`BASS`) | `29..58` (`F1..Bb3`) |
| **Tuba en Sib (Clé de Sol)** | Sib (transposé 16e maj) | `+26` | `+15` | `+2` | Sol (`TREBLE`) | `27..55` (`Eb1..G3`) |
| **Euphonium / Baryton Sib (Clé de Sol)** | Sib (tradition fanfare/harmonie FR & UK) | `+14` | `+8` | `+2` | Sol (`TREBLE`) | `46..70` (`Bb2..Bb4`) |
| **Euphonium / Baryton (Clé de Fa Ut)** | Ut (sons réels) | `0` | `0` | `0` | Fa (`BASS`) | `46..70` (`Bb2..Bb4`) |
| **Trombone (Clé de Fa Ut)** | Ut (sons réels) | `0` | `0` | `0` | Fa (`BASS`) | `40..67` (`E2..G4`) |
| **Trompette / Cornet en Sib** | Sib | `+2` | `+1` | `+2` | Sol (`TREBLE`) | `54..82` (`F#3..Bb5`) |
| **Trompette en Ut** | Ut | `0` | `0` | `0` | Sol (`TREBLE`) | `55..84` (`G3..C6`) |
| **Cor d'harmonie en Fa** | Fa | `+7` | `+4` | `+1` | Sol (`TREBLE`) | `48..77` (`C3..F5`) |
| **Saxhorn Alto / Cor en Mib** | Mib | `+9` | `+5` | `+3` | Sol (`TREBLE`) | `51..75` (`Eb3..Eb5`) |
| **Clarinette en Sib** | Sib | `+2` | `+1` | `+2` | Sol (`TREBLE`) | `50..89` (`D3..F6`) |
| **Saxophone Soprano Sib** | Sib | `+2` | `+1` | `+2` | Sol (`TREBLE`) | `56..84` (`Ab3..C6`) |
| **Saxophone Alto Mib** | Mib | `+9` | `+5` | `+3` | Sol (`TREBLE`) | `49..80` (`Db3..Ab5`) |
| **Saxophone Ténor Sib** | Sib | `+14` | `+8` | `+2` | Sol (`TREBLE`) | `44..75` (`Ab2..Eb5`) |
| **Saxophone Baryton Mib** | Mib | `+21` | `+12` | `+3` | Sol (`TREBLE`) | `37..68` (`Db2..Ab4`) |
| **Flûte traversière (Ut)** | Ut | `0` | `0` | `0` | Sol (`TREBLE`) | `60..96` (`C4..C7`) |
| **Flûte à bec Soprano (Ut)** | Ut (sonne 8va) | `-12` | `-7` | `0` | Sol (`TREBLE`) | `72..96` (`C5..C7`) |
| **Flûte à bec Sopranino (Fa)** | Fa (sonne 8va) | `-12` | `-7` | `0` | Sol (`TREBLE`) | `77..101` (`F5..F7`) |
| **Flûte à bec Alto (Fa)** | Ut (sons réels, doigté Fa) | `0` | `0` | `0` | Sol (`TREBLE`) | `65..89` (`F4..F6`) |
| **Violon / Vielle à roue / Hautbois** | Ut | `0` | `0` | `0` | Sol (`TREBLE`) | `55..93` (`G3..A6`) |
| **Alto (Cordes)** | Ut | `0` | `0` | `0` | Ut 3 (`ALTO`) | `48..81` (`C3..A5`) |
| **Violoncelle / Basson** | Ut | `0` | `0` | `0` | Fa (`BASS`) | `36..69` (`C2..A4`) |
| **Accordéon Diatonique (Sol/Do)** | Ut (sons réels) | `0` | `0` | `0` | Sol (`TREBLE`) | `55..88` (`G3..E6`) |
| **Guitare (Ut)** | Ut (sonne 8vb) | `+12` | `+7` | `0` | Sol (`TREBLE_8VB`) | `40..76` (`E2..E5`) |
| **Voix (Soprano / Alto / Ténor / Basse)** | Ut | `0` | `0` | `0` | Sol / Sol 8vb / Fa | Profils SATB dédiés |

### 2.3. Cas d'École Obligatoire dans les Tests Unitaires

- **Conversion « Partition Tuba en Ut (Clé de Fa) → Euphonium en Sib (Clé de Sol) »** :
  - `deltaSemitones = target.writtenOffsetSemitones - source.writtenOffsetSemitones = +14 - 0 = +14` (9e majeure ascendante).
  - `deltaDiatonic = +8`.
  - Changement de clé : `BASS` → `TREBLE`.
  - Armure : `+2` quintes (ex. Sib majeur `-2` → Do majeur `0`).
  - **Vérification tessiture** : si le Tuba descend en `F1..Bb1` (MIDI `29..34`), ces notes sont sous `comfortRangeMidi` de l'Euphonium (`46..70`) → `TessituraReport` signale `notesBelowComfort > 0` et suggère automatiquement `recommendedOctaveShift = +1` (`+8va`, bouton en 1 tap).
- **Normalisation Enharmonique (`PitchMath.kt`)** :
  - L'armure cible `targetFifths` est ramenée dans `[-6, +6]` (si `targetFifths > 6`, soustraire `12` quintes et ajuster le décalage diatonique de `-1` ; si `< -6`, ajouter `12` et ajuster de `+1`).
  - Exemple : transposer une partition en `Si majeur (+5)` de `+2` demi-tons (`+2` quintes → `+7` Do# majeur) est automatiquement normalisé en **Réb majeur (`-5`)**, plus lisible pour le musicien.

---

## 3. Mixer Acoustique & « Focus 1 Clic » (`domain/mixer/MixerGainCalculator.kt`)

### 3.1. Courbe Logarithmique de Fader

Pour un slider UI `slider01 ∈ [0.0f, 1.0f]` :
- Si `slider01 <= 0.001f` → `gain = 0.0f` (`-∞ dB`).
- Sinon :
  $$\text{dB}(\text{slider01}) = -48.0 \cdot (1.0 - \text{slider01}) \quad \Longrightarrow \quad g_{\text{user}} = 10^{\text{dB}/20}$$
- Ainsi : `1.0f` = `0 dB` (`1.0`), `0.75f` = `-12 dB` (`0.251`), `0.50f` = `-24 dB` (`0.063`), `0.0f` = silence total.

### 3.2. Formule Acoustique du Mode « Focus 1 Clic » (Compensation d'Énergie $1/\sqrt{N}$)

En audio multi-pistes, $N$ sources non corrélées de même niveau somment leur énergie en $+10\log_{10}(N)\text{ dB}$. Un gain naïf de `20 %` (`-14 dB`) par piste fait remonter un ensemble de 10 pistes de fond à `-4 dB`, étouffant la voix travaillée.

**Formule imposée dans `MixerGainCalculator.computeEffectiveGains(...)` :**
- Soit $k$ la piste en mode **Focus** (`FocusModeState.Focus(trackIndex = k, duckDb = -14.0f)`).
- Soit $N$ le nombre d'autres pistes actives (non mutées et `slider01 > 0`).
- **Piste $k$ (Focus)** : $g_{\text{eff}, k} = 1.0$ (`0 dB`, pleine présence — même si le fader utilisateur était plus bas, Focus la remonte immédiatement au premier plan).
- **Chaque autre piste active $i \neq k$** :
  $$G_{\text{bg, dB}} = \text{duckDb} - 10 \cdot \log_{10}(\max(1, N))$$
  $$g_{\text{eff}, i} = g_{\text{user}, i} \cdot \frac{10^{\text{duckDb}/20}}{\sqrt{\max(1, N)}}$$
- **Vérification numérique (`duckDb = -14 dB`, faders fond à `1.0`)** :
  - $N = 1$ autre piste : `-14.0 dB` (`0.1995`) → somme fond = `-14.0 dB`.
  - $N = 4$ autres pistes : `-20.0 dB` (`0.0998`) par piste → somme énergétique = `-14.0 dB`.
  - $N = 10$ autres pistes : `-24.0 dB` (`0.0631`) par piste → somme énergétique = `-14.0 dB`.
- **Cycle du bouton Focus sur la piste $k$** :
  - Tap 1 : `Focus(k)` (piste $k$ à `0 dB`, fond compensé à `duckDb`).
  - Tap 2 (ou bouton `Solo`) : `Solo(k)` (piste $k$ à `0 dB`, toutes les autres à `0.0f`).
  - Tap 3 : `None` (retour aux réglages de faders individuels).

---

## 4. Contrats Découplés `ScoreViewportEngine` & `ScoreAudioEngine`

### 4.1. Interfaces Kotlin Pures (`domain/playback/`)

```kotlin
interface ScoreViewportEngine {
    val layoutReady: StateFlow<Boolean>
    val measureBounds: StateFlow<List<MeasureHitBox>>
    fun loadMusicXml(xml: String, displayOptions: ScoreDisplayOptions)
    fun loadRawFile(bytes: ByteArray, extension: String, displayOptions: ScoreDisplayOptions)
    fun setTheme(sheetTheme: SheetThemeMode, accentArgb: Int)
    fun setZoom(scale: Float)
    fun setHighlightedLoop(range: LoopRange?)
    fun scrollToMeasure(measureIndex: Int, smooth: Boolean = true)
    fun updateCursorTick(tick: Long)
}

interface ScoreAudioEngine {
    /** Horloge maître sample-accurate lue à 60 fps par Compose sans bloquer l'audio. */
    val currentTickAtomic: AtomicLong
    val playbackState: StateFlow<PlaybackStatus>
    val durationTicks: StateFlow<Long>
    fun loadSoundFont(sf2Bytes: ByteArray): Result<Unit>
    fun play()
    fun pause()
    fun stop()
    fun seekToTick(tick: Long)
    fun setTempoRatio(ratio: Float) // 0.25f .. 2.00f sans changement de hauteur
    fun setMetronomeVolume(volume01: Float)
    fun setCountInBars(bars: Int) // 0, 1 ou 2
    fun setLoopTicks(startTick: Long?, endTick: Long?)
    fun applyTrackGains(effectiveGains: Map<Int, TrackAudioCommand>)
    fun release()
}
```

### 4.2. Implémentation V1 (AlphaTab + AlphaSynth) & Stratégie SoundFont

- **Dépendance** : `net.alphatab:alphaTab-android` (Maven Central, Kotlin/JVM pur, zéro C++/NDK).
- **SoundFont par défaut** : embarquer une `.sf2` General MIDI libre légère (~3 à 6 Mo, ex. `TimGM6mb.sf2` ou équivalent libre vérifié licence) dans `app/src/main/assets/soundfonts/default_gm.sf2` → fonctionnement 100 % offline dès le premier lancement et APK < 15 Mo.
- **Import `.sf2` utilisateur (V1)** : sélecteur SAF (`*/*` filtré sur extension `.sf2` + vérification en-tête RIFF `RIFF....sfbk` dans les 12 premiers octets !), copie asynchrone sur `Dispatchers.IO` dans `context.filesDir/soundfonts/`, sélection dans `SettingsScreen` et réinitialisation 1 clic vers la SoundFont embarquée.

### 4.3. Chemin de Migration V2 (Verovio + TinySoundFont `tsf.h`)

Si les limites de gravure d'AlphaTab sont atteintes sur des répertoires complexes (polyphonie dense, reprises complexes, notation ancienne), la V2 n'implique qu'un nouveau dossier `data/engine/verovio/` :
1. `VerovioViewportEngine` : compilation NDK de Verovio (LGPLv3) produisant SVG + `renderToTimemap()`, rendu avec police SMuFL *Leipzig*/*Bravura* et mapping direct vers `List<MeasureHitBox>`.
2. `TinySoundFontAudioEngine` : `tsf.h` (MIT) + `AudioTrack` en mode streaming `512` échantillons à `48 kHz` (`10,67 ms/bloc`) + métronome PCM Kotlin + limiteur doux `tanh` en sortie master, exposant le même `AtomicLong currentTickAtomic`.

---

## 5. Paquets Portables `.ostina` & Social Hors-Ligne Nearby (`P2P_STAR`)

### 5.1. Format de Paquet Portable `.ostina` (ZIP)

Une archive `.ostina` (extension enregistrée dans l'`AndroidManifest.xml` pour ouverture directe) contient :
- `manifest.json` (`schemaVersion = 1`, `type = "SCORE" | "PLAYLIST"`, métadonnées titre/compositeur/groupe, `PracticePreset` JSON incluant mix, focus, tempo, transposition et boucles nommées).
- `scores/<uuid>.musicxml` (ou format source `.mscz` / `.gp*` original conservé en parallèle).

### 5.2. Protocole Nearby Connections (`fr.antoinehory.ostina.nearby.v1`)

- **Stratégie** : `Strategy.P2P_STAR` (hôte autoritaire jusqu'à 7–8 pupitres autour de lui en répétition).
- **Contrôle d'accès & Droits** :
  - **Visibilité** : `OPEN` (connexion directe en répétition) ou `PIN_PROTECTED` (PIN Limetine à 4 chiffres généré par l'hôte).
  - **Permissions** :
    - `READ_ONLY_CONDUCTOR` (*Mode Chef / Lecture seule*) : seul l'hôte envoie des partitions/setlists et pilote la Synchro Pupitre.
    - `COLLABORATIVE_READ_WRITE` (*Mode Collaboratif / Écriture*) : tout membre accepté peut pousser une partition ou un preset de boucle dans la session commune.
  - **Amis de confiance (`TrustedPeerEntity`)** : chaque appareil génère un `localPeerUuid` stocké dans DataStore (zéro identifiant matériel sensible) ; après un premier échange accepté, l'utilisateur peut marquer le musicien comme « Ami de confiance » pour approbation rapide lors des répétitions suivantes.
- **Types de Payloads** :
  - `Payload.fromBytes` (JSON `kotlinx.serialization`) : `HandshakeHello`, `PinChallenge`, `PinResponse`, `RoomPolicyUpdate`, `StandSyncCommand` (`scoreSha256`, `measureIndex`, `loopRange`, `tempoRatio`), `TransferAnnouncement`.
  - `Payload.fromFile` : transfert fiable avec barre de progression des archives `.ostina` (partition ou setlist complète).
