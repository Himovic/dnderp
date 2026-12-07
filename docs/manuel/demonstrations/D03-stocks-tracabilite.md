---
title: D03 — Démonstration Stocks, entrepôt et traçabilité
version: 1.0
owner: Direction logistique
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D03 — Stocks : lot bloqué, péremption, FEFO par scan, contrôle à l'aveugle, traçabilité

| | |
|---|---|
| **Objectif** | démontrer la maîtrise des lots : stock d'ouverture, blocage qualité à double libération, alerte de péremption, préparation FEFO qui ignore les lots bloqués, scan du mauvais lot refusé, contrôle final à l'aveugle, étiquette GS1, traçabilité amont / aval ; inventaire tournant (SCE-014) |
| **Exigences** | D03, SCE-015, SCE-016, SCE-018, SCE-019, SCE-020 (SCE-017 partiel) ; SCE-014 |
| **Acteurs** | `ku-finance`, `cdg`, `ku-stocks`, `ku-qualite`, `resp-qualite`, `magasinier`, `chef-entrepot` |
| **Test automatisé** | `e2e/tests/phase4-inventory.spec.ts` — `[D03] … opening stock, blocked lot, expiry, FEFO picking by scan, blind control, shipment and lot traceability` et `[SCE-014] blind cycle count…` |
| **Mode d'emploi** | [F05](../fonctionnel/F05-stocks-entrepot.md) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `ku-stocks` | import du stock d'ouverture : deux lots de `FF-BOV`, l'un expirant dans 2 jours, l'autre dans 12 jours | *« 2 »* lignes importées ; le lot proche apparaît dans l'onglet **Péremption** |
| 4 | `ku-qualite` | bloque le lot proche, motif « Suspicion de rupture de la chaîne du froid en chambre 1 » ; tente de le libérer | lot **Bloqué** ; libération refusée à celui qui a isolé le lot (*« … isolé le lot »*) |
| 5 | `resp-qualite` | première libération (« Analyses microbiologiques conformes ») ; tente la seconde | première validation enregistrée ; seconde refusée (*« deux valideurs »*) ; le lot reste **Bloqué** |
| 6 | `magasinier` | crée une liste de préparation (`Grossiste Centre …`, 2 × `FF-BOV`) ; scanne le lot proche bloqué, puis le bon lot | le lot bloqué n'est jamais alloué ; scan refusé (*« Mauvais lot »*) ; **Préparée** avec 2 pièces / 10,1 kg |
| 7 | `chef-entrepot` | contrôle final : les quantités préparées sont masquées (`•••`) ; saisit 1 pièce / 5 kg puis 2 / 10,1 ; expédie ; imprime une étiquette GS1 (10 pièces, 50,5 kg) | écart refusé (*« Contrôle final »*) ; **Contrôlée** puis **Expédiée** (valorisée en DA) ; étiquette `(3103)050500`, téléchargement ZPL avec SSCC |
| 8 | `resp-qualite` | ouvre la traçabilité du lot expédié | origine `OPENING`, mouvements `RECEIPT` / `ISSUE`, aval `PickList` |

## Captures

| Étape 1 | Étape 2 |
|---|---|
| ![Pré-requis](../img/demo/D03-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D03-02-cdg.jpg) |

### Étape 3 — stock d'ouverture et péremption
![Péremption](../img/demo/D03-03-ku-stocks.jpg)

### Étape 4 — lot bloqué
![Lot bloqué](../img/demo/D03-04-ku-qualite.jpg)

### Étape 5 — double libération
![Première libération](../img/demo/D03-05-resp-qualite.jpg)

### Étape 6 — préparation FEFO par scan
![Préparée](../img/demo/D03-06-magasinier.jpg)

### Étape 7 — contrôle à l'aveugle, expédition, étiquette GS1
![Expédiée et étiquette](../img/demo/D03-07-chef-entrepot.jpg)

### Étape 8 — traçabilité du lot
![Traçabilité](../img/demo/D03-08-resp-qualite.jpg)

## Variante SCE-014 — inventaire tournant à l'aveugle

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `ku-stocks` | import d'un lot de 100 unités en zone sèche `CORSO-SEC` | 1 ligne importée |
| 4 | `magasinier` | inventaire tournant de la zone `SEC` (**En cours**), quantités théoriques masquées ; compte 98 ; tente de valider | validation refusée au compteur |
| 5 | `cdg` | voit le théorique et l'écart **−2**, valide avec le centre de coût `ADM` | inventaire **Validé**, écart comptabilisé **−300,00** DA |

| | |
|---|---|
| ![SCE-014 étape 1](../img/demo/SCE-014-01-ku-finance.jpg) | ![SCE-014 étape 2](../img/demo/SCE-014-02-cdg.jpg) |
| ![SCE-014 étape 3](../img/demo/SCE-014-03-ku-stocks.jpg) | ![SCE-014 étape 4](../img/demo/SCE-014-04-magasinier.jpg) |

![Inventaire validé par le contrôle de gestion](../img/demo/SCE-014-05-cdg.jpg)

## Points de contrôle démontrés

- libération d'un lot bloqué à **deux** valideurs, distincts de celui qui l'a isolé ;
- FEFO imposé, scan contre la liste, contrôle final à l'aveugle ;
- comptage à l'aveugle, validation par le contrôle de gestion, écart valorisé et comptabilisé ;
- traçabilité amont / aval en un écran.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
