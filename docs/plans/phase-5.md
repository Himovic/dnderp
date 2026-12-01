# Phase 5 — Ventes (O2C), CRM, logistique, points de vente, portail client

Référence : cahier des charges §8.2 (O2C, PCI 0 à 7), exigences VEN-030 à VEN-040, EXT-0091 à EXT-0135,
scénarios SCE-005, SCE-006, SCE-009 à SCE-012, démonstration D02.

## Modules
| Module | Contenu |
| --- | --- |
| `sales` | Tarifs datés (groupe de prix, client), grilles de remise et promotions ; devis et commandes ; contrôle d'encours ; allocation via `WarehouseOrders` ; bons de livraison avec preuve de livraison ; facturation rapprochée commande ↔ BL ↔ facture ; avoirs ; balance âgée et relances ; encaissements et lettrage |
| `crm` | Pistes et opportunités (étapes, probabilité, montant), activités planifiées, conversion en client (tiers soumis à validation du propriétaire de la donnée) |
| `logistics` | Véhicules, chauffeurs, tournées regroupant les BL, ordre de passage, émargement (POD) par le chauffeur, relevés de température, coût de transport |
| `pos` | Caisses des magasins, sessions (fond de caisse, clôture avec comptage et écart), tickets en double unité (pesée), paiements, sortie de stock FEFO de l'emplacement magasin, Z de caisse comptabilisé ; file hors ligne (PWA) |
| `customerportal` | Compte externe relié explicitement à un client (même principe qu'ADR 0011) : catalogue tarifé, commandes (soumises aux mêmes contrôles), factures, relevé |

## Contrôles O2C (règles système bloquantes, test nominal + test de violation)
| PCI | Règle | Mise en œuvre |
| --- | --- | --- |
| PCI 0 | Prix conforme au tarif ; remise hors barème validée par la Direction commerciale | `O2C_PCI_0_PRICE_OVERRIDE` (bloquant), `O2C_PCI_0_DISCOUNT_ABOVE_GRID` → workflow d'approbation ; SoD rôle `SOD_O2C_0` |
| PCI 1 | Encours + factures échues vs plafond → blocage automatique ; déblocage par le crédit (jamais le commercial) | `O2C_PCI_1_CREDIT_LIMIT`, `O2C_PCI_1_OVERDUE` ; permission `sales:credit:validate` ; SoD `SOD_O2C_1` |
| PCI 2 | Allocation uniquement par le système (FEFO/FIFO) | réservation via `WarehouseOrders` ; SoD `SOD_O2C_2` |
| PCI 3 | Contrôle final de préparation par un autre utilisateur | phase 4 (`O2C_PICKING_CONTROL`, `WMS_CONTROL_MISMATCH`) |
| PCI 4 | Pas de facture sans BL émargé (POD) | `O2C_PCI_4_POD_REQUIRED` ; SoD `SOD_O2C_4` / `SOD_O2C_4B` |
| PCI 5 | Rapprochement commande ↔ BL ↔ facture (quantités et montants), RC/NIF du client authentifiés | invariant de facturation à partir des BL ; `O2C_PCI_5_CUSTOMER_ID` ; SoD `SOD_O2C_5` |
| PCI 6 | Balance âgée, relances, avoir validé par un autre utilisateur que le créateur et jamais par le recouvrement | `O2C_CREDITNOTE` (exécution), `SOD_O2C_6` |
| PCI 7 | Encaissement lettré ; double contrôle du lettrage | `CUSTOMER_RECEIPT` + lettrage ; SoD `SOD_O2C_7` (trésorerie) |

Points de vente : `POS_CASH_VARIANCE` (écart de caisse au-delà du seuil → validation du responsable),
clôture de session par un autre utilisateur que le caissier (`POS_SESSION_CLOSE`).

## Comptabilisation
`CUSTOMER_INVOICE` (411 / ventes par compte de revenu paramétré / TVA / timbre), `CUSTOMER_CREDIT_NOTE`,
`CUSTOMER_RECEIPT`, `POS_DAILY_SALES` (caisse / ventes / TVA) ; le coût des marchandises vendues est déjà
comptabilisé à l'expédition (`GOODS_ISSUE`, ADR 0012).

## Tests
`SalesOrderIT` (tarif, remise, encours, allocation, reliquat), `InvoicingIT` (POD, rapprochement, avoir,
encaissement et lettrage), `CrmIT`, `LogisticsIT`, `PosIT`, `CustomerPortalIT` ; E2E `phase5-sales` : D02,
SCE-009 à SCE-012.

## Critères d'acceptation
D02 et SCE-005, SCE-006, SCE-009 à SCE-012 verts ; chaque PCI O2C avec test nominal et test de violation ;
stock = comptabilité et 411 = factures ouvertes après le cycle complet.
