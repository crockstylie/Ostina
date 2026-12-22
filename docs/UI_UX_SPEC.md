# UI_UX_SPEC.md — Référentiel Design System & Écrans (Ostinati)

> **Rôle de ce document (`docs/UI_UX_SPEC.md`) :** Source de vérité visuelle et ergonomique issue du prototype interactif validé ([`docs/UI_UX_PROTOTYPE.html`](./UI_UX_PROTOTYPE.html)). Il complète `docs/ARCHITECTURE.md` et `docs/CODING_STANDARDS.md` pour guider l'implémentation Jetpack Compose (Material 3) des Lots 2 à 6.

---

## 1. Design System & Tokens (Obsidienne & Limetine)

### 1.1. Palettes UI (Indépendantes du thème de la partition)

| Token | Mode Sombre (Défaut — Obsidienne) | Mode Clair (Papier & Encre WCAG AA) | Usage |
| :--- | :--- | :--- | :--- |
| `background` | `#0B0D10` | `#F6F7F4` | Fond principal des écrans |
| `surface` | `#141820` | `#FFFFFF` | Cartes, barres, BottomSheets, dock |
| `surfaceElevated` | `#1B202B` | `#F0F2EC` | Boutons secondaires, badges neutres, champs |
| `outline` / `border` | `#232A36` | `#E2E6DE` | Bordures fines `1.dp` |
| `onSurface` | `#F2F5F8` | `#111317` | Texte principal |
| `onSurfaceVariant` | `#8B95A6` | `#5C6675` | Texte secondaire, métadonnées |
| `primary` (Accent) | `#B4E619` (Limetine) | `#B4E619` (Limetine) | CTA primaires, Play/Pause, Focus actif, curseur, boucle |
| `onPrimary` | `#0B0D10` | `#0B0D10` | Texte/icône sur fond Limetine (contraste maximal) |
| `accentText` | `#B4E619` | `#4D6600` | Texte d'accentuation sur fond neutre (WCAG AA) |
| `accentSoft` | `rgba(180, 230, 25, 0.14)` | `rgba(180, 230, 25, 0.14)` | Fond de pastilles actives et onglet sélectionné |
| `warning` | `#F59E0B` | `#F59E0B` | Alerte tessiture hors zone confortable |
| `error` | `#EF4444` | `#EF4444` | Bouton Mute actif, erreurs d'import |

### 1.2. Thème de Partition Indépendant (`SheetThemeMode`)
- **Papier (`PAPER`)** : fond `#FAFBF8`, encre `#111317`.
- **Nuit (`NIGHT`)** : fond `#0B0D10`, encre `#ECEFF4`.
- **Bascule 1 tap** directement dans la barre haute du lecteur, sans aucun lien avec le thème global de l'application et sans re-parser le MusicXML (CSS uniquement).

### 1.3. Typographie & Formes
- **Police unique** : **Plus Jakarta Sans** (`Regular`, `Medium`, `SemiBold`, `Bold`, `ExtraBold`).
- **Chiffres tabulaires (`fontFeatureSettings = "tnum"`)** obligatoires sur : compteurs de mesures, BPM, pourcentages tempo, valeurs dB, compteur de pistes, code PIN Nearby.
- **Rayons de courbure** : cartes `16.dp`, boutons/inputs `12.dp`, BottomSheets `24.dp` (coins supérieurs), puces & FAB `CircleShape` (`999.dp`).

### 1.4. Icônes Vectorielles Individuelles d'Instruments (Lot 7 — `ADR-019`)
- Silhouettes vectorielles XML monochromes `24×24 dp` (`res/drawable/ic_inst_*.xml`) fidèles à la DA Minimaliste × Obsidienne/Limetine.
- Couverture individuelle de chaque profil d'`InstrumentCatalog` (incluant **Cornemuse** `ic_inst_bagpipe.xml`) + **Percussions** (`ic_inst_percussion.xml`), avec fallback par famille (`ic_instrument_*.xml`).
- Réutilisées de façon cohérente dans `MixerSheet`, `TransposeSheet`, `SettingsScreen` et `NearbyLobbyScreen`.

---

## 2. Spécification Écran par Écran

### 2.1. Navigation Principale (3 onglets max)
Barre de navigation inférieure présente sur `LibraryScreen`, `PlaylistsScreen` et `NearbyLobbyScreen` :
1. **Bibliothèque** (`LIBRARY`)
2. **Setlists** (`PLAYLISTS`)
3. **Nearby** (`NEARBY`)

