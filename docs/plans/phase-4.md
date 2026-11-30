# Phase 4 — Stocks, entrepôt, mobile, étiquettes

## Critères d'acceptation (§11)
Stock en double unité (pièces + poids réel) par lot, emplacement et statut, alimenté par les réceptions
d'achat ; FEFO strict ; lots bloqués non allouables ; transferts inter-sites tracés ; inventaires
tournants et annuels avec validation des écarts ; valorisation (CUMP, frais d'approche) rapprochée de la
comptabilité à la clôture ; étiquettes GS1-128 ; terminal mobile (réception, rangement, picking,
inventaire) ; D03 (traçabilité d'un lot) et SCE-013 à SCE-022 verts.

## Modules
| Module | Contenu | API publique |
| --- | --- | --- |
| `inventory` | registre des mouvements immuable (correction par contre-passation), soldes par article × lot × emplacement × statut en double unité, lots (origine, DLC/DDM, statut AVAILABLE / QUARANTINE / BLOCKED / NC), entrée en stock depuis `GoodsReceived` (quai de réception ou zone de quarantaine) et décisions qualité, réservations et allocation FEFO excluant les lots non disponibles, transferts inter-sites (expédié / en transit / reçu), inventaires tournants et annuels (comptage à l'aveugle, écarts, validation), ajustements validés par un autre utilisateur avec seuil de valeur, valorisation au CUMP par société et article (revalorisation par `LandedCostsAllocated`), alertes de péremption, contrôle de clôture stock = comptes de stock, traçabilité amont/aval d'un lot | `StockService` (disponible, réserver, sortir, transférer), `InventoryEvents` |
| `warehouse` | règles de rangement paramétrables (condition de stockage → zones), tâches de rangement et de préparation, picking FEFO guidé par scan (emplacement, article, lot, quantité), contrôle de préparation avant expédition, cross-docking, comptage mobile synchronisé, étiquettes GS1-128 (GTIN, lot, DLC, poids net) en ZPL et PDF | `WarehouseTasks` |
| frontend `mobile` | interface terminal (PWA, plein écran, gros boutons, lecture code-barres par douchette ou caméra) : réception, rangement, picking, inventaire, consultation d'un lot | — |

## Contrôles internes
| Contrôle | Règle système |
| --- | --- |
| P2Pr PCI 3 — FEFO et pesée | allocation FEFO imposée ; sortie d'un lot non proposé refusée sauf dérogation motivée (`INV_FEFO_OVERRIDE`, WARN/BLOCK) ; poids réel obligatoire pour les articles à poids variable |
| Q2R PCI 2/3 — statuts qualité | seuls les rôles qualité changent un statut QUARANTINE/BLOCKED/NC ; double validation AQ pour libérer (`Q2R_RELEASE_DOUBLE_VALIDATION`) ; lot bloqué non allouable (SCE-015) |
| Q2R PCI 4 — destruction | rebut au-delà du seuil (5 M DA, paramètre) validé par la Direction (`INV_SCRAP_THRESHOLD`) |
| P2Pr PCI 6 / SoD P2PR_6 | le magasinier valide le physique ; l'ajustement de valeur est validé par le contrôle de gestion (`INV_ADJUSTMENT`, seuil `INV_ADJUSTMENT_VALUE`) |
| Clôture | `INV_STOCK_EQUALS_LEDGER` : valeur du stock = soldes des comptes de stock (ClosingCheck) |

## Décisions
- Le module `inventory` porte la valorisation et le stock physique ; `purchasing` reste propriétaire de la
  comptabilisation des réceptions (ADR 0011) : l'entrée en stock depuis `GoodsReceived` ne recomptabilise
  pas, elle valorise au prix de réception puis au coût rendu après clôture du dossier d'import.
- Application mobile : PWA dans le frontend Angular (route `/mobile`), installable sur les terminaux
  Android ; lecture par douchette (clavier) et par caméra (API BarcodeDetector) — ADR 0012.
- Étiquettes : modèles paramétrables (ZPL pour imprimantes thermiques, PDF A6 sinon), contenu GS1-128.

## Tests prévus
`StockLedgerIT`, `AllocationIT` (FEFO, lot bloqué), `TransferIT`, `CountIT`, `ValuationIT`,
`WarehouseTaskIT`, `LabelTest`, E2E `[D03]`, `[SCE-013]`..`[SCE-022]`.
