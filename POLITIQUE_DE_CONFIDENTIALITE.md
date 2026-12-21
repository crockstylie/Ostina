# Politique de Confidentialité — Ostina

**Dernière mise à jour :** 21 décembre 2026

La présente Politique de Confidentialité décrit la manière dont l'application mobile open source **Ostina** (ci-après « l'Application »), développée par **Antoine « Crock » Hory** sous licence **GNU GPLv3**, traite les informations sur votre appareil.

L'Application applique un principe strict de **minimisation des données et de fonctionnement 100 % hors-ligne** : aucun compte utilisateur, aucune publicité, aucun traceur comportemental, aucun serveur cloud tiers et aucune vente de données.

---

## 1. Données traitées localement sur votre appareil

* **Partitions, Playlists (Setlists) et réglages de répétition :** Les fichiers importés (MusicXML, MuseScore `.mscz/.mscx`, Guitar Pro, paquets `.ostina`), vos banques sonores personnelles (`.sf2`), vos playlists, vos groupes, votre carnet local d'amis de confiance et vos réglages (mixage, Focus, transposition, boucles, thème, langue) sont stockés **exclusivement en local** dans l'espace privé de l'Application (stockage interne, AndroidX Room & DataStore).
* **Accès aux fichiers (SAF) :** L'Application n'accède qu'aux fichiers explicitement sélectionnés par vous via le sélecteur système Android (Storage Access Framework) ou ouverts via « Ouvrir avec Ostina ». Elle ne scanne jamais votre stockage sans action explicite.

---

## 2. Partage local de proximité (Optionnel — Sans Internet)

* **Pupitre Partagé Local — Google Nearby Connections (Optionnel) :** Lorsque vous choisissez volontairement d'ouvrir ou de rejoindre un pupitre partagé à proximité, Android utilise le Bluetooth et/ou le Wi-Fi Direct pour transférer directement des partitions, playlists ou commandes de synchronisation entre les appareils présents dans la pièce.
* **Permissions minimales :** Les permissions de proximité ne sont demandées qu'à l'ouverture explicite de l'écran Nearby (sans demande de localisation GPS sur Android 12+ via l'attribut `neverForLocation`). Aucune donnée ne transite par un serveur distant et aucun compte Google Play Jeux n'est requis.

---

## 3. Partage avec des tiers et Publicité

* **Zéro publicité, zéro pistage, zéro cloud tiers :** L'Application n'embarque aucun SDK publicitaire, aucun outil d'analyse (Analytics), aucun Firebase et aucun service de jeu en ligne.
* **Sous-traitant technique local (uniquement lors de l'usage volontaire de Nearby Connections) :** Google LLC (API système Google Play Services Nearby), soumis à la [Politique de confidentialité de Google](https://policies.google.com/privacy).

---

## 4. Conservation et suppression des données

* **Contrôle total :** Vous pouvez exporter vos partitions et presets au format `.ostina`, supprimer individuellement toute partition, banque `.sf2` ou ami de confiance dans l'Application, ou effacer l'ensemble des données depuis les paramètres Android ou en désinstallant l'Application.

---

## 5. Liens externes

L'écran « Informations & Licence » contient des liens externes vers le site du développeur, le dépôt open source, ses profils de réseaux sociaux, la fiche Google Play Store ou une page de soutien volontaire (PayPal). En ouvrant ces liens, vous quittez l'Application.

---

## 6. Contact

* **Développeur :** Antoine « Crock » Hory
* **Courriel :** [contact@antoinehory.fr](mailto:contact@antoinehory.fr)
* **Site web :** [https://antoinehory.fr](https://antoinehory.fr)
