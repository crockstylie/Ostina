# MUSIC_ENGINES_SPEC.md — Spécification Technique des Moteurs Musicaux, Audio & Nearby (Ostinati)

> Référentiel technique détaillé pour les 5 briques les plus complexes d'**Ostinati** :
> 1. Import MusicXML & convertisseur MuseScore (`.mscz` / `.mscx` v3 & v4)
> 2. Catalogue organologique (`InstrumentCatalog`), Transposition & Contrôle de Tessiture
> 3. Mixer acoustique logarithmique & Focus 1 clic ($1/\sqrt{N}$)
> 4. Contrat `ScoreViewportEngine` / `ScoreAudioEngine` (**Verovio** SVG SMuFL + `timemap` 100 % offline & **TinySoundFont `tsf.h` + `tml.h` + AAudio C/C++ aligné 16 Ko**)
> 5. Paquets portables `.ostinati` & Protocole Social Hors-Ligne Nearby (`P2P_STAR`)

---

## 1. Pipeline d'Import : MusicXML & MuseScore (`.mscz` / `.mscx` v3 & v4)

### 1.1. Formats supportés en V1

| Extension | Type | Traitement dans Ostinati |
| :--- | :--- | :--- |
| `.musicxml`, `.xml` | MusicXML brut (partwise / timewise) | Parse vers `ScoreDocument` + stockage MusicXML canonique |
| `.mxl` | Archive ZIP MusicXML compressée | Lecture de `META-INF/container.xml` → extraction `.musicxml` → parse `ScoreDocument` |
| `.mscx` | Projet XML MuseScore non compressé (v3 & v4) | Parseur `MuseScoreParser` (Kotlin pur) → `ScoreDocument` → export MusicXML canonique |
| `.mscz` | Archive ZIP MuseScore (v3 & v4) | Extraction du fichier `*.mscx` interne → `MuseScoreParser` → `ScoreDocument` → MusicXML canonique |
| `.ostinati` | Paquet portable Ostinati (ZIP) | Extraction de la partition + restauration `PracticePreset` (mix, focus, boucles, transposition) |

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
3. **Rythme, Voix, Petites Notes, N-olets & Tempo** :
   - `<Measure>` contient 1 à 4 balises `<voice>`.
   - `<Chord>` contient `<durationType>` (`measure`, `whole`, `half`, `quarter`, `eighth`, `16th`, `32nd`, `64th`, `128th`), optionnel `<dots>`, `<Tuplet>` (`<normalNotes>`, `<actualNotes>`), et 1+ `<Note>`.
   - **Petites notes (Grace notes)** : détecter `<acciaccatura/>`, `<appoggiatura/>`, `<grace4/>`/`<grace8/>`/`<grace16/>`/`<grace32/>` (et variantes `*after`, groupes consécutifs) dans `<Chord>` avec durée **`0` tick** ; sérialiser `<grace slash="yes|no"/>` **sans `<duration>`** et **hors somme `<backup>`** (également `0` tick dans `MusicXmlParser` pour `<note><grace/>`).
   - **N-olets (Tuplets)** : modéliser `TupletInfo` (`actualNotes`, `normalNotes`, `normalType`, imbrications) et émettre dans `MusicXmlSerializer` à la fois **`<time-modification>`** et **`<notations><tuplet type="start|stop" number="..."/>`** pour préserver crochets/chiffres (triolets, quintolets, traits rapides) et durée exacte.
   - `<Rest>` avec `<durationType>measure</durationType>` génère un silence de mesure complète calculé sur la signature rythmique active (`divisions * 4 * sigN / sigD`).
   - `<Tempo><tempo>` en MuseScore est exprimé en **noires par seconde** (`BPM = round(tempoValue * 60.0)`). Ex. `2.0` → `120 BPM`.
