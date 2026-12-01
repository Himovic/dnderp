# Phase 6 — Production, planification (APS), bétail vif

Référence : cahier des charges §8.3 (P2Pr, PCI 0 à 6), exigences PRO-084 à PRO-097, EXT-0181 à EXT-0225,
scénarios SCE-023 à SCE-026, démonstration D04.

## Modules
| Module | Contenu |
| --- | --- |
| `production` | Postes de charge, nomenclatures d'assemblage et inversées (découpe : une carcasse → découpes, sous-produits et déchets avec rendements standard), validation des nomenclatures par un autre utilisateur, gammes ; OF (création, lancement contrôlé, consommations par lot, déclarations de production en double unité, rebuts et arrêts, clôture financière) ; généalogie des lots ; encours |
| `planning` | Prévisions de ventes datées, PDP/CBN (besoins nets = besoins − stock disponible − OF ouverts), ordres planifiés FAB/ACHAT validés par le planificateur, charge des postes vs capacité, ordonnancement à capacité finie |
| `livestock` | Parcs, animaux identifiés (boucle), achats de bétail vif (poids vif, prix au kg), pesées, inspections vétérinaires, mortalité, ventes de vif, abattage (lot de carcasses créé en stock, rendement carcasse) |

## Contrôles P2Pr (bloquants, test nominal + test de violation)
| PCI | Règle | Mise en œuvre |
| --- | --- | --- |
| PCI 0 | Prévisions fraîches ; seul le planificateur valide le CBN | `PLN_FORECAST_STALE` (alerte) ; `planning:mrp:validate` ; SoD le commercial propose, le planificateur valide |
| PCI 1 | Charge des postes ≤ capacité avant validation du plan | `PLN_CAPACITY_EXCEEDED` (bloquant, dérogation motivée par l'ordonnancement) |
| PCI 2 | Pas de lancement d'OF avec manquants critiques ; créateur ≠ lanceur | `PRD_MISSING_COMPONENTS` ; SoD `P2PR_ORDER_LAUNCH` |
| PCI 3 | Lots prélevés FEFO/FIFO, pesée systématique | réservation FEFO au lancement, sortie par lot avec poids (`INV_FEFO_OVERRIDE`) |
| PCI 4 | Déclarations en temps réel, rebuts obligatoires ; la production ne modifie pas les ratios | nomenclature validée par un autre utilisateur, figée sur l'OF ; déclaration de clôture exige rebuts/déchets déclarés ; SoD `SOD_P2PR_4` |
| PCI 5 | Lots produits en quarantaine, libérés par la qualité uniquement | réception en `QUARANTINE` ; libération à double validation (phase 4) ; SoD `SOD_P2PR_5` |
| PCI 6 | Clôture financière par le contrôle de gestion, analyse des écarts | `production:costing:validate`, écart de rendement et de coût comptabilisé (`PRODUCTION_VARIANCE`) |
| LIV | Abattage uniquement d'animaux inspectés aptes (ante-mortem récent) | `LIV_ANTE_MORTEM_REQUIRED` |

## Comptabilisation
`PRODUCTION_CONSUMPTION` (encours 33 / stock), `PRODUCTION_OUTPUT` (stock produits / encours),
`PRODUCTION_VARIANCE` (écart d'incorporation), `LIVESTOCK_PURCHASE`, `LIVESTOCK_MORTALITY`, `LIVESTOCK_SALE`.

## Tests
`ProductionOrderIT` (cycle OF découpe, manquants, SoD lancement, quarantaine, clôture, généalogie), `PlanningIT`
(CBN, capacité, ordonnancement), `LivestockIT` (achat, inspection, abattage, rendement) ; E2E `phase6-production` :
D04, SCE-023 à SCE-026.
