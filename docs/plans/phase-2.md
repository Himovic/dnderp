# Phase 2 — Finance, trésorerie, fiscalité, immobilisations, budgets, consolidation

## Critères d'acceptation (§11)
Cycle comptable complet, clôture mensuelle avec contrôles, rapprochement bancaire, états SCF, D07 vert.

## Modules
| Module | Contenu | API publique |
| --- | --- | --- |
| `finance` | plan comptable SCF (classes 1-7) et plans multiples, exercices/périodes (fermeture par module), journaux paramétrables, écritures (équilibre, numérotation sans trou par journal et exercice, immuables après validation, extourne), écritures récurrentes, lettrage auto/manuel/partiel avec seuil d'écart, échéances, balance âgée, axes analytiques illimités (obligation par compte, ventilation par clés, contrôle 100 %), schémas de comptabilisation paramétrables par type d'événement, pièces justificatives obligatoires par journal/seuil, cours de change datés, états (grand-livre, balances générale et auxiliaire, journaux, bilan, TCR, flux de trésorerie), clôture mensuelle/annuelle avec contrôles bloquants et mesure du délai | `Ledger` (posting, soldes, postes ouverts), `FinanceEvents` |
| `treasury` | comptes bancaires multi-devises et mandats de signature à seuils, import de relevés (modèles CSV paramétrables), rapprochement automatique par règles + exceptions + état de rapprochement, propositions de paiement → ordres de virement à double signature, contrôle anti-fraude RIB (changement récent / contre-appel), fichiers de virement, caisses, chèques/effets, prévisions de trésorerie prévu/réalisé | `TreasuryEvents` |
| `tax` | tables datées des taxes (TVA, timbre, IBS, IRG, retenues…), ajout/retrait de taxe sans code, calcul TVA, droit de timbre sur paiements en espèces, état préparatoire G50 | `TaxEngine` |
| `assets` | fiches, composants, mise en service, amortissements linéaire/dégressif, plans, cessions/rebuts, comptabilisation, inventaire physique | — |
| `budget` | budgets versionnés (initial/révisé) par compte × axe × période, engagements, contrôle budgétaire (blocage/alerte paramétrable) | `BudgetControl` |
| `consolidation` | table de passage SCF → plan groupe, conversion DZD → EUR (clôture/moyen), éliminations intra-groupe, liasse exportable | — |

## Décisions
- Les écritures validées sont immuables : correction par extourne (écriture inverse liée).
- Comptabilisation automatique synchrone via `Ledger.post(PostingRequest)` dans la transaction du
  document source, selon le schéma paramétré de l'événement (aucun compte codé en dur).
- Montants en DZD scale 2 ; devises avec cours daté (type SPOT/MOYEN/CLÔTURE).
- Rôle `TREASURER` et signataires sous mandat (ADR 0009) ; consolidation intégrale/proportionnelle,
  conversion clôture/moyen, éliminations paramétrées (ADR 0010).
- Contrôles PCI paramétrables ajoutés : `TRS_RIB_RECENT_CHANGE` (WARN), `BUDGET_EXCEEDED` (BLOCK),
  `CONSO_IC_MISMATCH` (WARN, seuil 1) ; règles d'exécution `TRS_PAYMENT_DOUBLE_SIGNATURE`,
  `TRS_RIB_ENTRY_SIGNATURE`, `TRS_MANDATE_SELF_GRANT`, `ASSET_VALIDATION`, `ASSET_DISPOSAL`,
  `BUDGET_VALIDATION`, `BUDGET_OVERRIDE` ; contrôles de clôture contribués par les modules
  (`TRS_BANK_RECONCILED`, `ASSETS_DEPRECIATION_POSTED`).

## Tests d'acceptation
| Critère | Tests |
| --- | --- |
| Cycle comptable (saisie, validation par un autre comptable, extourne, lettrage, analytique) | `LedgerIT` |
| Clôture mensuelle avec contrôles bloquants | `LedgerIT`, `TreasuryIT` (rapprochement), `AssetIT` (dotations) |
| Rapprochement bancaire (import, automatique, exceptions, état) | `TreasuryIT`, E2E `[SCE-008]` |
| Paiements à double signature, anti-fraude RIB | `TreasuryIT` (3 tests), E2E D07 |
| Fiscalité (TVA, timbre, IRG, G50, liquidation) | `TaxIT` |
| Immobilisations (linéaire/dégressif, cession, inventaire) | `DepreciationScheduleTest`, `AssetIT` |
| Budgets (versions, contrôle bloquant/alerte, dépassement autorisé) | `BudgetIT` |
| Consolidation (conversion, éliminations, minoritaires, écart intra-groupe) | `ConsolidationIT` |
| D07 — facture, règlement, rapprochement, analytique, reporting | E2E `phase2-finance` |
