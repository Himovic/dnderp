---
title: Annexe A5 — Paramètres
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A5 — Paramètres

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Paramètres par défaut (clé, type, valeur, date d'effet). Un paramètre est daté : une nouvelle valeur prend effet à sa date sans effacer l'historique. Il peut être surchargé par société par l'API (`PUT /api/v1/platform/parameters/{key}`) ou par un package de transport de configuration ; chaque changement est audité. Le code lit toujours la valeur via `Parameters`.

| Clé | Type | Valeur par défaut | Effet | Description |
|---|---|---|---|---|
| `ai.anomaly-threshold` | DECIMAL | 3.5 | 2000-01-01 | Seuil du score robuste au-delà duquel une valeur est signalée comme anomalie |
| `ai.forecast-season` | INTEGER | 12 | 2000-01-01 | Saisonnalité des prévisions (périodes ; 0 = sans saisonnalité) |
| `ai.history-months` | INTEGER | 36 | 2000-01-01 | Profondeur de l'historique mensuel transmis au service IA (mois) |
| `budget.control.horizon` | STRING | YEAR | 2000-01-01 | Horizon du contrôle budgétaire : YEAR (budget annuel) ou YTD (cumul à fin de mois) |
| `budget.control.require-line` | BOOLEAN | true | 2000-01-01 | Un engagement sans ligne budgétaire est traité comme un dépassement |
| `coldchain.excursion-tolerance-minutes` | INTEGER | 30 | 2000-01-01 | Durée hors plage tolérée avant confirmation d’une excursion (minutes) |
| `consolidation.minority-account` | STRING | MINORITY | 2000-01-01 | Compte groupe des intérêts minoritaires |
| `consolidation.minority-offset-account` | STRING | MINORITY_SHARE | 2000-01-01 | Compte groupe de contrepartie (part des minoritaires dans les capitaux propres et le résultat) |
| `consolidation.translation-account` | STRING | CTA | 2000-01-01 | Compte groupe des écarts de conversion et des écarts intra-groupe |
| `crm.stage-probabilities` | STRING | LEAD:10,QUALIFIED:30,PROPOSAL:50,NEGOTIATION:75,WON:100,LOST:0 | 2000-01-01 | Probabilité par défaut de chaque étape du pipeline (%) |
| `dms.retention.years` | INTEGER | 10 | 2000-01-01 | Durée de conservation légale par défaut des documents (années) |
| `expenses.accounts` | STRING | MEAL:625,HOTEL:625,TRANSPORT:625,MILEAGE:625,OTHER:625 | 2000-01-01 | Comptes de charge par catégorie |
| `expenses.bank-account` | STRING | 512 | 2000-01-01 | Compte bancaire des remboursements |
| `expenses.km-rate` | STRING | 20 | 2000-01-01 | Indemnité kilométrique (DA/km) |
| `expenses.limits` | STRING | MEAL:2500,HOTEL:12000,OTHER:5000 | 2000-01-01 | Plafonds par catégorie et par ligne (DA) |
| `expenses.receipt-threshold` | STRING | 1000 | 2000-01-01 | Montant au-delà duquel le justificatif est obligatoire (DA) |
| `finance.aging.buckets` | STRING | 30,60,90,120 | 2000-01-01 | Tranches de la balance âgée (jours de retard) |
| `finance.analytic.default-axis` | STRING | CC | 2000-01-01 | Axe analytique obligatoire des comptes marqués « analytique requise » |
| `finance.lettering.tolerance` | DECIMAL | 0 | 2000-01-01 | Écart maximal accepté au lettrage (DZD) |
| `helpdesk.escalation.role` | STRING | ERP_ADMIN | 2000-01-01 | Rôle notifié en cas de dépassement de SLA |
| `helpdesk.sla.P1.hours` | INTEGER | 4 | 2000-01-01 | Délai de résolution P1 (heures) |
| `helpdesk.sla.P2.hours` | INTEGER | 8 | 2000-01-01 | Délai de résolution P2 (heures) |
| `helpdesk.sla.P3.hours` | INTEGER | 24 | 2000-01-01 | Délai de résolution P3 (heures) |
| `helpdesk.sla.P4.hours` | INTEGER | 72 | 2000-01-01 | Délai de résolution P4 (heures) |
| `hr.authorization-alert-days` | INTEGER | 60 | 2000-01-01 | Alerte d’échéance des habilitations (jours) |
| `hr.leave-carry-max` | STRING | 30 | 2000-01-01 | Report maximal de congés en fin d’année |
| `hr.leave-days-per-month` | STRING | 2.5 | 2000-01-01 | Jours de congé acquis par mois |
| `hr.onboarding-documents` | STRING | DIPLOMA,MEDICAL_FITNESS,CNAS_AFFILIATION | 2000-01-01 | Pièces obligatoires du dossier d’embauche (types de documents) |
| `hr.severance-months-per-year` | STRING | 1 | 2000-01-01 | Indemnité de licenciement : mois de salaire par année d’ancienneté |
| `hr.training-budget` | STRING | 0 | 2000-01-01 | Budget annuel de formation (0 = illimité) |
| `hr.weekend-days` | STRING | FRIDAY,SATURDAY | 2000-01-01 | Jours de repos hebdomadaire |
| `importtransit.customs-account` | STRING | 447 | 2000-01-01 | Compte de contrepartie des droits, taxes et TVA à l’importation |
| `importtransit.domiciliation-required` | BOOLEAN | true | 2000-01-01 | Domiciliation bancaire obligatoire avant dédouanement |
| `importtransit.provider-account` | STRING | 401 | 2000-01-01 | Compte de contrepartie des frais facturés par un prestataire (transitaire, transporteur) |
| `importtransit.required-documents` | STRING | COMMERCIAL_INVOICE,BILL_OF_LADING,ORIGIN_CERTIFICATE,HEALTH_CERTIFICATE | 2000-01-01 | Documents obligatoires avant dédouanement |
| `integration.api.default-rate-limit` | INTEGER | 600 | 2000-01-01 | Appels par minute autorisés par défaut à un client API |
| `integration.api.forbidden-roles` | STRING | ERP_ADMIN,SECURITY_ADMIN | 2000-01-01 | Rôles interdits aux clients API (liste séparée par des virgules) |
| `integration.api.max-validity-days` | INTEGER | 365 | 2000-01-01 | Durée de validité maximale d'une clé API (jours) |
| `integration.stuck-minutes` | INTEGER | 10 | 2000-01-01 | Délai au-delà duquel un message en cours de traitement est considéré bloqué (minutes) |
| `inventory.closing.stock-ledger-blocking` | BOOLEAN | true | 2000-01-01 | L’écart stock / comptabilité bloque la clôture |
| `inventory.closing.tolerance` | DECIMAL | 1 | 2000-01-01 | Écart toléré stock / comptabilité à la clôture (DA) |
| `inventory.count.cycle-requires-all-lines` | BOOLEAN | false | 2000-01-01 | Un inventaire tournant exige le comptage de toutes ses lignes |
| `inventory.default-stock-account` | STRING | 30 | 2000-01-01 | Compte de stock par défaut (SCF) |
| `inventory.expiry-alert-days` | INTEGER | 7 | 2000-01-01 | Alerte de péremption : lots expirant sous N jours |
| `inventory.expiry.auto-block` | BOOLEAN | true | 2000-01-01 | Blocage automatique des lots périmés |
| `inventory.lot.number-pattern` | STRING |  | 2000-01-01 | Format imposé des numéros de lot (expression régulière, vide = libre) |
| `inventory.min-remaining-days` | INTEGER | 0 | 2000-01-01 | Durée de vie résiduelle minimale pour allouer un lot (jours) |
| `inventory.opening-counter-account` | STRING | 471 | 2000-01-01 | Compte de contrepartie de la reprise du stock initial |
| `inventory.receiving-location` | STRING | QUAI-01 | 2000-01-01 | Emplacement de réception par défaut (code) |
| `livestock.account` | STRING | 37 | 2000-01-01 | Compte de stock du cheptel (bétail vif) |
| `livestock.ante-mortem-hours` | INTEGER | 24 | 2000-01-01 | Délai de validité de l’inspection ante-mortem avant abattage (heures) |
| `livestock.carcass-stock-account` | STRING | 31 | 2000-01-01 | Compte de stock des carcasses |
| `livestock.cost-account` | STRING | 600 | 2000-01-01 | Compte du coût du vif vendu |
| `livestock.loss-account` | STRING | 658 | 2000-01-01 | Compte des pertes (mortalité) |
| `livestock.revenue-account` | STRING | 700 | 2000-01-01 | Compte des ventes de vif |
| `livestock.sale-vat` | STRING | TVA9 | 2000-01-01 | Code TVA des ventes de vif |
| `maintenance.contract-kinds` | STRING | MAINTENANCE,REGULATORY_INSPECTION,ON_CALL,CALIBRATION,CLEANING | 2000-01-01 | Types de contrats prestataires (liste séparée par des virgules) |
| `maintenance.expense-account` | STRING | 615 | 2000-01-01 | Compte de charge des pièces de rechange consommées |
| `maintenance.labour-rate` | STRING | 1200 | 2000-01-01 | Taux horaire de main-d’œuvre (DA) |
| `maintenance.preventive-horizon-days` | INTEGER | 7 | 2000-01-01 | Horizon de génération des OT préventifs calendaires (jours) |
| `maintenance.stop-causes` | STRING | PREVENTIVE,REGULATORY_INSPECTION,CLEANING,PROJECT,SEASONAL,UTILITIES | 2000-01-01 | Causes des arrêts programmés (liste séparée par des virgules) |
| `maintenance.technician-hours-per-day` | STRING | 8 | 2000-01-01 | Capacité journalière d’un technicien (heures) |
| `masterdata.address.kinds` | STRING | BILLING,DELIVERY,HEAD_OFFICE,PICKUP | 2000-01-01 | Types d'adresse des tiers |
| `masterdata.address.postal-code.regex` | STRING | ^[0-9]{5}$ | 2000-01-01 | Format du code postal (Algérie) |
| `masterdata.address.wilayas` | STRING | Adrar,Chlef,Laghouat,Oum El Bouaghi,Batna,Béjaïa,Biskra,Béchar,Blida,Bouira,Tamanrasset,Tébessa,Tlemcen,Tiaret,Tizi Ouzou,Alger,Djelfa,Jijel,Sétif,Saïda,Skikda,Sidi Bel Abbès,Annaba,Guelma,Constantine,Médéa,Mostaganem,M'Sila,Mascara,Ouargla,Oran,El Bayadh,Illizi,Bordj Bou Arreridj,Boumerdès,El Tarf,Tindouf,Tissemsilt,El Oued,Khenchela,Souk Ahras,Tipaza,Mila,Aïn Defla,Naâma,Aïn Témouchent,Ghardaïa,Relizane,Timimoun,Bordj Badji Mokhtar,Ouled Djellal,Béni Abbès,In Salah,In Guezzam,Touggourt,Djanet,El M'Ghair,El Meniaa | 2000-01-01 | Référentiel des wilayas (ordre = numéro) |
| `masterdata.item.duplicate.similarity` | DECIMAL | 0.45 | 2000-01-01 | Seuil de similarité des libellés pour la détection de doublons d'articles |
| `masterdata.partner.ai.regex` | STRING | ^[0-9]{11}$ | 2000-01-01 | Format de l'article d'imposition |
| `masterdata.partner.duplicate.similarity` | DECIMAL | 0.5 | 2000-01-01 | Seuil de similarité des raisons sociales pour la détection de doublons |
| `masterdata.partner.legal-ids.required` | BOOLEAN | true | 2000-01-01 | RC et NIF obligatoires pour les personnes morales clientes/fournisseurs |
| `masterdata.partner.nif.regex` | STRING | ^[0-9]{15}([0-9]{5})?$ | 2000-01-01 | Format du NIF |
| `masterdata.partner.nis.regex` | STRING | ^[0-9]{15}$ | 2000-01-01 | Format du NIS |
| `masterdata.partner.rc.regex` | STRING | ^[0-9]{2}/[0-9]{2}-[0-9]{7} ?[A-Z] ?[0-9]{2}$ | 2000-01-01 | Format du registre de commerce |
| `masterdata.rib.key-check` | BOOLEAN | true | 2000-01-01 | Contrôle de la clé RIB (DZD) |
| `ops.backup.retention-days` | INTEGER | 35 | 2000-01-01 | Rétention des sauvegardes (jours), appliquée par le job de sauvegarde |
| `ops.dr.rpo-minutes` | INTEGER | 1440 | 2000-01-01 | Objectif de perte de données maximale (RPO, minutes) du PRA |
| `ops.dr.rto-minutes` | INTEGER | 240 | 2000-01-01 | Objectif de durée de reprise (RTO, minutes) du PRA |
| `payroll.bank-account` | STRING | 512 | 2000-01-01 | Compte bancaire des virements de salaires |
| `payroll.cnas-ceiling` | STRING | 0 | 2000-01-01 | Plafond de l’assiette CNAS (0 = aucun) |
| `payroll.cnas-employee-rate` | STRING | 9 | 2000-01-01 | Taux CNAS part salariale (%) |
| `payroll.cnas-employer-rate` | STRING | 26 | 2000-01-01 | Taux CNAS part patronale (%) |
| `payroll.days-per-month` | STRING | 22 | 2000-01-01 | Jours ouvrés de référence par mois |
| `payroll.hours-per-month` | STRING | 173.33 | 2000-01-01 | Heures de référence par mois |
| `payroll.irg-allowance-max` | STRING | 1500 | 2000-01-01 | Abattement IRG maximal (DA) |
| `payroll.irg-allowance-min` | STRING | 1000 | 2000-01-01 | Abattement IRG minimal (DA) |
| `payroll.irg-allowance-rate` | STRING | 40 | 2000-01-01 | Abattement IRG (%) |
| `payroll.irg-exemption` | STRING | 30000 | 2000-01-01 | Salaire imposable exonéré d’IRG (DA) |
| `payroll.overtime-rate` | STRING | 1.5 | 2000-01-01 | Majoration des heures supplémentaires |
| `planning.forecast-max-age-days` | INTEGER | 45 | 2000-01-01 | PCI 0 : ancienneté maximale d’une prévision utilisée par le CBN (jours) |
| `pos.cash-account` | STRING | 531 | 2000-01-01 | Compte de caisse par défaut |
| `pos.variance-gain-account` | STRING | 758 | 2000-01-01 | Compte des excédents de caisse |
| `pos.variance-loss-account` | STRING | 658 | 2000-01-01 | Compte des manquants de caisse |
| `production.stock-accounts` | STRING | PRODUIT:355,SOUSPRODUIT:358,MATIERE:31,DEFAULT:355 | 2000-01-01 | Compte de stock des produits par catégorie |
| `production.subcontract-accrual-account` | STRING | 408 | 2000-01-01 | Compte des prestations de sous-traitance à recevoir (factures non parvenues) |
| `production.variance-account` | STRING | 603 | 2000-01-01 | Compte des écarts de production |
| `production.wip-account` | STRING | 33 | 2000-01-01 | Compte d’encours de production |
| `purchasing.alerts.invoice-due-days` | INTEGER | 7 | 2000-01-01 | Alerte sur les factures échéant sous N jours sans BAP |
| `purchasing.budget-control` | BOOLEAN | true | 2000-01-01 | PCI 1 : engagement budgétaire à l’approbation de la DA |
| `purchasing.default-vat` | STRING | TVA19 | 2000-01-01 | Code TVA par défaut des achats |
| `purchasing.evaluation.grades` | STRING | A:85,B:70,C:50,D:0 | 2000-01-01 | Classes de fournisseurs selon la note |
| `purchasing.evaluation.weights` | STRING | 30,20,30,10,10 | 2000-01-01 | Pondérations : délais, quantités, qualité, factures, note manuelle |
| `purchasing.po.tolerance-pct` | DECIMAL | 5 | 2000-01-01 | PCI 3 : dépassement toléré du BC par rapport à la DA approuvée (%) |
| `purchasing.price-variance-account` | STRING | 608 | 2000-01-01 | Compte des écarts de prix sur achats |
| `purchasing.quotes.min` | STRING | 0:1,100000:3 | 2000-01-01 | PCI 2 : nombre minimal de devis par tranche de montant (montant:devis) |
| `purchasing.receipt.max-delay-hours` | INTEGER | 24 | 2000-01-01 | PCI 4 : délai maximal de saisie du BR après la livraison (heures) |
| `purchasing.receipt.over-tolerance-pct` | DECIMAL | 0 | 2000-01-01 | Surlivraison acceptée par rapport à la quantité commandée (%) |
| `purchasing.receipt.quality-types` | STRING | CARCASS,RAW_MATERIAL,CUT,LIVESTOCK | 2000-01-01 | Types d’articles réceptionnés en quarantaine qualité |
| `purchasing.requisition.specifications-required` | BOOLEAN | true | 2000-01-01 | PCI 0 : spécifications obligatoires sur chaque ligne de DA |
| `quality.capa-effectiveness-months` | INTEGER | 3 | 2000-01-01 | Délai (mois) avant la vérification d’efficacité d’une CAPA (PCI 6) |
| `quality.haccp-alert-factor` | STRING | 1.5 | 2000-01-01 | Retard de surveillance d’un CCP (× fréquence) déclenchant une alerte |
| `quality.nc-cost-center` | STRING |  | 2000-01-01 | Centre de coût par défaut des rebuts décidés sur non-conformité (vide : choisi à la validation) |
| `sales.analysis.low-margin-pct` | DECIMAL | 8 | 2000-01-01 | Analyse des ventes : taux de marge sous lequel une ligne est signalée (%) |
| `sales.analysis.reconciliation-tolerance` | DECIMAL | 1 | 2000-01-01 | Analyse des ventes : écart toléré avec le chiffre d’affaires comptabilisé (DZD) |
| `sales.credit.overdue-tolerance-days` | INTEGER | 0 | 2000-01-01 | PCI 1 : retard toléré sur les échéances avant blocage (jours) |
| `sales.credit.zero-limit-blocks` | BOOLEAN | false | 2000-01-01 | PCI 1 : un plafond de crédit nul bloque toute commande |
| `sales.default-cost-center` | STRING |  | 2000-01-01 | Centre de coût par défaut des ventes |
| `sales.default-vat` | STRING | TVA19 | 2000-01-01 | Code TVA par défaut des ventes |
| `sales.dunning.levels` | STRING | 1,15,30 | 2000-01-01 | PCI 6 : niveaux de relance curative (jours de retard) |
| `sales.dunning.preventive-days` | INTEGER | 3 | 2000-01-01 | PCI 6 : relance préventive N jours avant l’échéance |
| `sales.invoice.all-deliveries-signed` | BOOLEAN | false | 2000-01-01 | PCI 4 : refuser la facture tant qu’un BL de la commande n’est pas émargé |
| `sales.pod.document-required` | BOOLEAN | true | 2000-01-01 | PCI 4 : le scan du BL émargé est obligatoire |
| `sales.revenue-accounts` | STRING | PRODUIT:701,SOUSPRODUIT:703,EMBALLAGE:708,DEFAULT:700 | 2000-01-01 | Compte de ventes par catégorie comptable d’article |
| `sales.shipping-dock` | STRING | QUAI-01 | 2000-01-01 | Quai d’expédition (code emplacement) |
| `security.access.max-days` | INTEGER | 365 | 2000-01-01 | Durée maximale d’un accès demandé (jours) — tout accès demandé est daté |
| `security.mfa.acr-values` | STRING | mfa | 2000-01-01 | Niveaux d’authentification (claim acr) qui prouvent un second facteur |
| `security.mfa.methods` | STRING | otp,hwk,swk,mfa,sms | 2000-01-01 | Méthodes d’authentification (claim amr) qui prouvent un second facteur |
| `treasury.closing.reconciliation-blocking` | BOOLEAN | true | 2000-01-01 | Les opérations bancaires non rapprochées bloquent la clôture de la période |
| `treasury.payable-accounts` | STRING | 401,404 | 2000-01-01 | Comptes fournisseurs payables proposés au règlement (préfixes) |
| `treasury.reconciliation.days` | INTEGER | 3 | 2000-01-01 | Tolérance en jours du rapprochement automatique (date opération ± N jours) |
| `treasury.rib.recent-change-days` | INTEGER | 30 | 2000-01-01 | Un RIB modifié depuis moins de N jours déclenche le contrôle TRS_RIB_RECENT_CHANGE |
| `warehouse.goods-issue-account` | STRING | 600 | 2000-01-01 | Compte de charge des sorties expédiées (coût des marchandises) |
| `warehouse.gs1-company-prefix` | STRING | 6130000 | 2000-01-01 | Préfixe entreprise GS1 (SSCC) — 613 = GS1 Algérie |
| `warehouse.sscc-extension` | STRING | 3 | 2000-01-01 | Chiffre d’extension SSCC |
| `warehouse.weight-tolerance-pct` | DECIMAL | 0.5 | 2000-01-01 | Écart de poids toléré au contrôle final (%) |
| `workflow.escalation.default.hours` | INTEGER | 48 | 2000-01-01 | Délai d'escalade par défaut des tâches de validation |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