4. **Reprises, Voltas, Sections, Liaisons, Ornements & Nuances** :
   - `<startRepeat/>`, `<endRepeat>`, `<Spanner type="Volta">` (crochets `1.` / `2.` mono ou multi-mesures, convertis en `<barline><ending type="start|stop|discontinue" number="..."/>` dans le MusicXML canonique), `<RehearsalMark><text>` (extraits dans `ScoreDocument.sections` pour la sélection de boucles en 1 tap !).
   - **Liaisons de prolongation (Ties)** : portées **par note individuelle** (`ScoreNote` dans `ScoreEvent.NoteGroup`, y compris notes `<chord/>`), supportant `<Spanner type="Tie"><next>/<prev>` (MS3/MS4) **et** `<Tie id="..."/>` / `<endSpanner id="..."/>` (MS2/MS3), sérialisées systématiquement avec **`<tie type="start|stop"/>` (audio) + `<notations><tied type="start|stop"/></notations>` (gravure visuelle Verovio)**.
   - **Liaisons d'expression (Slurs)** : `<Spanner type="Slur">` sérialisé en `<notations><slur type="start|stop" number="..."/>` (multi-mesures et imbriqués `1..6`).
   - **Ornements, articulations & glissandos** : `<Articulation>` (MS3), `<Ornament>` (MS4), `<Spanner type="Trill">`, `<Spanner type="Glissando">`, `<Fermata>`, `<Tremolo>` sérialisés en `<notations><ornaments>` (`trill-mark`, `mordent`, `inverted-mordent`, `turn`, `inverted-turn`, `wavy-line`, `tremolo`), `<articulations>`, `<fermata/>` et `<glissando type="start|stop"/>`.
   - **Nuances, soufflets & navigation** : `<Dynamic><subtype>` (`ppp..fff`, `fp`, `sfz`, `rfz` → `<direction><direction-type><dynamics>`), soufflets `<Spanner type="HairPin">` (`<wedge type="crescendo|diminuendo|stop"/>`), sauts `<Jump>` (*D.C.*, *D.S. al Fine/Coda*) et repères `<Marker>` (*Segno*, *Coda*, *Fine*, *To Coda*).