*(Les écrans `SettingsScreen` et `InfoScreen` sont accessibles depuis l'en-tête de la Bibliothèque pour garder une navigation basse épurée.)*

### 2.2. `LibraryScreen` (Accueil)
- **En-tête** : logo vectoriel Double Croissant + titre *Bibliothèque* + compteur tabulaire de partitions.
- **Recherche instantanée** : champ compact (titre, compositeur, instrument).
- **Puces de filtres par Groupes** : défilement horizontal (`Tous`, `Fanfare`, `Médiéval`, `Perso`…). Puce active remplie en Limetine (`#B4E619` / `#0B0D10`).
- **Carte Hero « Reprendre la répétition »** : bordure accentuée `accentBorder`, titre, résumé des presets actifs (`4 voix • Focus : Trompette • Sib +8va`), compteur `Mes. X / Y` et barre de progression Limetine.
- **Liste des partitions** : chaque carte affiche titre, compositeur, nombre de voix, badge format (`.mscz`, `.musicxml`), et pastilles des presets mémorisés (`Focus`, `Transpo`, `Boucle`).
- **Action primaire** : FAB étendu `＋ Importer` (Limetine) au-dessus de la barre de navigation (SAF multi-formats).

### 2.3. `PlaylistsScreen` (Setlists)
- **En-tête** : titre *Setlists* + bouton pilule `＋ Nouvelle`.
- **Cartes Setlist** : badge de groupe, nom de la setlist, compteur tabulaire (`6 morceaux • ~24 min`), aperçu numéroté des 3 premiers titres, et CTA pleine largeur **« Lancer sur pupitre → »** (ouvre `ScoreReaderScreen` en mode enchaînement).

### 2.4. `ScoreReaderScreen` (Cœur — 80 % Partition + Dock 1 Main)
- **Barre haute minimaliste (`48.dp`)** :
  - Retour (`←`), Titre tronqué + sous-titre tabulaire `Mes. X / Y`.
  - Bouton **Papier / Nuit** (bascule immédiate du thème partition).
  - Bouton **Verrou anti-touche** (`🔓 / 🔒`, passe en Limetine quand actif + discret bandeau d'état désactivant zoom et sélection de boucle).
- **Zone Partition (~80 % de la hauteur)** :
  - Hôte Verovio SVG plein cadre, repères de section cliquables (`[A]`, `[B]`, `[C]`) pour boucler en 1 tap, surlignage Limetine translucide (`rgba(180,230,25,0.18)` + liseré haut `#B4E619`) sur les mesures bouclées, curseur vertical Limetine.
  - **Overlay de chargement progressif (`ScoreEngravingOverlay` — Lot 7)** : fond assorti au thème partition (`PAPER`/`NIGHT`, zéro flash blanc, zéro texte HTML brut `"Loading Verovio"`), portées squelettes animées, barre de progression Limetine par étape (*Lecture → Initialisation moteur → Gravure → Audio*), message rassurant après `2,5 s` sur les gros conducteurs multi-voix et fondu sortant fluide dès `READY`.
  - **État « Toutes les pistes masquées » (Lot 7)** : vue sobre centrée au-dessus du lecteur (*« Toutes les pistes sont masquées »* + actions rapides *Tout afficher* / *Ouvrir le Mixer*), sans interrompre la synthèse audio.
- **Bandeau de boucle active** (affiché uniquement si une boucle A/B est définie, juste au-dessus du dock) :
  - `🔁 Mes. A → B` + bascule rapide **Boucle progressive (`70% → 100%`)** + bouton `×` pour effacer.
- **Mini tiroir Tempo** (dépliable au-dessus du dock au tap sur le bouton Tempo) :
  - Slider `25 % .. 200 %` + affichage `100% • 112 BPM`, bouton **Métronome ON/OFF**, sélecteur **Décompte (`0 | 1 | 2` mesures)**.
- **Dock inférieur à 1 main (5 emplacements équilibrés)** :
  1. **Tempo** (`100%` / `112 BPM`)
  2. **Boucle** (active le mode sélection 2 taps `A → B`)
  3. **Play / Pause** (bouton rond central proéminent Limetine `48.dp`)
  4. **Mixer** (avec pastille Limetine si Focus/Solo actif)
  5. **Transpo** (affiche le badge actif : `Ut`, `Sib +8va`, `+2`…)

### 2.5. `MixerSheet` (BottomSheet — max ~62 % hauteur)
- Laisse la partie supérieure de la partition visible au-dessus du scrim.
- **En-tête** : titre *Mixer « Focus 1 Clic »* + sous-titre dynamique `Fond compensé : -14 dB (1/√N)`.
- **Contrôles globaux de visibilité (Lot 7)** : barre compacte **`Tout afficher` / `Tout masquer`** en 1 tap au-dessus des pistes (autorise le masquage complet des voix).
- **Cartes Pistes (comportement accordéon — Lot 7)** :
  - **Piste visible (dépliée)** : icône individuelle d'instrument + nom + gain effectif temps réel (`0.0 dB`, `-18.8 dB`, `-∞ dB`), bouton œil (`Visibility`), **bouton Focus Limetine** à cycle 3 états (Tap 1 = `FOCUS`, Tap 2 = `SOLO`, Tap 3 = `Normal`), bouton **Mute (`M`)** dédié (rouge doux si actif), fader logarithmique continu (`-48 dB .. 0 dB`), Panoramique et Solo.
  - **Piste masquée (repliée)** : dès le tap sur `VisibilityOff`, la carte se referme avec une animation douce (`AnimatedVisibility` / `animateContentSize`) sur **une seule ligne compacte (`~48.dp`)** : œil barré, icône d'instrument, nom grisé, dB/badge discret, Mute. Ré-afficher l'œil la redéploie intégralement.
- **Pied de tiroir** : slider global d'atténuation du fond (`-24 dB .. -6 dB`) + ligne SoundFont active (`TimGM6mb.sf2`) avec action **Importer `.sf2`**.

### 2.6. `TransposeSheet` (BottomSheet — max ~65 % hauteur)
- **Sélecteur d'onglets** : `Assistant Instrument` | `Demi-tons (±12)`.
- **Onglet Assistant Instrument** :
  - 2 sélecteurs clairs : *Partition écrite pour* (`source`) → *Je joue sur* (`target`).
  - **Carte résumé instantané** : `Clé Fa → Sol • +14 demi-tons • Armure Sib (-2) → Do (0)`.
  - **Jauge visuelle de Tessiture** : barre de plage confortable + plage réelle de la partition.
    - Si notes hors tessiture : encart Ambre (`#F59E0B`) indiquant le nombre de notes trop graves/aiguës + bouton Limetine pleine largeur **`+8va (Recommandé)`** (ou `-8va`).
    - Si tessiture idéale : encart Limetine doux (`Tessiture idéale ✓`) + bouton discret de réinitialisation d'octave.
- **Onglet Demi-tons** : grande valeur tabulaire (`-12 .. +12`), slider et bouton *Remettre à 0*.

### 2.7. `NearbyLobbyScreen` (Pupitre Local 100 % Hors-Ligne)
- **En-tête** : *Pupitre Local* + badge Limetine `100 % Hors-ligne • Nearby P2P`.
- **Switch segmenté** : `Créer un pupitre` | `Rejoindre`.
- **Carte Code PIN** : code à 4 chiffres géant en Limetine tabulaire (`4 8 2 1`) + bascule rapide `🔒 Privé (PIN)` / `🔓 Ouvert`.
- **Droits & Synchro** :
  - Sélecteur `Chef (Lecture seule)` vs `Collaboratif (Écriture)`.
  - Switch **Synchro Pupitre** (synchronise morceau actif, mesure et boucles).
- **Liste des musiciens connectés** : nom + instrument + badge `Ami de confiance ✓` (issu de Room).
- **CTA bas pleine largeur** : **« Partager la setlist (`.ostinati`) »** (Limetine).

---

## 3. Consignes de Mise à Jour des Sources de Vérité (pour Antigravity)

Lors de l'intégration de ce document dans le projet :
1. Référencer `docs/UI_UX_SPEC.md` et `docs/UI_UX_PROTOTYPE.html` dans le tableau d'index de `AGENTS.md`.
2. Aligner `docs/ARCHITECTURE.md` (§1 & §3) sur les détails ergonomiques ci-dessus (navigation 3 onglets, hauteurs max des BottomSheets, cycle 3 états du bouton Focus, jauge de tessiture).
3. Vérifier dans `docs/CODING_STANDARDS.md` que les tokens couleurs (`#0B0D10`, `#141820`, `#1B202B`, `#B4E619`, `#4D6600`, `#F59E0B`) et l'usage de `tnum` correspondent exactement.
4. S'appuyer sur `docs/UI_UX_SPEC.md` et `docs/UI_UX_PROTOTYPE.html` comme référence visuelle directe pour les Lots 3, 4, 5 et les screenshots du générateur Play Store au Lot 6.