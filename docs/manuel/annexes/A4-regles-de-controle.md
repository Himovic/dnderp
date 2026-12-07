---
title: Annexe A4 — Règles de contrôle interne (PCI)
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A4 — Règles de contrôle interne (PCI)

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Règles de contrôle interne (PCI) créées au démarrage par les modules (`ConfigurationCatalog`), jamais écrasées ensuite. Chaque règle a un mode : `BLOCK` (l'opération est refusée avec le code de la règle), `WARN` (l'opération passe et un avertissement est journalisé) ou `OFF`. Le seuil éventuel est comparé par `ControlRules.enforce` / `enforceMax`. Une société peut surcharger mode et seuil par l'API (`PUT /api/v1/platform/control-rules/{id}`, `POST /api/v1/platform/control-rules/{code}/company-override`, permission `platform:parameter:admin`) ou par un package de transport de configuration ; chaque changement est audité. Liste exportable depuis **Administration → Console**.

| Préfixe | Règles |
|---|---|
| BI | 3 |
| BUDGET | 1 |
| CLOSING | 6 |
| COLD | 1 |
| CONSO | 1 |
| EXP | 2 |
| FIN | 1 |
| HR | 9 |
| IMP | 1 |
| INT | 3 |
| INV | 9 |
| LIV | 1 |
| LOG | 1 |
| MD | 2 |
| MNT | 5 |
| O2C | 6 |
| OPS | 4 |
| PAY | 2 |
| PCI | 5 |
| PLN | 2 |
| POS | 1 |
| PRD | 4 |
| QUA | 5 |
| SAL | 1 |
| SEC | 1 |
| TRS | 1 |
| WMS | 3 |