5. **Résilience (Zéro crash sur élément exotique)** :
   - Tout élément non reconnu ou ornement complexe est ignoré proprement et consigné dans `List<ImportWarning>` (affiché discrètement dans un badge « Détails d'import » si non vide).
6. **Cache MusicXML canonique versionné (`cache_v2_`)** :
   - `ScoreFileStorage` versionne le préfixe de cache (`cache_v2_`). Lors d'une évolution majeure du parseur/sérialiseur (ex. Lot 7 `v1.1.0`), `LibraryRepository` régénère automatiquement le MusicXML enrichi depuis le fichier source `.mscz`/`.mscx` intact déjà stocké, sans migration Room ni ré-import utilisateur.

### 1.3. Filtrage Sélectif de Parties & Préservation des Marqueurs Système (`MusicXmlPartFilter.kt`)

- Lorsqu'un musicien masque des parties (ex. conducteur de fanfare filtré sur *Trompette* seule), la suppression naïve de `<part id="P1">` détruit les marqueurs de niveau système souvent attachés uniquement à la première portée (`P1`).
- **Règle de migration sans doublon** : avant de retirer les `<part>` masquées, `MusicXmlPartFilter` extrait et fusionne dans la **nouvelle première `<part>` visible** tous les marqueurs système :
  - `<barline><repeat>`, `<barline><ending>` (voltas `1.`/`2.`), `<bar-style>` (`light-heavy`, `light-light`) ;
  - `<direction>` contenant `<rehearsal>`, `<metronome>`, `<sound tempo>`, `<segno/>`, `<coda/>`, *D.C. / D.S. / Fine / To Coda*.
- **Filtrage multi-portées (`filterPartStavesInPlace`)** : lors du masquage d'une portée (ex. main gauche piano), les `<direction>` système ou partagées attachées à `<staff>1</staff>` sont conservées et réindexées proprement.
- **Audio inchangé** : le filtrage reste strictement **SVG-only** (`displayMusicXml`), le flux MIDI et le mix Focus 1 clic conservent toutes les voix.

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

> **Lot 7 (`v1.1.0`) — Cornemuse & Icônes individuelles** : ajout du profil **Cornemuse** (`bagpipe`, `ic_inst_bagpipe.xml`) en complément des bois traditionnels, et couverture d'icônes vectorielles XML individuelles (`res/drawable/ic_inst_*.xml`) pour chaque instrument du catalogue + percussions (`ic_inst_percussion.xml`), avec fallback par famille (`ic_instrument_*.xml`).

### 2.3. Cas d'École Obligatoire dans les Tests Unitaires

- **Conversion « Partition Tuba en Ut (Clé de Fa) → Euphonium en Sib (Clé de Sol) »** :
  - `deltaSemitones = target.writtenOffsetSemitones - source.writtenOffsetSemitones = +14 - 0 = +14` (9e majeure ascendante).
  - `deltaDiatonic = +8`.
  - Changement de clé : `BASS` → `TREBLE`.
  - Armure : `+2` quintes (ex. Sib majeur `-2` → Do majeur `0`).
  - **Vérification tessiture** : si le Tuba descend en `F1..Bb1` (MIDI `29..34`), ces notes sont sous `comfortRangeMidi` de l'Euphonium (`46..70`) → `TessituraReport` signale `notesBelowComfort > 0` et suggère automatiquement `recommendedOctaveShift = +1` (`+8va`, bouton en 1 tap).
- **Normalisation Enharmonique (`PitchMath.kt`) & Altérations Accidentelles** :
  - L'armure cible `targetFifths` est ramenée dans `[-6, +6]` (si `targetFifths > 6`, soustraire `12` quintes et ajuster le décalage diatonique de `-1` ; si `< -6`, ajouter `12` et ajuster de `+1`).
  - Exemple : transposer une partition en `Si majeur (+5)` de `+2` demi-tons (`+2` quintes → `+7` Do# majeur) est automatiquement normalisé en **Réb majeur (`-5`)**, plus lisible pour le musicien.
  - Préférence enharmonique optionnelle **`Auto | ♯ | ♭`** pour arbitrer les cas limites (`±6`, ex. `Solb` vs `Fa#` en harmonie/fanfare).
  - Table d'état des altérations par mesure et par octave afin de réémettre exactement les balises `<accidental>` nécessaires (dièses, bémols, bécarres) après transposition.

### 2.4. Double Mode de Transposition, Transformation *In-Place* & `TessituraReport` Enrichi (`ADR-016`)

- **Double mode** :
  1. **Mode Instrument (par piste, pré-ciblée sur la piste en Focus si active)** : transpose l'écriture de la piste (`<pitch>`, `<key>`, `<clef>`, `<accidental>`) et met à jour `<transpose><diatonic>` + `<transpose><chromatic>` afin que Verovio `renderToMIDI()` continue de jouer les **sons réels (concert)** en parfaite justesse avec le reste de l'ensemble.
  2. **Mode Global (tonalité du morceau, `-12..+12` demi-tons)** : transpose toutes les pistes mélodiques (gravure + audio) tout en excluant automatiquement les pistes de percussions (`<unpitched>` / clé `percussion`).
- **Transformation MusicXML *in-place* (DOM sans perte)** : `MusicXmlTransposer` opère directement sur l'arbre MusicXML source afin de conserver 100 % des nuances, liaisons, doigtés, paroles, articulations et mises en page, tout en transposant aussi les accords chiffrés (`<harmony><root>` et `<bass>`).
- **Auto-détection de l'instrument source** : déduit automatiquement l'instrument de départ probable à partir de `<part-name>`, `<transpose>`, `<clef>` et du programme MIDI de la piste.
- **`TessituraReport` enrichi** : calcule en sons réels MIDI la plage effective de la piste (ex. `Fa1–Sib3`), les pourcentages *Confort / Tendu / Hors tessiture*, la liste des premières mesures problématiques (`problematicMeasures`, ex. `M.12, M.28`) et la recommandation automatique d'octave (`-1`, `0`, `+1`) avec test immédiat **`-8va | 0 | +8va`** dans `TransposeSheet`.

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
    val renderRequest: StateFlow<ScoreRenderRequest>
    val layoutReady: StateFlow<Boolean>
    val loadingStage: StateFlow<ScoreLoadingStage> // IDLE, READING_FILE, INITIALIZING_ENGINE, ENGRAVING_PAGES, PREPARING_AUDIO, READY (Lot 7)
    val measureBounds: StateFlow<List<MeasureHitBox>>
    fun loadMusicXml(xml: String, displayOptions: ScoreDisplayOptions)
    fun setTheme(sheetTheme: SheetThemeMode, accentArgb: Int)
    fun setZoom(scale: Float)
    fun setHighlightedLoop(range: LoopRange?)
    fun scrollToMeasure(measureIndex: Int, smooth: Boolean = true)
    fun updateCursorTick(tick: Long)
    fun markLayoutReady(bounds: List<MeasureHitBox> = emptyList())
}

interface ScoreAudioEngine {
    /** Horloge maître sample-accurate en ticks MIDI lue à 60 fps sans bloquer l'audio. */
    val currentTickAtomic: AtomicLong
    /** Horloge maître sample-accurate en millisecondes (synchronisation directe timemap Verovio). */
    val currentTimeMsAtomic: AtomicLong
    val playbackState: StateFlow<PlaybackStatus>
    val durationTicks: StateFlow<Long>
    fun loadSoundFont(sf2Bytes: ByteArray): Result<Unit>
    fun loadMidi(midiBytes: ByteArray): Result<Unit>
    fun play()
    fun pause()
    fun stop()
    fun seekToTick(tick: Long)
    fun seekToTimeMs(timeMs: Long)
    fun setTempoRatio(ratio: Float) // 0.25f .. 2.00f sans changement de hauteur
    fun setMetronomeVolume(volume01: Float)
    fun setCountInBars(bars: Int) // 0, 1 ou 2
    fun setLoopTicks(startTick: Long?, endTick: Long?)
    /** Convention strictement 0-based : clé = trackIndex musicale [0, trackCount - 1]. */
    fun applyTrackGains(effectiveGains: Map<Int, TrackAudioCommand>)
    fun release()
}
```

### 4.2. Implémentation V1 Gravure & Synchro : `VerovioViewportEngine` (100 % Offline)

- **Moteur** : **Verovio `6.5.0`** (licence **LGPLv3**, compatible GNU GPLv3 — référence open-source RISM pour la notation classique, piano double portée, polyphonie multi-voix `<backup>`/`<forward>`, musique ancienne et ensembles).
- **Exécution 100 % hors-ligne sans `.so` tiers non aligné** : bundle officiel `verovio-toolkit-wasm.js` + polices SMuFL (*Bravura* / *Leipzig*) embarqués localement dans `app/src/main/assets/verovio/` et servis via `androidx.webkit:webkit:1.18.0` (`WebViewAssetLoader` sur `https://appassets.androidplatform.net/assets/verovio/...`), **sans aucune permission `INTERNET`** (`webView.settings.blockNetworkLoads = true`).
- **Pipeline unique Gravure + MIDI + Timemap + Pagination Progressive (zéro désynchro, gros conducteurs fluides)** :
  1. `tk.loadData(musicXml)` avec hauteur de page réaliste (`pageHeight ≈ viewportHeight * 1.35`, `adjustPageHeight = true`, `breaks = "auto"`).
  2. **Chargement progressif sans gel ni flash blanc (Lot 7 — `ADR-019`)** : couleur de fond `WebView` synchronisée immédiatement sur `SheetThemeMode` (`PAPER`/`NIGHT`), suppression du texte HTML brut `"Loading Verovio..."`, découpage asynchrone (`setTimeout(0)` / `requestAnimationFrame`) entre l'initialisation WASM, `loadData` + gravure SVG et la génération MIDI/`timemap`, remontée des étapes via `OstinatiBridge.onLoadingStage(stage, detail)` alimentant l'overlay Compose `ScoreEngravingOverlay`.
  3. **Séparation Gravure compacte vs Timeline audio/curseur déroulée (`ADR-017`)** :
     - La **gravure SVG** reste compacte (non dépliée) pour préserver les barres de reprise `|: :|` et les crochets de volta `1.` / `2.`.
     - Le **flux MIDI (`renderToMIDI`)** et la **`timemap` (`renderToTimemap`)** sont générés avec les reprises et voltas **exactement déroulées** (au 2e passage, saut automatique des mesures de la boîte `1.` vers la boîte `2.`, y compris sur des voltas multi-mesures), les identifiants déroulés (`-rend\d+`) étant normalisés vers l'élément SVG gravé correspondant.
     - Les index de mesures gravées (`measureIndexToId` / `measureStartTimesMs`) sont **dédoublonnés** (1 entrée unique par mesure imprimée pour Tap-to-Seek et boucles A/B), tandis que `cursorEvents` conserve toute la chronologie déroulée pour faire revenir le curseur en arrière puis sauter la boîte `1.`.
  3. **Pagination progressive fenêtrée (`IntersectionObserver`)** : création de placeholders légers `data-page="1..pageCount"`, rendu immédiat des pages `1..2`, rendu paresseux (`rootMargin: "900px 0px"`) à l'approche du viewport, et éviction des pages éloignées (`|p - activePage| > 8` au-delà de 12 pages) en figeant leur `minHeight` réelle pour zéro saut de scroll.
  4. Bascule **Papier classique (`#FAFBF8` / encre `#111317`)** ↔ **Nuit Obsidienne (`#0B0D10` / encre `#F0F2F5`)** instantanée en CSS sans re-parser ni regénérer le MIDI.
  5. Curseur Limetine `#B4E619` interpolé à 60 fps en recherche binaire `O(log M)` sur `currentTimeMsAtomic.get()`, auto-scroll anticipé (pause de 2,5 s sur scroll manuel) et **Tap-to-Seek** sur n'importe quelle mesure.

### 4.3. Implémentation V1 Audio Temps Réel C/C++ : `TsfNativeAudioEngine` (Aligné 16 Ko)

- **Stack C/C++17 NDK r28c (`28.2.13676358`) / CMake `3.31.6` (`app/src/main/cpp/`, `libostinati_audio.so`)** :
  - **TinySoundFont (`tsf.h`, MIT)** : synthèse SoundFont2 polyphonique en virgule flottante C natif (`-O3`, **sans `-ffast-math`** pour garantir la stabilité DSP IEEE-754), headroom `-15.0 dB`, plafond **`64` voix**.
  - **TinyMidiLoader (`tml.h`, ZLIB)** + parseur SMF `MTrk` (`smf_track_parser.h`) : conserve l'indice `MTrk` et mappe **1 piste musicale → 1 canal virtuel `tsf.h`** (0-based jusqu'à `64` pistes, en ignorant `MTrk 0` méta/tempo sans notes pour éviter toute piste fantôme au Mixer Lot 2), supporte le **tempo temps réel (`0.25x .. 2.0x`)**, le `seekToTimeMs` instantané (`tsf_note_off_all` + rattrapage silencieux des `ProgramChange`/`CC`/`PitchBend`/`SetTempo`) et les **boucles A/B `sample-accurate`**.
  - **Sortie AAudio native** (`<aaudio/AAudio.h>`, `minSdk = 29`) en mode `AAUDIO_PERFORMANCE_MODE_NONE`, `AAUDIO_SHARING_MODE_SHARED`, buffer `min(framesPerBurst * 4, capacity)` anti-XRuns, **démarrage/arrêt paresseux** (`play()` / `pause()` / `stop()` / `ON_STOP`), `AudioFocus` (`AUDIOFOCUS_GAIN`), `ACTION_AUDIO_BECOMING_NOISY` (casque débranché) et reconnexion auto sur `AAUDIO_ERROR_DISCONNECTED`.
  - **DSP temps réel intégré au callback C++ (sous-blocs 64 frames, zéro alloc/mutex)** :
    - `memset` systématique du buffer de sortie en entrée de callback, avancée stéréo exacte `framesWritten * 2`.
    - Gains et panoramique par piste musicale 0-based lissés (`one-pole smoothing` ~5 ms anti-clic) pilotés par `MixerGainCalculator` (`Focus 1 clic` `-14 dB` + $1/\sqrt{N}$, `Mute`, `Solo`, `Pan`, `programOverride`).
    - Métronome PCM synthétisé à l'échantillon près (clic aigu sur temps fort, clic doux sur temps faibles).
    - **Soft-clipper transparent à seuil** : 100 % linéaire tant que `|x| <= 0.75f`, compression douce `tanhf` uniquement entre `0.75f` et `0.98f`.
    - Horloge atomique sans verrou (`std::atomic<int64_t> currentTimeMs` & `currentTick`) + télémétrie légère hors thread audio **`OstinatiAudioDiag`** (1×/sec : `maxPeakBeforeLimiter`, `activeVoices`, `xRunCount`).
  - **Conformité Google Play 16 KB Page Size (`ADR-015`)** : `CMakeLists.txt` impose `target_link_options(ostinati_audio PRIVATE "-Wl,-z,max-page-size=16384")`, vérifié via `llvm-readelf -l` sur toutes les ABIs (`0x4000`).
