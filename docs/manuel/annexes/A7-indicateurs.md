---
title: Annexe A7 — Tableaux de bord et indicateurs
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A7 — Tableaux de bord et indicateurs

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Indicateurs publiés par les modules (`KpiProvider`) et copiés une fois par société dans les paramètres BI, puis administrés dans **Pilotage → Paramètres** (seuils, cible, propriétaire). Les modifications de seuil sont validées par un second utilisateur.

## Tableaux de bord

| Code | Libellé | Permission |
|---|---|---|
| `DG` | Direction générale | `bi:dg:read` |
| `FINANCE` | Finance | `bi:finance:read` |
| `SALES` | Commercial | `bi:sales:read` |
| `PURCHASING` | Achats | `bi:purchasing:read` |
| `WMS` | Stocks et entrepôt | `bi:wms:read` |
| `PRODUCTION` | Production | `bi:production:read` |
| `QUALITY` | Qualité | `bi:quality:read` |
| `MAINTENANCE` | Maintenance | `bi:maintenance:read` |
| `HR` | Ressources humaines | `bi:hr:read` |
| `DSI` | DSI | `bi:dsi:read` |

## Indicateurs (43)

| Code | Domaine | Libellé | Unité | Sens | Vigilance | Alerte | Dimensions | Confidentiel |
|---|---|---|---|---|---|---|---|---|
| `DSI_OPEN_INCIDENTS` | DSI | Incidents P1/P2 déclarés | COUNT | ↓ | 3.0000 | 6.0000 | PRIORITY |  |
| `DSI_RESOLUTION_HOURS` | DSI | Délai de résolution P1/P2 | HOURS | ↓ | 8.0000 | 24.0000 | PRIORITY |  |
| `FIN_CASH` | FINANCE | Trésorerie disponible | AMOUNT | ↑ |  |  | ACCOUNT |  |
| `FIN_CLOSING_DAYS` | FINANCE | Délai de clôture mensuelle | DAYS | ↓ | 5.0000 | 8.0000 |  |  |
| `HR_ABSENTEEISM` | HR | Taux d'absentéisme | PERCENT | ↓ | 4.0000 | 6.0000 | UNIT |  |
| `HR_HEADCOUNT` | HR | Effectif | COUNT | ↑ |  |  | UNIT |  |
| `HR_SKILL_GAPS` | HR | Écarts de compétences | COUNT | ↓ | 5.0000 | 15.0000 | POSITION,UNIT |  |
| `HR_TRAINING_RATE` | HR | Réalisation du plan de formation | PERCENT | ↑ | 80.0000 | 60.0000 | UNIT |  |
| `HR_TURNOVER` | HR | Turnover | PERCENT | ↓ | 2.0000 | 4.0000 | UNIT |  |
| `INT_ERROR_RATE` | DSI | Taux d'erreur des interfaces | PERCENT | ↓ | 2.0000 | 5.0000 | INTERFACE |  |
| `INT_MESSAGES` | DSI | Messages d'interface échangés | COUNT | ↑ |  |  | INTERFACE |  |
| `INV_COUNT_ACCURACY` | WMS | Exactitude d'inventaire | PERCENT | ↑ | 98.0000 | 95.0000 | SESSION |  |
| `INV_COUNT_VARIANCE` | WMS | Écarts d'inventaire valorisés | AMOUNT | ↓ |  |  | SESSION |  |
| `INV_COVERAGE_DAYS` | WMS | Couverture du stock (rotation) | DAYS | ↓ | 30.0000 | 45.0000 | ITEM |  |
| `INV_NEAR_EXPIRY` | WMS | Stock proche DLC | AMOUNT | ↓ |  |  | ITEM |  |
| `INV_STOCK_VALUE` | WMS | Valeur du stock | AMOUNT | ↓ |  |  | ITEM |  |
| `MNT_AVAILABILITY` | MAINTENANCE | Disponibilité des équipements | PERCENT | ↑ | 97.0000 | 93.0000 | EQUIPMENT |  |
| `MNT_COST` | MAINTENANCE | Coût de maintenance | AMOUNT | ↓ |  |  | EQUIPMENT |  |
| `MNT_MTBF` | MAINTENANCE | MTBF (temps moyen entre pannes) | HOURS | ↑ | 500.0000 | 200.0000 | EQUIPMENT |  |
| `MNT_MTTR` | MAINTENANCE | MTTR (temps moyen de réparation) | HOURS | ↓ | 6.8000 | 8.0000 | EQUIPMENT |  |
| `MNT_PREVENTIVE_ON_TIME` | MAINTENANCE | Préventif réalisé à l'échéance | PERCENT | ↑ | 90.0000 | 80.0000 | EQUIPMENT |  |
| `PAY_MASS` | HR | Masse salariale chargée | AMOUNT | ↓ |  |  | COST_CENTER | oui |
| `PRD_DOWNTIME` | PRODUCTION | Heures d'arrêt de production | HOURS | ↓ | 8.0000 | 16.0000 | REASON,ORDER |  |
| `PRD_SCRAP_RATE` | PRODUCTION | Taux de rebut | PERCENT | ↓ | 3.0000 | 5.0000 | ITEM,ORDER |  |
| `PRD_SCRAP_VALUE` | PRODUCTION | Valeur des rebuts | AMOUNT | ↓ |  |  | ITEM,ORDER |  |
| `PRD_VOLUME` | PRODUCTION | Volume produit | KG | ↑ |  |  | ITEM,ORDER |  |
| `PRD_YIELD` | PRODUCTION | Rendement matière réel | PERCENT | ↑ | 70.0000 | 65.0000 | ITEM,ORDER |  |
| `PRD_YIELD_GAP` | PRODUCTION | Écart de rendement au standard (points) | PERCENT | ↑ | -1.0000 | -3.0000 | ITEM,ORDER |  |
| `PUR_LEAD_TIME` | PURCHASING | Délai demande d'achat → commande | DAYS | ↓ | 5.0000 | 10.0000 | SUPPLIER |  |
| `PUR_SPEND` | PURCHASING | Achats facturés | AMOUNT | ↓ |  |  | SUPPLIER |  |
| `PUR_SUPPLIER_ON_TIME` | PURCHASING | Ponctualité des fournisseurs | PERCENT | ↑ | 90.0000 | 80.0000 | SUPPLIER |  |
| `QUA_NC_COST` | QUALITY | Coût des non-conformités | AMOUNT | ↓ |  |  | SEVERITY,SOURCE |  |
| `QUA_NC_COUNT` | QUALITY | Non-conformités déclarées | COUNT | ↓ | 10.0000 | 20.0000 | SEVERITY,SOURCE |  |
| `QUA_RELEASE_DAYS` | QUALITY | Délai de libération des lots | DAYS | ↓ | 2.0000 | 4.0000 | ORIGIN |  |
| `SAL_DSO` | FINANCE | DSO (délai moyen d'encaissement) | DAYS | ↓ | 45.0000 | 60.0000 |  |  |
| `SAL_LEAD_TIME` | SALES | Délai commande → livraison | DAYS | ↓ | 3.0000 | 5.0000 | CUSTOMER |  |
| `SAL_MARGIN` | SALES | Marge brute | AMOUNT | ↑ |  |  | CUSTOMER,CHANNEL,ITEM,SALESPERSON |  |
| `SAL_MARGIN_PCT` | SALES | Taux de marge | PERCENT | ↑ | 15.0000 | 8.0000 | CUSTOMER,CHANNEL,ITEM,SALESPERSON |  |
| `SAL_OVERDUE` | FINANCE | Encours clients échu | AMOUNT | ↓ |  |  | AGING,CUSTOMER |  |
| `SAL_REVENUE` | SALES | Chiffre d'affaires net | AMOUNT | ↑ |  |  | CUSTOMER,CHANNEL,ITEM,SALESPERSON |  |
| `SAL_SERVICE_RATE` | SALES | Taux de service (livré à temps) | PERCENT | ↑ | 95.0000 | 90.0000 | CUSTOMER |  |
| `WMS_LINES_PER_HOUR` | WMS | Lignes préparées par heure | RATIO | ↑ | 20.0000 | 10.0000 | PICKER |  |
| `WMS_ON_TIME_PICK` | WMS | Préparations expédiées à l'heure (24 h) | PERCENT | ↑ | 95.0000 | 90.0000 |  |  |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