| Code | Mode par défaut | Seuil | Description |
|---|---|---|---|
| `BI_ALERT_COMMENT_REQUIRED` | BLOCK |  | Acquittement d'une alerte KPI sans analyse (10 caractères minimum) |
| `BI_EXPORT_PURPOSE_REQUIRED` | BLOCK |  | Export d'un indicateur confidentiel sans motif |
| `BI_KPI_SLOW` | WARN | 2000 | Durée de calcul d'un indicateur au-delà du seuil (ms) |
| `BUDGET_EXCEEDED` | BLOCK |  | Engagement au-delà du disponible budgétaire (sauf dépassement autorisé) |
| `CLOSING_FIN_ACCRUALS_REVIEWED` | WARN |  | Clôture : factures non parvenues revues (information) |
| `CLOSING_FIN_AUXILIARY_EQUALS_GENERAL` | BLOCK |  | Clôture : auxiliaires égaux au général (tiers renseigné) |
| `CLOSING_FIN_BALANCED` | BLOCK |  | Clôture : écritures validées équilibrées |
| `CLOSING_FIN_NO_DRAFT_ENTRIES` | BLOCK |  | Clôture : aucune écriture en brouillon sur la période |
| `CLOSING_FIN_NUMBERING_CONTINUOUS` | BLOCK |  | Clôture : numérotation continue des écritures par journal et exercice |
| `CLOSING_FIN_SUSPENSE_ACCOUNT_ZERO` | BLOCK |  | Clôture : compte d’attente 471 soldé |
| `COLD_EXCURSION_AUTO_BLOCK` | BLOCK |  | Excursion confirmée : blocage automatique des lots stockés sous le capteur (BLOCK) ou alerte seule |
| `CONSO_IC_MISMATCH` | WARN | 1 | Écart entre soldes réciproques intra-groupe supérieur au seuil |
| `EXP_POLICY_EXCEEDED` | BLOCK |  | Dépense au-delà du barème sans justification |
| `EXP_RECEIPT_REQUIRED` | BLOCK |  | Justificatif obligatoire au-delà du seuil |
| `FIN_PAYMENT_TERM_EXCEEDED` | BLOCK | 365 | Échéancier : délai de paiement maximal (jours) entre l’écriture et l’échéance |
| `HR_ATTENDANCE_REQUIRED` | BLOCK |  | PCI 3 : paiement d’une formation sans feuille de présence |
| `HR_CALIBRATION_REQUIRED` | BLOCK |  | PCI 4 : évaluations non calibrées par la DRH |
| `HR_EXIT_INCOMPLETE` | BLOCK |  | PCI 5 : sortie sans décharge signée ni révocation des accès |
| `HR_LEAVE_BALANCE_INSUFFICIENT` | BLOCK |  | Congé annuel au-delà du solde disponible |
| `HR_ONBOARDING_INCOMPLETE` | BLOCK |  | PCI 1 : entrée en paie avec un dossier administratif incomplet |
| `HR_POSITION_NOT_BUDGETED` | BLOCK |  | PCI 0 : recrutement sans poste vacant au plan d’effectif |
| `HR_RAISE_ENVELOPE` | BLOCK |  | PCI 4 : augmentations proposées au-delà de l’enveloppe validée |
| `HR_SALARY_OUT_OF_GRID` | BLOCK |  | PCI 0 : salaire hors grille sans dérogation motivée de la DRH |
| `HR_TRAINING_BUDGET` | BLOCK |  | PCI 3 : formation au-delà du budget annuel |
| `IMP_DOCUMENTS_MISSING` | BLOCK |  | Dédouanement sans les documents obligatoires (facture, connaissement, certificats) |
| `INT_DISCARD_REASON_REQUIRED` | BLOCK |  | Abandon d'un message d'interface sans motif (10 caractères minimum) |
| `INT_ERROR_RATE` | WARN | 5 | Taux d'erreur d'une interface au-delà du seuil (%) |
| `INT_FIX_REASON_REQUIRED` | BLOCK |  | Correction du contenu d'un message sans motif (10 caractères minimum) |
| `INV_ADJUSTMENT_VALUE` | BLOCK | 1000000 | Écarts d’inventaire au-delà du seuil : validation par la Direction (DA) |
| `INV_FEFO_OVERRIDE` | BLOCK |  | P2Pr PCI 3 : sortie d’un lot alors qu’un lot à péremption plus proche est disponible (FEFO) |
| `INV_LOT_EXPIRED_RECEIPT` | BLOCK |  | Réception d’un lot déjà périmé |
| `INV_LOT_EXPIRY_MISMATCH` | BLOCK |  | Lot déjà connu reçu avec une autre date de péremption |
| `INV_LOT_EXPIRY_REQUIRED` | BLOCK |  | Lot d’un article géré en lot avec durée de vie sans date de péremption |
| `INV_LOT_SHELF_LIFE` | BLOCK | 0 | Durée de vie résiduelle minimale à réception (% de la durée de vie, 0 = sans contrôle) |
| `INV_REVALUATION_VARIANCE` | BLOCK | 20 | Réévaluation du CUMP au-delà de l’écart (%) : validation par la Direction |
| `INV_SCRAP_THRESHOLD` | BLOCK | 5000000 | Q2R PCI 4 : rebut au-delà du seuil réservé à la Direction (DA) |
| `INV_VALUATION_RECONCILED` | BLOCK |  | Valorisation du stock non rapprochée des comptes de stock : validation refusée |
| `LIV_ANTE_MORTEM_REQUIRED` | BLOCK |  | Abattage d’un animal sans inspection ante-mortem apte récente ou en délai d’attente |
| `LOG_TEMPERATURE_EXCURSION` | BLOCK |  | Clôture d’une tournée avec rupture de la chaîne du froid non acquittée par la qualité |
| `MD_DUAL_QTY_TOLERANCE` | BLOCK | 0 | Écart entre poids réel et poids nominal × pièces au-delà de la tolérance de l'article |
| `MD_PARTNER_ADDRESS_REQUIRED` | WARN |  | Validation d'un client / fournisseur sans adresse de facturation |
| `MNT_CONTRACT_CEILING` | BLOCK |  | Prestation sous contrat au-delà du plafond du contrat prestataire |
| `MNT_PERMIT_REQUIRED` | BLOCK |  | PCI 2 : démarrage d’un OT sur équipement critique sans permis de travail ni consignation |
| `MNT_REPORT_INCOMPLETE` | BLOCK |  | PCI 4 : heures réelles, compte rendu et pièces consommées obligatoires |
| `MNT_SUBCONTRACT_THRESHOLD` | BLOCK | 500000 | PCI 1 : prestation externe au-delà du seuil d’engagement → demande d’achat |
| `MNT_VALUATION_INCOMPLETE` | BLOCK |  | PCI 6 : clôture d’un OT dont des prestations externes ne sont pas validées |
| `O2C_PCI_0_DISCOUNT_ABOVE_GRID` | BLOCK |  | PCI 0 : remise hors barème soumise à la Direction commerciale |
| `O2C_PCI_0_PRICE_OVERRIDE` | BLOCK |  | PCI 0 : prix saisi différent du tarif en vigueur |
| `O2C_PCI_1_CREDIT_LIMIT` | BLOCK |  | PCI 1 : encours supérieur au plafond de crédit (blocage de la commande) |
| `O2C_PCI_1_OVERDUE` | BLOCK |  | PCI 1 : factures échues impayées (blocage de la commande) |
| `O2C_PCI_4_POD_REQUIRED` | BLOCK |  | PCI 4 : facturation sans BL émargé |
| `O2C_PCI_5_CUSTOMER_ID` | BLOCK |  | PCI 5 : RC et NIF du client obligatoires sur la facture |
| `OPS_BACKUP_ENCRYPTED` | BLOCK |  | Une sauvegarde non chiffrée est refusée comme sauvegarde valide |
| `OPS_BACKUP_RPO` | BLOCK | 26 | Âge maximal (heures) de la dernière sauvegarde réussie et vérifiée — au-delà : incident |
| `OPS_DEPLOY_DOWNGRADE` | BLOCK |  | Démarrage refusé d’une version applicative antérieure à la dernière déployée dans l’environnement |
| `OPS_DR_TARGETS` | BLOCK |  | Un exercice PRA hors objectifs RTO / RPO ou sans chaîne d’audit intègre ne peut pas être validé |
| `PAY_MASS_VARIATION` | BLOCK | 10 | PCI 2 : variation de la masse salariale M/M-1 au-delà du seuil (%) sans justification |
| `PAY_OVERTIME_CAP` | BLOCK | 32 | PCI 2 : heures supplémentaires mensuelles au-delà du plafond |
| `PCI_P2P_2_MIN_QUOTES` | BLOCK |  | PCI 2 : nombre minimal de devis non atteint |
| `PCI_P2P_3_PO_EXCEEDS_REQUISITION` | BLOCK |  | PCI 3 : BC supérieur à la DA approuvée au-delà de la tolérance |
| `PCI_P2P_4_LATE_RECEIPT` | WARN |  | PCI 4 : BR saisi au-delà du délai |
| `PCI_P2P_5_QTY_NOT_RECEIVED` | BLOCK |  | PCI 5 : quantité facturée supérieure à la quantité reçue et acceptée |
| `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED` | BLOCK | 1 | PCI 5 : écart de prix BC / facture supérieur au seuil (%) |
| `PLN_CAPACITY_EXCEEDED` | BLOCK |  | PCI 1 : plan validé au-delà de la capacité des postes sans dérogation motivée |
| `PLN_FORECAST_STALE` | WARN |  | PCI 0 : prévisions périmées utilisées par le CBN |
| `POS_CASH_VARIANCE` | BLOCK | 1000 | Écart de caisse au-delà du seuil : justification obligatoire à la validation (DA) |
| `PRD_MISSING_COMPONENTS` | BLOCK |  | PCI 2 : lancement d’un OF avec des composants critiques manquants |
| `PRD_SCALE_CALIBRATION_OVERDUE` | BLOCK |  | PCI 3 : pesée refusée sur une balance dont l’étalonnage est échu |
| `PRD_SCALE_READING_REQUIRED` | OFF |  | PCI 3 : poids saisi à la main refusé, pesée sur balance connectée obligatoire |
| `PRD_UNDECLARED_LOSS` | BLOCK | 2 | PCI 4 : perte non déclarée (entrée − sorties − rebuts) au-delà du seuil (% du poids entré) |
| `QUA_HACCP_DEVIATION` | WARN |  | HACCP : valeur hors limite critique (non-conformité et alerte qualité) |
| `QUA_INSPECTION_NOT_ACCEPTED` | BLOCK |  | PCI 2 : libération d’un lot dont une inspection n’est pas acceptée |
| `QUA_INSTRUMENT_CALIBRATION_OVERDUE` | BLOCK |  | PCI 0 : résultat refusé avec un instrument dont l’étalonnage est échu |
| `QUA_NC_CAPA_REQUIRED` | BLOCK |  | Clôture d’une non-conformité majeure ou critique sans CAPA |
| `QUA_NC_SCRAP_EXECUTIVE` | BLOCK | 5000000 | PCI 4 : rebut sur non-conformité au-delà du seuil (DA) soumis à la Direction générale |
| `SAL_ANALYSIS_RECONCILED` | BLOCK |  | Une analyse des ventes non rapprochée de la comptabilité ne peut pas être figée |
| `SEC_MFA_REQUIRED` | BLOCK |  | Second facteur exigé pour les rôles marqués MFA (BLOCK refuse l’appel, WARN le trace) |
| `TRS_RIB_RECENT_CHANGE` | WARN |  | Paiement vers un RIB récemment modifié (anti-fraude) |
| `WMS_CONTROL_MISMATCH` | BLOCK |  | Contrôle final : quantité ou poids différent de la préparation |
| `WMS_TEMPERATURE_CLASS` | BLOCK |  | Rangement dans une zone de température incompatible avec l’article |
| `WMS_WRONG_LOT` | BLOCK |  | Préparation : lot scanné différent du lot alloué (FEFO) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