- **Stratégie SoundFont hybride (`ADR-005`)** :
  - Banque libre **`TimGM6mb.sf2`** (5,9 Mo, GPLv2) embarquée dans `app/src/main/assets/soundfonts/TimGM6mb.sf2`.
  - Import SAF dès la V1 de n'importe quelle `.sf2` utilisateur (validation RIFF `RIFF....sfbk` sur `Dispatchers.IO`, copie dans `context.filesDir/soundfonts/`).

---

## 5. Paquets Portables `.ostinati` & Social Hors-Ligne Nearby (`P2P_STAR`)

### 5.1. Format de Paquet Portable `.ostinati` (ZIP)

Une archive `.ostinati` (extension enregistrée dans l'`AndroidManifest.xml` pour ouverture directe) contient :
- `manifest.json` (`schemaVersion = 1`, `type = "SCORE" | "PLAYLIST"`, métadonnées titre/compositeur/groupe, `PracticePreset` JSON incluant mix, focus, tempo, transposition et boucles nommées).
- `scores/<uuid>.musicxml` (ainsi que le format source `.mscz` original conservé en parallèle s'il existe).

### 5.2. Protocole Nearby Connections (`fr.antoinehory.ostinati.nearby.v1`)

- **Stratégie** : `Strategy.P2P_STAR` (hôte autoritaire jusqu'à 7–8 pupitres autour de lui en répétition).
- **Contrôle d'accès & Droits** :
  - **Visibilité** : `OPEN` (connexion directe en répétition) ou `PIN_PROTECTED` (PIN Limetine à 4 chiffres généré par l'hôte).
  - **Permissions** :
    - `READ_ONLY_CONDUCTOR` (*Mode Chef / Lecture seule*) : seul l'hôte envoie des partitions/setlists et pilote la Synchro Pupitre.
    - `COLLABORATIVE_READ_WRITE` (*Mode Collaboratif / Écriture*) : tout membre accepté peut pousser une partition ou un preset de boucle dans la session commune.
  - **Amis de confiance (`TrustedPeerEntity`)** : chaque appareil génère un `localPeerUuid` stocké dans DataStore (zéro identifiant matériel sensible) ; après un premier échange accepté, l'utilisateur peut marquer le musicien comme « Ami de confiance » pour approbation rapide lors des répétitions suivantes.
- **Types de Payloads** :
  - `Payload.fromBytes` (JSON `kotlinx.serialization`) : `HandshakeHello`, `PinChallenge`, `PinResponse`, `RoomPolicyUpdate`, `StandSyncCommand` (`scoreSha256`, `measureIndex`, `loopRange`, `tempoRatio`), `TransferAnnouncement`.
  - `Payload.fromFile` : transfert fiable avec barre de progression des archives `.ostinati` (partition ou setlist complète).
