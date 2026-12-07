---
title: D08 — Démonstration Pilotage et BI
version: 1.0
owner: Contrôle de gestion
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D08 — Pilotage : tableau de bord de direction, analyse, forage, export contrôlé, seuils à quatre yeux

| | |
|---|---|
| **Objectif** | la direction consulte ses indicateurs, filtre, analyse par axe, fore jusqu'aux documents sources et exporte un CSV filigrané journalisé ; le contrôle de gestion consulte les tableaux par domaine et fait valider un changement de seuil par un tiers |
| **Exigences** | D08, SCE-036, SCE-037, SCE-038, SCE-039 ; BI-146 (partiel) |
| **Acteurs** | `direction`, `cdg`, `daf` |
| **Test automatisé** | `e2e/tests/phase10-bi.spec.ts` — `[D08] [SCE-036] executive dashboard…`, `[SCE-037]`, `[SCE-038]`, `[SCE-039]`, `[~BI-146] …` |
| **Mode d'emploi** | [F11](../fonctionnel/F11-pilotage-bi.md) |

## Déroulé D08 / SCE-036

| # | Acteur | Action | Résultat attendu |
|---|---|---|---|
| 1 | `direction` | *Pilotage & BI* | tableau **Direction générale** : chiffre d'affaires (`SAL_REVENUE`), taux de marge (`SAL_MARGIN_PCT`), valeur du stock (`INV_STOCK_VALUE`), trésorerie (`FIN_CASH`), rendement (`PRD_YIELD`), effectif (`HR_HEADCOUNT`)… |
| 2 | `direction` | ouvre le tableau **Commercial** puis la carte *Chiffre d'affaires net* | analyse de `SAL_REVENUE` : valeur, tendance 12 mois |
| 3 | `direction` | période depuis le 1er janvier ; axe **Canal** puis **Client** | ventilation par canal puis par client |
| 4 | `direction` | clique sur une barre, puis sur un document | documents sources filtrés ; ouverture de la facture dans les ventes |
| 5 | `direction` | *Exporter* | CSV filigrané téléchargé |
| 6 | `direction` | onglet *Exports* | l'export `SAL_REVENUE` est journalisé (filtres, empreinte) |

| Tableau DG | Analyse et forage |
|---|---|
| ![Direction générale](../img/ecrans/bi-02-tdb-dg.jpg) | ![Analyse](../img/ecrans/bi-12-kpi-detail.jpg) |

### Étape 6 — journal des exports
![Export journalisé](../img/demo/D08-01-direction.jpg)

## Tableaux par domaine (SCE-037 à SCE-039)

| Scénario | Contenu vérifié | Capture |
|---|---|---|
| SCE-037 — stocks | valeur du stock, couverture (rotation), stock proche DLC, écarts d'inventaire | ![Stocks](../img/demo/SCE-037-01-cdg.jpg) |
| SCE-038 — production | rendement, volumes, rebuts, arrêts | ![Production](../img/demo/SCE-038-01-cdg.jpg) |
| SCE-039 — maintenance | préventif à l'échéance, MTBF, MTTR, coûts | ![Maintenance](../img/demo/SCE-039-01-cdg.jpg) |

## BI-146 — changement de seuil à quatre yeux

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `cdg` | *Paramétrage des KPI* → `MNT_MTTR` : nouveau seuil de vigilance, motif « Objectif de fiabilité E2E », *Demander* ; tente d'approuver sa demande | demande **en attente** ; auto-approbation refusée (`BI_KPI_CHANGE`) |
| 2 | `daf` | ouvre la demande, commentaire « Validé », *Approuver* | le nouveau seuil s'applique à `MNT_MTTR` |

| | |
|---|---|
| ![Demande](../img/demo/BI-146-01-cdg.jpg) | ![Approbation](../img/demo/BI-146-02-daf.jpg) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
