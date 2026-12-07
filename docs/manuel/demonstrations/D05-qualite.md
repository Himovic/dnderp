---
title: D05 — Démonstration Qualité (HACCP)
version: 1.0
owner: Direction qualité
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D05 — Qualité : lot bloqué, inspection non conforme, NC avec retouche, CAPA, recontrôle, double libération

| | |
|---|---|
| **Objectif** | démontrer le cycle Quality-to-Release : conformité calculée par le système, dérogation interdite au technicien, NC qui isole le lot, décision de sort par un tiers, CAPA structurée validée par un tiers, recontrôle, libération à deux ; audit HACCP (SCE-029) et écart CCP (QUA-108) |
| **Exigences** | D05, SCE-028 (SCE-027 partiel) ; SCE-029 ; QUA-108 |
| **Acteurs** | `ku-finance`, `cdg`, `ku-stocks`, `ku-qualite`, `technicien-cq`, `resp-qualite`, `chef-atelier` |
| **Test automatisé** | `e2e/tests/phase7-quality.spec.ts` — `[D05] … lot blocked, controlled, NC with rework and CAPA, recontrolled and released by double validation`, `[~SCE-029] …`, `[~QUA-108] …` |
| **Mode d'emploi** | [F08](../fonctionnel/F08-qualite-chaine-du-froid.md) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1–3 | `ku-finance`, `cdg`, `ku-stocks` | pré-requis finance, import du lot à contrôler | lot disponible |
| 4 | `ku-qualite` | bloque le lot : « Suspicion de rupture de froid au déchargement » | lot **Bloqué** |
| 5 | `technicien-cq` | ouvre l'inspection (**Ouverte**), prélève (**Prélevée**), saisit température 6,5 °C avec la sonde `SONDE-01`, pH 5,8 avec `PH-01` et le réactif `TAMPON-24-118`, aspect OK ; tente une dérogation ; déclare la NC | **Mesurée**, conforme : **Non** (calcul système) ; dérogation refusée ; NC **Ouverte**, lot en statut **NC** |
| 6 | `resp-qualite` | décision de sort **Retouche** : « Re-refroidissement 24 h en chambre froide puis recontrôle » ; crée la CAPA « Maîtrise du froid au déchargement », responsable `technicien-cq` | NC **Décidée**, lot en **QUARANTINE** ; CAPA **Brouillon** |
| 7 | `technicien-cq` | analyse **5 pourquoi**, cause racine « Porte du quai restée ouverte pendant un déchargement prolongé », action « Installer un rideau à lanières au quai » ; tente de valider son plan | validation refusée au responsable de la CAPA ; reste **Brouillon** |
| 8 | `resp-qualite` | valide le plan | CAPA **Plan validé** |
| 9 | `technicien-cq` | preuve « Rideau posé, photo jointe au dossier » → **Réalisée** ; recontrôle : 3,1 °C | inspection conforme : **Oui** |
| 10 | `resp-qualite` | accepte l'inspection (« Recontrôle conforme après re-refroidissement ») ; première libération du lot | inspection **Acceptée** ; libération en attente d'un second valideur |
| 11 | `ku-qualite` | contre-visa de libération | lot **Disponible** |
| 12 | `resp-qualite` | clôture la NC | NC **Clôturée** (CAPA présente) |

## Captures

| Étape 1 | Étape 2 | Étape 3 |
|---|---|---|
| ![Pré-requis](../img/demo/D05-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D05-02-cdg.jpg) | ![Lot importé](../img/demo/D05-03-ku-stocks.jpg) |

### Étape 4 — lot bloqué
![Lot bloqué](../img/demo/D05-04-ku-qualite.jpg)

### Étape 5 — inspection non conforme et NC
![NC ouverte](../img/demo/D05-05-technicien-cq.jpg)

### Étape 6 — décision de sort et CAPA
![Retouche et CAPA](../img/demo/D05-06-resp-qualite.jpg)

### Étape 7 — analyse 5 pourquoi
![Analyse CAPA](../img/demo/D05-07-technicien-cq.jpg)

### Étape 8 — plan validé par un tiers
![Plan validé](../img/demo/D05-08-resp-qualite.jpg)

### Étape 9 — action réalisée et recontrôle conforme
![Recontrôle](../img/demo/D05-09-technicien-cq.jpg)

### Étape 10 — inspection acceptée, première libération
![Première libération](../img/demo/D05-10-resp-qualite.jpg)

### Étape 11 — seconde libération
![Lot disponible](../img/demo/D05-11-ku-qualite.jpg)

### Étape 12 — NC clôturée
![NC clôturée](../img/demo/D05-12-resp-qualite.jpg)

## Variante SCE-029 — audit HACCP

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `resp-qualite` | planifie un audit HACCP « Chambres froides et quai d'expédition » (**Planifié**) ; constat **majeur** « Relevés de température non signés sur trois jours », responsable `technicien-cq` ; émet le rapport ; joint la preuve « Feuille de présence » | **Rapport émis**, CAPA créée |
| 2 | `technicien-cq` | analyse **Ishikawa** : « Le formulaire papier n'exige pas de signature du relevé » ; action « Saisie des relevés dans l'ERP avec signature » | plan prêt |
| 3 | `resp-qualite` | valide le plan, clôture l'audit | CAPA **Plan validé**, audit **Clôturé** |

| Étape 1 | Étape 2 | Étape 3 |
|---|---|---|
| ![Audit](../img/demo/SCE-029-01-resp-qualite.jpg) | ![Ishikawa](../img/demo/SCE-029-02-technicien-cq.jpg) | ![Audit clôturé](../img/demo/SCE-029-03-resp-qualite.jpg) |

## Variante QUA-108 — écart CCP et chaîne du froid

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `chef-atelier` | relevé CCP 14 (hors limite) sans action ; puis avec l'action « Découpe arrêtée, pièces remises en chambre, climatisation relancée » | refus (*« action corrective obligatoire »*) puis *« non-conformité ouverte »* |
| 2 | `resp-qualite` | voit la NC « Écart CCP » ; saisit une lecture de chambre froide de 2,8 °C | capteur **Normal** |

| | |
|---|---|
| ![Écart CCP](../img/demo/QUA-108-01-chef-atelier.jpg) | ![NC et capteur](../img/demo/QUA-108-02-resp-qualite.jpg) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
