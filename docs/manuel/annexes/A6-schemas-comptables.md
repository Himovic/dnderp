---
title: Annexe A6 — Schémas de comptabilisation
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A6 — Schémas de comptabilisation

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Schémas de comptabilisation : chaque événement métier (`Ledger.post(PostingRequest)`) est traduit en écriture par un schéma paramétré — aucun compte n'est écrit en dur dans le code. Une ligne indique le sens, le montant utilisé (`net`, `vat`, `gross`, `amount`…), le compte fixe ou la variable de compte fournie par l'événement (`accountVar`), et les options (tiers, échéance, analytique).

| Événement | Journal | Description | Lignes (D/C compte (montant, options)) |
|---|---|---|---|
| `ASSET_ACQUISITION` | IMMO | Acquisition d'immobilisation | D var:assetAccount (net)<br>D 4456 (vat)<br>C 404 (gross, partner, dueDate) |
| `ASSET_DISPOSAL` | IMMO | Sortie d'immobilisation (amortissements, VNC, valeur brute) | D var:depreciationAccount (accumulated)<br>D 652 (netBookValue, analytic)<br>C var:assetAccount (cost) |
| `ASSET_SALE` | IMMO | Produit de cession d'immobilisation | D 467 (proceeds, partner)<br>C 752 (proceeds, analytic) |
| `BANK_FEES` | BQ | Frais bancaires | D 627 (amount, analytic)<br>C var:bankAccount (amount) |
| `CUSTOMER_CREDIT_NOTE` | VTE | Avoir client | D var:revenueAccount (net, analytic)<br>D 4457 (vat)<br>C 411 (gross, partner) |
| `CUSTOMER_INVOICE` | VTE | Facture client (client TTC, ventes HT, TVA collectée, timbre) | D 411 (gross, partner, dueDate)<br>C var:revenueAccount (net, analytic)<br>C 4457 (vat)<br>C 447 (stamp) |
| `CUSTOMER_RECEIPT` | BQ | Encaissement client | D var:bankAccount (amount)<br>C 411 (amount, partner) |
| `DEPRECIATION` | IMMO | Dotation aux amortissements | D 681 (amount, analytic)<br>C var:depreciationAccount (amount) |
| `EXPENSE_PAYMENT` | BQ | Remboursement de note de frais | D 467 (value)<br>C var:bankAccount (value) |
| `EXPENSE_REPORT` | OD | Note de frais contrôlée | D var:expenseAccount (net, analytic)<br>D 4456 (vat)<br>C 467 (total) |
| `GOODS_ISSUE` | STK | Sortie de stock expédiée (coût des marchandises) | D var:expenseAccount (value, analytic)<br>C var:stockAccount (value) |
| `GOODS_RECEIPT` | STK | Réception de stock (stock / factures non parvenues) | D var:stockAccount (value)<br>C 408 (value, partner) |
| `IMPORT_VAT` | ACH | TVA à l'importation déductible | D 4456 (vat)<br>C var:counterAccount (vat, partner) |
| `INVENTORY_ADJUSTMENT` | STK | Écart d'inventaire | D 603 (loss, analytic)<br>C var:stockAccount (loss)<br>D var:stockAccount (gain)<br>C 603 (gain, analytic) |
| `INVENTORY_OPENING` | STK | Reprise du stock initial (migration) | D var:stockAccount (value)<br>C var:counterAccount (value) |
| `LANDED_COST` | ACH | Frais d'approche à l'import incorporés au coût d'entrée | D var:stockAccount (amount, analytic)<br>C var:counterAccount (amount, partner) |
| `LIVESTOCK_LOSS` | STK | Mortalité du cheptel | D var:lossAccount (value, analytic)<br>C var:livestockAccount (value) |
| `LIVESTOCK_PURCHASE` | ACH | Achat de bétail vif | D var:livestockAccount (value)<br>C 401 (value, partner, dueDate) |
| `LIVESTOCK_SALE` | VTE | Vente de bétail vif | D 411 (gross, partner, dueDate)<br>C var:revenueAccount (net, analytic)<br>C 4457 (vat)<br>D var:costAccount (cost, analytic)<br>C var:livestockAccount (cost) |
| `LIVESTOCK_TRANSFER` | STK | Abattage : cheptel vers stock de carcasses | D var:stockAccount (value)<br>C var:livestockAccount (value) |
| `MAINTENANCE_CONSUMPTION` | STK | Pièces de rechange consommées par un OT de maintenance | D var:expenseAccount (value, analytic)<br>C var:stockAccount (value) |
| `PAYROLL` | PAIE | Paie (brut, retenues, net à payer) | D 631 (gross, analytic)<br>D 635 (employerContributions, analytic)<br>C 431 (socialContributions)<br>C 442 (irg)<br>C 421 (net, partner) |
| `PAYROLL_PAYMENT` | BQ | Virement des salaires | D 421 (value, partner)<br>C var:bankAccount (value) |
| `POS_CASH_VARIANCE` | CAI | Écart de caisse | D var:lossAccount (loss, analytic)<br>C var:cashAccount (loss)<br>D var:cashAccount (gain)<br>C var:gainAccount (gain, analytic) |
| `POS_DAILY_SALES` | VTE | Ventes comptoir du jour (Z de caisse) | D var:cashAccount (gross)<br>C var:revenueAccount (net, analytic)<br>C 4457 (vat) |
| `PRODUCTION_CONSUMPTION` | STK | Consommation de matières par un OF (encours) | D var:wipAccount (value)<br>C var:stockAccount (value) |
| `PRODUCTION_OUTPUT` | STK | Entrée en stock de la production (sortie d'encours) | D var:stockAccount (value)<br>C var:wipAccount (value) |
| `PRODUCTION_SUBCONTRACT` | STK | Prestation de sous-traitance incorporée à l'encours | D var:wipAccount (value)<br>C var:accrualAccount (value, partner) |
| `PRODUCTION_VARIANCE` | STK | Écart de production à la clôture de l'OF | D var:varianceAccount (loss, analytic)<br>C var:wipAccount (loss)<br>D var:wipAccount (gain)<br>C var:varianceAccount (gain, analytic) |
| `PURCHASE_RECEIPT` | ACH | Réception achat (stock ou charge / factures non parvenues) | D var:receiptAccount (value, analytic)<br>C 408 (value, partner) |
| `STOCK_CONSUMPTION` | STK | Consommation de stock | D var:expenseAccount (value, analytic)<br>C var:stockAccount (value) |
| `SUPPLIER_CREDIT_NOTE` | ACH | Avoir fournisseur | D 401 (gross, partner)<br>C var:expenseAccount (net, analytic)<br>C 4456 (vat) |
| `SUPPLIER_INVOICE` | ACH | Facture fournisseur (charge HT, TVA déductible, fournisseur TTC) | D var:expenseAccount (net, analytic)<br>D 4456 (vat)<br>C 401 (gross, partner, dueDate) |
| `SUPPLIER_INVOICE_MATCHED` | ACH | Facture fournisseur rapprochée (solde des factures non parvenues, écart de prix, TVA) | D 408 (received, partner)<br>D var:varianceAccount (variance, analytic)<br>D 4456 (vat)<br>C 401 (gross, partner, dueDate) |
| `SUPPLIER_PAYMENT` | BQ | Règlement fournisseur | D 401 (amount, partner)<br>C var:bankAccount (amount) |
| `VAT_SETTLEMENT` | OD | Liquidation de la TVA (G50) | D 4457 (collected)<br>C 4456 (deductible)<br>C 4455 (payable) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
