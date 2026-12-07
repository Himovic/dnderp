---
title: Annexe A10 — Codes d'erreur métier
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A10 — Codes d'erreur métier

> Annexe générée par `scripts/generate_manual_annexes.py` à partir des fichiers de messages. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Codes d'erreur métier renvoyés par l'API dans la propriété `code` des réponses RFC 9457 (problem details) et affichés traduits par l'application. Un code préfixé `PCI_` ou une règle de contrôle (annexe A4) signale un contrôle interne bloquant ; `SOD_` une séparation des tâches. 513 codes.

## Module `ai`

| Code | Message (FR) |
|---|---|
| `AI_UNAVAILABLE` | Le service d’intelligence artificielle est indisponible ; l’assistant est désactivé, les traitements métier ne sont pas affectés. |
| `AI_REQUEST_REFUSED` | Le service IA a refusé la demande (HTTP {0}). |
| `AI_HISTORY_TOO_SHORT` | Historique insuffisant pour l’indicateur {0} : {1} mois (3 minimum). |
| `AI_HORIZON_INVALID` | Horizon de prévision invalide : {0} (1 à 24 mois). |
| `AI_DOCUMENT_INVALID` | Le document {0} n’est pas un PDF lisible. |
| `AI_SUGGESTION_NOT_PROPOSED` | Cette proposition a déjà été traitée (statut {0}). |
| `AI_ANALYSIS_REQUIRED` | Accepter une anomalie demande votre analyse (10 caractères minimum). |

## Module `assets`

| Code | Message (FR) |
|---|---|
| `ASSET_COEFFICIENT_REQUIRED` | Le coefficient dégressif est obligatoire pour l’immobilisation {0}. |
| `ASSET_DATES_INVALID` | La date de mise en service ne peut pas précéder la date d’acquisition. |
| `ASSET_STATUS_INVALID` | Opération impossible : l’immobilisation est au statut {0}. |
| `ASSET_COST_CENTER_REQUIRED` | Le centre de coût est obligatoire pour amortir l’immobilisation {0}. |
| `ASSET_SUPPLIER_REQUIRED` | Le fournisseur est obligatoire pour comptabiliser l’acquisition de {0}. |
| `ASSET_BUYER_REQUIRED` | L’acquéreur est obligatoire pour une cession avec prix. |
| `ASSET_NO_DISPOSAL_REQUEST` | Aucune demande de sortie en attente pour {0}. |
| `ASSET_CAMPAIGN_CLOSED` | La campagne d’inventaire est clôturée. |
| `ASSET_UNKNOWN_LABEL` | Étiquette inconnue ou immobilisation inactive : {0}. |
| `ASSET_CATEGORY_UNKNOWN` | Catégorie d’immobilisation inconnue ou inactive : {0}. |

## Module `bi`

| Code | Message (FR) |
|---|---|
| `BI_PERIOD_INVALID` | Période d’analyse invalide (début et fin obligatoires, fin après début). |
| `BI_KPI_UNKNOWN` | Indicateur inconnu : {0}. |
| `BI_CHANGE_REASON_REQUIRED` | Le motif de la modification du paramétrage est obligatoire. |
| `BI_CHANGE_NOT_PENDING` | Cette demande de modification a déjà été traitée. |
| `BI_SNAPSHOT_FROZEN` | L’historique de {0} pour {1} est figé : il ne peut plus être recalculé. |
| `BI_MONTH_NOT_ENDED` | Le mois {0} n’est pas terminé : il ne peut pas être figé. |
| `BI_ALERT_NOT_OPEN` | Cette alerte n’est plus ouverte. |
| `BI_ALERT_COMMENT_REQUIRED` | L’acquittement d’une alerte exige l’analyse ou l’action engagée (10 caractères minimum). |
| `BI_EXPORT_PURPOSE_REQUIRED` | L’indicateur {0} est confidentiel : le motif de l’export est obligatoire. |
| `BI_DIMENSION_UNKNOWN` | Axe d’analyse non disponible pour cet indicateur : {0}. |
| `BI_EXPORT_CONTENT_UNKNOWN` | Contenu d’export inconnu : {0}. |
| `BI_KPI_SLOW` | Le calcul de l’indicateur {0} a pris {1} ms. |
| `SOD_BI_KPI_CHANGE` | Séparation des tâches : {0} a demandé la modification et ne peut pas la valider. |
| `BI_DASHBOARD_EMPTY` | Le tableau de bord {0} doit contenir au moins un indicateur. |
| `BI_DASHBOARD_DUPLICATE` | Indicateur {0} présent deux fois sur le tableau de bord. |

## Module `budget`

| Code | Message (FR) |
|---|---|
| `BUDGET_EXCEEDED` | Dépassement budgétaire sur {0} / {1} : engagement {2} DZD pour un disponible de {3} DZD. Demandez une autorisation de dépassement. |
| `BUDGET_VERSION_NOT_DRAFT` | La version budgétaire {0} n’est plus modifiable (créez une révision). |
| `BUDGET_VERSION_NOT_SUBMITTED` | La version budgétaire {0} n’est pas soumise à validation. |
| `BUDGET_OVERRIDE_NOT_PENDING` | Cette demande de dépassement a déjà été traitée. |

## Module `coldchain`

| Code | Message (FR) |
|---|---|
| `COLD_SENSOR_KIND_INVALID` | Type de capteur inconnu : {0}. |
| `COLD_RANGE_REQUIRED` | Plage de température obligatoire pour le capteur {0}. |
| `COLD_LOCATION_UNKNOWN` | Emplacement inconnu : {0}. |
| `COLD_VALUE_REQUIRED` | Valeur de température obligatoire. |
| `COLD_DECISION_INVALID` | Décision inconnue : {0}. |
| `COLD_STATUS_INVALID` | L’excursion {0} est au statut {1}. |
| `COLD_EXCURSION_STILL_OPEN` | L’excursion {0} est toujours en cours : acquittement impossible. |
| `COLD_EXCURSION_AUTO_BLOCK` | Excursion confirmée : lots bloqués. |

## Module `crm`

| Code | Message (FR) |
|---|---|
| `CRM_OPPORTUNITY_INVALID` | Titre et prospect obligatoires. |
| `CRM_STAGE_INVALID` | Étape invalide : {0} (la conversion fait passer à « Gagnée »). |
| `CRM_OPPORTUNITY_CLOSED` | L’opportunité {0} est clôturée. |
| `CRM_QUALIFICATION_REQUIRED` | La qualification exige une note (besoin, budget, décideur, délai). |
| `CRM_ACTIVITY_INVALID` | Objet et échéance de l’activité obligatoires. |
| `CRM_CONVERSION_STAGE` | L’opportunité {0} doit être en proposition ou négociation pour être convertie (étape {1}). |

## Module `customerportal`

| Code | Message (FR) |
|---|---|
| `CUSTOMER_PORTAL_NO_ACCOUNT` | Aucun compte de portail actif n’est relié à cet utilisateur. |

## Module `expenses`

| Code | Message (FR) |
|---|---|
| `EXP_NO_EMPLOYEE_FILE` | Aucun dossier salarié n’est rattaché à votre compte. |
| `EXP_STATUS_INVALID` | La note de frais {0} est au statut {1}. |
| `EXP_CATEGORY_INVALID` | Catégorie de dépense inconnue : {0}. |
| `EXP_LINE_INVALID` | Ligne de dépense incomplète (date, description, montant). |
| `EXP_RECEIPT_REQUIRED` | Note {0} : justificatif obligatoire pour : {1}. |
| `EXP_POLICY_EXCEEDED` | Note {0} : dépassement du barème non justifié pour : {1}. |
| `SOD_EXP_APPROVAL` | Séparation des tâches : {0} a établi la note de frais et ne peut pas l’approuver ni la contrôler. |
| `SOD_EXP_PAYMENT` | Séparation des tâches : {0} a approuvé ou contrôlé la note et ne peut pas la rembourser. |

## Module `finance`

| Code | Message (FR) |
|---|---|
| `FIN_CHART_MISSING` | Aucun plan comptable par défaut pour la société. |
| `FIN_ACCOUNT_UNKNOWN` | Compte inconnu : {0}. |
| `FIN_ACCOUNT_NUMBER_INVALID` | Numéro de compte invalide : {0}. |
| `FIN_ACCOUNT_NOT_POSTABLE` | Le compte {0} n’est pas imputable (inactif ou de regroupement). |
| `FIN_JOURNAL_UNKNOWN` | Journal inconnu : {0}. |
| `FIN_NO_FISCAL_PERIOD` | Aucune période comptable ouverte pour le {0}. |
| `FIN_PERIOD_CLOSED` | La période du {0} est clôturée pour le module {1}. |
| `FIN_PERIOD_MISMATCH` | La date ne correspond pas à la période de l’écriture. |
| `FIN_ENTRY_TOO_FEW_LINES` | Une écriture comporte au moins deux lignes. |
| `FIN_ENTRY_UNBALANCED` | Écriture déséquilibrée : débit {0} / crédit {1}. |
| `FIN_ENTRY_IMMUTABLE` | L’écriture {0} est validée : correction uniquement par extourne. |
| `FIN_ENTRY_NOT_VALIDATED` | Seule une écriture validée peut être extournée. |
| `FIN_ENTRY_ALREADY_REVERSED` | L’écriture {0} a déjà été extournée. |
| `FIN_LINE_DEBIT_AND_CREDIT` | Une ligne ne peut pas être à la fois au débit et au crédit. |
| `FIN_PARTNER_REQUIRED` | Le compte {0} exige un tiers. |
| `FIN_ANALYTIC_INCOMPLETE` | Compte {0} : ventilation analytique {1} incomplète ({2} sur {3}). |
| `FIN_ANALYTIC_AXIS_UNKNOWN` | Axe analytique inconnu : {0}. |
| `FIN_ANALYTIC_VALUE_UNKNOWN` | Valeur analytique inconnue : {0}/{1}. |
| `FIN_ALLOCATION_KEY_UNKNOWN` | Clé de répartition inconnue : {0}. |
| `FIN_ALLOCATION_NOT_100` | La clé de répartition totalise {0} % au lieu de 100 %. |
| `FIN_SUPPORTING_DOCUMENT_REQUIRED` | Pièce justificative obligatoire pour le journal {0}. |
| `FIN_POSTING_SCHEME_MISSING` | Aucun schéma comptable pour l’événement {0}. |
| `FIN_POSTING_ACCOUNT_MISSING` | Schéma {0} : compte {1} non fourni. |
| `FIN_LETTERING_SELECTION_INVALID` | Sélection de lettrage invalide (même compte, même tiers, lignes non lettrées). |
| `FIN_LETTERING_UNBALANCED` | Lettrage impossible : écart {0} supérieur à la tolérance {1}. |
| `FIN_EXCHANGE_RATE_MISSING` | Aucun cours {0} au {1}. |
| `FIN_ALREADY_INITIALISED` | La comptabilité de cette société est déjà initialisée. |
| `FIN_PERIOD_ALREADY_CLOSED` | La période est déjà clôturée. |
| `FIN_PERIODS_NOT_CLOSED` | Toutes les périodes de l’exercice {0} doivent être clôturées. |
| `FIN_FISCAL_YEAR_CLOSED` | L’exercice {0} est clôturé. |
| `SOD_FIN_JOURNAL_VALIDATION` | Le saisisseur de l’écriture ({0}) ne peut pas la valider. |
| `FIN_RECURRENCE_INVALID` | Périodicité invalide : {0}. |
| `FIN_DUE_DATE_BEFORE_ENTRY` | Échéance du compte {0} ({1}) antérieure à la date de l’écriture ({2}). |
| `FIN_PAYMENT_TERM_EXCEEDED` | Échéancier : le délai de paiement du compte {0} (échéance {1}) dépasse le maximum paramétré. |
| `FIN_HISTORY_TYPE_UNKNOWN` | Historique indisponible pour {0} (objets tracés : {1}). |

## Module `hr`

| Code | Message (FR) |
|---|---|
| `HR_STATUS_INVALID` | {0} est au statut {1} : opération impossible. |
| `HR_JUSTIFICATION_REQUIRED` | La demande doit être justifiée (15 caractères au moins). |
| `HR_CANDIDATE_REQUIRED` | Nom du candidat obligatoire. |
| `HR_MATRICULE_REQUIRED` | Matricule obligatoire. |
| `HR_POSITION_NOT_BUDGETED` | PCI 0 : le poste {0} n’a plus de place au plan d’effectif ({1} budgété(s)). |
| `HR_SALARY_OUT_OF_GRID` | PCI 0 : salaire {1} hors grille pour {0} : dérogation motivée de la DRH requise (20 caractères). |
| `HR_ONBOARDING_INCOMPLETE` | PCI 1 : dossier de {0} incomplet : {1}. |
| `HR_LEAVE_TYPE_UNKNOWN` | Type de congé inconnu : {0}. |
| `HR_DATES_INVALID` | Période invalide (aucun jour ouvré). |
| `HR_LEAVE_BALANCE_INSUFFICIENT` | Solde de congé insuffisant pour {0} : {1} jour(s) demandé(s), {2} disponible(s). |
| `HR_ATTENDANCE_REQUIRED` | PCI 3 : la feuille de présence signée de la session {0} est obligatoire avant paiement. |
| `HR_TRAINING_BUDGET` | PCI 3 : la session {0} porte les dépenses à {1} DA, au-delà du budget de {2} DA. |
| `HR_CALIBRATION_REQUIRED` | PCI 4 : campagne {0} : {1} évaluation(s) non calibrée(s). |
| `HR_RAISE_ENVELOPE` | PCI 4 : campagne {0} : augmentations proposées {1} DA au-delà de l’enveloppe {2} DA. |
| `HR_EXIT_INCOMPLETE` | PCI 5 : la sortie de {0} exige la décharge signée et la révocation des accès. |
| `SOD_HR_HIRING` | Séparation des tâches : {0} a demandé le recrutement et ne peut pas le décider. |
| `SOD_HR_INTEGRATION` | Séparation des tâches : {0} a créé la fiche et ne peut pas valider seul l’entrée en paie. |
| `SOD_HR_LEAVE_APPROVAL` | Séparation des tâches : {0} ne peut pas approuver sa propre demande de congé. |
| `SOD_HR_TRAINING_PAYMENT` | Séparation des tâches : {0} a organisé la formation et ne peut pas en valider le paiement. |
| `SOD_HR_EVALUATION` | Séparation des tâches : {0} a évalué des collaborateurs et ne peut pas valider l’enveloppe. |
| `SOD_HR_EXIT` | Séparation des tâches : {0} a calculé le solde de tout compte et ne peut pas révoquer les accès. |
| `HR_NO_EMPLOYEE_FILE` | Aucun dossier salarié n’est rattaché à votre compte. |

## Module `importtransit`

| Code | Message (FR) |
|---|---|
| `IMP_ORDER_INVALID` | Bon de commande inconnu, annulé ou d’une autre société. |
| `IMP_AMOUNT_REQUIRED` | Le montant est obligatoire. |
| `IMP_FILE_STATUS_INVALID` | Le dossier {0} est au statut {1} : opération impossible. |
| `IMP_DOMICILIATION_REQUIRED` | Dossier {0} : la domiciliation bancaire est obligatoire avant le dédouanement. |
| `IMP_DOCUMENTS_MISSING` | Documents obligatoires manquants : {0}. |
| `IMP_NOTHING_RECEIVED` | Aucune réception sur la commande {0} : répartition des frais impossible. |
| `IMP_ALLOCATION_BASE_ZERO` | Base de répartition nulle (clé {0}). |

## Module `integration`

| Code | Message (FR) |
|---|---|
| `INT_DIRECTION_INVALID` | Sens d’interface invalide : {0} (IN ou OUT). |
| `INT_INTERFACE_INACTIVE` | L’interface {0} n’est pas active (en attente de validation ou désactivée). |
| `INT_INTERFACE_UNKNOWN` | Interface inconnue : {0}. |
| `INT_HANDLER_UNKNOWN` | Traitement métier inconnu : {0}. |
| `INT_PAYLOAD_INVALID` | Contenu du message invalide : {0}. |
| `INT_REPLAY_NOT_ALLOWED` | Seul un message en erreur ou en échec définitif peut être rejoué, corrigé ou abandonné (statut {0}). |
| `INT_CODE_INVALID` | Code d’interface invalide : {0} (majuscules, chiffres, _). |
| `INT_CODE_EXISTS` | L’interface {0} existe déjà. |
| `INT_EVENT_TYPES_REQUIRED` | Une interface sortante doit indiquer les événements auxquels elle est abonnée. |
| `INT_ENDPOINT_INVALID` | Point de terminaison invalide : {0} (URL http ou https). |
| `INT_SECRET_REFERENCE_INVALID` | Référence de secret invalide : {0} (nom de variable d’environnement, jamais la valeur). |
| `INT_INTERFACE_NOT_PENDING` | L’interface {0} n’est pas en attente de validation. |
| `INT_DISCARD_REASON_REQUIRED` | L’abandon d’un message doit être motivé (10 caractères minimum). |
| `INT_FIX_REASON_REQUIRED` | La correction d’un message doit être motivée (10 caractères minimum). |
| `INT_ERROR_RATE` | Taux d’erreur de l’interface au-delà du seuil. |
| `INT_CLIENT_ID_INVALID` | Identifiant de client API invalide : {0} (minuscules, chiffres, tirets). |
| `INT_CLIENT_ID_EXISTS` | Le client API {0} existe déjà. |
| `INT_API_CLIENT_ROLE_REQUIRED` | Un client API doit avoir un rôle. |
| `INT_API_CLIENT_ROLE_FORBIDDEN` | Le rôle {0} est interdit aux clients API. |
| `INT_API_CLIENT_EXPIRY` | Durée de validité invalide : {0} jour(s) (obligatoire, maximum {1}). |
| `INT_RATE_LIMIT_INVALID` | Limite d’appels invalide : {0}. |
| `INT_API_CLIENT_NOT_PENDING` | Le client API {0} n’est pas en attente d’activation. |
| `INT_API_CLIENT_REVOKED` | Le client API {0} est révoqué. |
| `INT_REASON_REQUIRED` | Un motif est obligatoire. |
| `SOD_INT_INTERFACE_CHANGE` | Séparation des tâches : {0} a modifié l’interface et ne peut pas la valider. |
| `SOD_INT_PAYLOAD_FIX` | Séparation des tâches : {0} a corrigé le message et ne peut pas le rejouer. |
| `SOD_INT_API_CLIENT` | Séparation des tâches : {0} a créé le client API et ne peut pas l’activer. |

## Module `inventory`

| Code | Message (FR) |
|---|---|
| `INV_STOCK_INSUFFICIENT` | Stock insuffisant : {0} disponible(s) pour {1} demandé(s). |
| `INV_LOT_REQUIRED` | Le numéro de lot est obligatoire pour l’article {0}. |
| `INV_LOCATION_UNKNOWN` | Emplacement inconnu ou bloqué : {0}. |
| `INV_LOT_NOT_AVAILABLE` | Le lot {0} n’est pas disponible (statut {1}) : sortie refusée. |
| `INV_FEFO_OVERRIDE` | FEFO : un lot à péremption plus proche que {0} est disponible ; sortie refusée. |
| `INV_LOT_STATUS_INVALID` | Le lot {0} est au statut {1} : opération impossible. |
| `INV_SCRAP_THRESHOLD` | Rebut du lot {0} d’une valeur de {1} DA au-delà du seuil : réservé à la Direction. |
| `INV_ADJUSTMENT_VALUE` | Les écarts de l’inventaire {0} dépassent le seuil autorisé : validation par la Direction. |
| `INV_TRANSFER_SAME_WAREHOUSE` | Le dépôt de destination doit être différent du dépôt d’origine. |
| `INV_LINES_REQUIRED` | Au moins une ligne est obligatoire. |
| `INV_TRANSFER_STATUS_INVALID` | Le transfert {0} est au statut {1} : opération impossible. |
| `INV_TRANSFER_OVER_RECEIPT` | Quantité reçue supérieure à la quantité expédiée (ligne {0}). |
| `INV_TRANSIT_LOSS_REASON_REQUIRED` | Un écart de réception de transfert exige un motif (10 caractères minimum). |
| `INV_COUNT_CLOSED` | L’inventaire {0} est clôturé. |
| `INV_COUNT_LINE_UNKNOWN` | Ligne d’inventaire inconnue. |
| `INV_COUNT_INCOMPLETE` | {0} ligne(s) d’inventaire non comptée(s). |
| `INV_EXPENSE_ACCOUNT_REQUIRED` | Le compte de charge est obligatoire. |
| `SOD_INV_ADJUSTMENT` | Séparation des tâches : {0} a compté ou ouvert l’inventaire et ne peut pas en valider les écarts. |
| `SOD_Q2R_RELEASE_DOUBLE_VALIDATION` | Double validation refusée : la libération exige deux valideurs qualité distincts. |
| `SOD_Q2R_ISOLATION_DECISION` | Séparation des tâches : l’agent qui a isolé le lot ne décide pas de son sort. |
| `SOD_INV_TRANSFER_RECEIPT` | Séparation des tâches : {0} a expédié le transfert et ne peut pas en valider la réception. |
| `INV_LOT_NUMBER_FORMAT` | Le numéro de lot {0} ne respecte pas le format imposé ({1}). |
| `INV_LOT_DATES_INVALID` | Lot {0} : la date de péremption {2} précède la date de production {1}. |
| `INV_LOT_EXPIRY_REQUIRED` | Lot {0} : la date de péremption est obligatoire pour l’article {1}. |
| `INV_LOT_EXPIRED_RECEIPT` | Lot {0} : réception refusée, lot périmé depuis le {1}. |
| `INV_LOT_EXPIRY_MISMATCH` | Lot {0} déjà connu avec la péremption {1} : réception avec {2} refusée. |
| `INV_LOT_SHELF_LIFE` | Lot {0} : durée de vie résiduelle {1} % inférieure au minimum de {2} %. |
| `INV_EXPIRY_CHANGE_INVALID` | Lot {0} : nouvelle date de péremption absente ou identique. |
| `INV_EXPIRY_CHANGE_PENDING` | Lot {0} : une correction de péremption est déjà en attente. |
| `INV_EXPIRY_CHANGE_NOT_PENDING` | Correction de péremption déjà traitée ({0}). |
| `INV_EXPIRY_BEYOND_SHELF_LIFE` | Lot {0} : la péremption {1} sort de la durée de vie de l’article ({3} jours depuis la production du {2}). |
| `SOD_INV_EXPIRY_CHANGE` | Séparation des tâches : {0} a demandé la correction de péremption et ne peut pas la valider. |
| `INV_REVALUATION_INVALID` | Réévaluation invalide : coût unitaire {0}. |
| `INV_REVALUATION_NO_STOCK` | Réévaluation impossible : aucun stock valorisé pour l’article {0}. |
| `INV_REVALUATION_PENDING` | Une réévaluation de l’article {0} est déjà en attente. |
| `INV_REVALUATION_NOT_PENDING` | La réévaluation {0} est déjà traitée. |
| `INV_REVALUATION_VARIANCE` | Réévaluation {0} : écart de {1} % au-delà du seuil, validation réservée à la Direction. |
| `SOD_INV_REVALUATION` | Séparation des tâches : {0} a demandé la réévaluation et ne peut pas la valider. |
| `INV_VALUATION_VALIDATED` | La valorisation {0} est déjà validée. |
| `INV_VALUATION_RECONCILED` | Valorisation {0} non rapprochée des comptes de stock ({1}) : validation refusée. |
| `SOD_INV_VALUATION_VALIDATION` | Séparation des tâches : {0} a produit la valorisation et ne peut pas la valider. |

## Module `livestock`

| Code | Message (FR) |
|---|---|
| `LIV_HEALTH_CERTIFICATE_REQUIRED` | Le certificat sanitaire du lot d’animaux est obligatoire. |
| `LIV_PEN_FULL` | Capacité du parc dépassée. |
| `LIV_TAG_DUPLICATE` | La boucle {0} est déjà enregistrée. |
| `LIV_ANIMAL_NOT_IN_PEN` | L’animal {0} n’est plus en parc (statut {1}). |
| `LIV_INSPECTION_RESULT_REQUIRED` | Résultat d’inspection obligatoire (apte / inapte). |
| `LIV_ANTE_MORTEM_REQUIRED` | Abattage refusé : {0}. |
| `LIV_WITHDRAWAL_PERIOD` | L’animal {0} est en délai d’attente médicamenteux. |

## Module `logistics`

| Code | Message (FR) |
|---|---|
| `LOG_DELIVERY_NOT_SHIPPED` | Le BL {0} n’est pas en attente de livraison. |
| `LOG_TRIP_STATUS_INVALID` | La tournée {0} est au statut {1} : opération impossible. |
| `LOG_STOPS_PENDING` | {0} arrêt(s) sans livraison ni échec déclaré. |
| `LOG_TEMPERATURE_EXCURSION` | Tournée {0} : {1} relevé(s) hors plage de température non acquitté(s) par la qualité. |

## Module `maintenance`

| Code | Message (FR) |
|---|---|
| `MNT_KIND_INVALID` | Type d’équipement inconnu : {0}. |
| `MNT_LOCATION_UNKNOWN` | Emplacement inconnu : {0}. |
| `MNT_COUNTER_DECREASING` | Le relevé du compteur {0} ne peut pas être inférieur au dernier relevé ({1}). |
| `MNT_OPERATIONS_REQUIRED` | Décrivez les opérations du plan (10 caractères au moins). |
| `MNT_PLAN_TRIGGER_INVALID` | Déclencheur du plan incomplet : {0}. |
| `MNT_REQUEST_DESCRIPTION_REQUIRED` | PCI 0 : décrivez précisément l’anomalie (15 caractères au moins). |
| `MNT_CRITICALITY_REQUIRED` | PCI 0 : criticité obligatoire (sécurité, arrêt production, dégradé). |
| `MNT_STATUS_INVALID` | {0} est au statut {1} : opération impossible. |
| `MNT_DIAGNOSIS_REQUIRED` | PCI 1 : le diagnostic doit être décrit (15 caractères au moins). |
| `MNT_QTY_INVALID` | Quantité invalide. |
| `MNT_ASSIGNMENT_REQUIRED` | Affectez au moins un technicien. |
| `MNT_PERMIT_NUMBER_REQUIRED` | Numéro du permis de travail obligatoire. |
| `MNT_PERMIT_REQUIRED` | PCI 2 : l’OT {0} sur l’équipement {1} exige un permis de travail et la consignation. |
| `MNT_NO_VALID_WORKORDER` | PCI 3 : aucune pièce ne sort sans OT lancé valide. |
| `MNT_PART_SHORTAGE` | Stock disponible insuffisant : il manque {0}. |
| `MNT_EXTERNAL_INVALID` | Prestation externe incomplète (fournisseur, description, montant). |
| `MNT_REPORT_REQUIRED` | Compte rendu obligatoire (15 caractères au moins). |
| `MNT_REPORT_INCOMPLETE` | PCI 4 : l’OT {0} exige les heures réelles ({1} h saisies), le compte rendu et les pièces ({2} ligne(s) non soldée(s)). |
| `MNT_VALUATION_INCOMPLETE` | PCI 6 : l’OT {0} a {1} prestation(s) externe(s) non validée(s) : valorisation incomplète. |
| `SOD_MNT_REQUEST_TO_WORKORDER` | Séparation des tâches : {0} a émis la demande et ne peut pas la transformer en OT. |
| `SOD_MNT_PERMIT` | Séparation des tâches : {0} a validé le permis et ne peut pas être le seul exécutant. |
| `SOD_MNT_CONTRACTOR_REPORT` | Séparation des tâches : {0} a saisi le bon d’intervention et ne peut pas le valider. |
| `SOD_MNT_ACCEPTANCE` | Séparation des tâches : {0} a exécuté l’intervention ; la recette revient à la production. |
| `SOD_MNT_CLOSING` | Séparation des tâches : {0} a exécuté l’OT et ne peut pas en clôturer la valorisation. |
| `MNT_SUBCONTRACT_THRESHOLD` | PCI 1 : la prestation de {1} DA sur l’OT {0} dépasse le seuil d’engagement : une demande d’achat approuvée est obligatoire. |
| `MNT_REASON_REQUIRED` | Motif obligatoire (10 caractères au moins). |
| `MNT_CONTRACT_INVALID` | Contrat incomplet : code, objet (10 caractères), dates de début et de fin cohérentes, équipements de la société. |
| `MNT_CONTRACT_KIND_UNKNOWN` | Type de contrat {0} inconnu (paramétrés : {1}). |
| `MNT_CONTRACT_NOT_ACTIVE` | Le contrat {0} n’est pas validé (statut {1}). |
| `MNT_CONTRACT_NOT_IN_FORCE` | Le contrat {0} n’est pas en vigueur (du {1} au {2}). |
| `MNT_CONTRACT_SUPPLIER_MISMATCH` | Le contrat {0} est conclu avec un autre prestataire. |
| `MNT_CONTRACT_EQUIPMENT_NOT_COVERED` | L’équipement n’est pas couvert par le contrat {0}. |
| `MNT_CONTRACT_CEILING` | Le contrat {0} serait consommé à {1} DA, au-delà de son plafond de {2} DA. |
| `MNT_STOP_INVALID` | Arrêt incomplet : équipement de la société, description (10 caractères), fin après le début. |
| `MNT_STOP_CAUSE_UNKNOWN` | Cause d’arrêt {0} inconnue (paramétrées : {1}). |
| `MNT_STOP_OVERLAP` | L’équipement {0} a déjà un arrêt sur cette période ({1}). |
| `MNT_STOP_NOT_APPROVED` | L’arrêt {0} doit être approuvé par la production avant de commencer. |

## Module `masterdata`

| Code | Message (FR) |
|---|---|
| `DUAL_QTY_NEGATIVE` | Les quantités ne peuvent pas être négatives. |
| `DUAL_QTY_WEIGHT_REQUIRED` | Article {0} à poids variable : le poids réel est obligatoire. |
| `MD_DUAL_QTY_TOLERANCE` | Article {0} : poids réel {1} kg hors tolérance (attendu {2} kg ± {3} %). |
| `GTIN_INVALID` | Code GTIN invalide (clé de contrôle) : {0}. |
| `GTIN_ALREADY_USED` | Le code GTIN {0} est déjà attribué à un autre article. |
| `ITEM_NAME_REQUIRED` | La désignation est obligatoire. |
| `ITEM_TYPE_INVALID` | Type d’article invalide : {0}. |
| `ITEM_NOMINAL_WEIGHT_REQUIRED` | Un article à poids variable doit avoir un poids nominal. |
| `ITEM_SHELF_LIFE_TYPE_REQUIRED` | Précisez DLC ou DDM pour la durée de vie. |
| `ITEM_STATUS_INVALID` | Opération impossible dans le statut {0}. |
| `ITEM_NOT_USABLE` | L’article {0} n’est pas utilisable (statut {1}) : il doit être validé par le propriétaire de la donnée. |
| `UOM_UNKNOWN` | Unité inconnue : {0}. |
| `UOM_FACTOR_INVALID` | Facteur de conversion invalide : {0}. |
| `UOM_CONVERSION_MISSING` | Aucune conversion de {0} vers {1}. |
| `PARTNER_NAME_REQUIRED` | La raison sociale est obligatoire. |
| `PARTNER_ROLE_INVALID` | Rôle de tiers invalide : {0}. |
| `PARTNER_RC_REQUIRED` | Le registre de commerce (RC) est obligatoire. |
| `PARTNER_NIF_REQUIRED` | Le NIF est obligatoire. |
| `PARTNER_RC_FORMAT` | Format de RC invalide : {0}. |
| `PARTNER_NIF_FORMAT` | Format de NIF invalide : {0}. |
| `PARTNER_NIS_FORMAT` | Format de NIS invalide : {0}. |
| `PARTNER_AI_FORMAT` | Format d’article d’imposition invalide : {0}. |
| `PARTNER_DUPLICATE_NIF` | Un tiers existe déjà avec le NIF {0}. |
| `PARTNER_DUPLICATE_RC` | Un tiers existe déjà avec le RC {0}. |
| `PARTNER_CREDIT_LIMIT_INVALID` | Le plafond d’encours ne peut pas être négatif. |
| `PARTNER_NOT_USABLE` | Le tiers {0} n’est pas utilisable (statut {1}, rôle {2}). |
| `RIB_INVALID` | RIB invalide (20 chiffres, clé de contrôle) : {0}. |
| `BANK_ACCOUNT_NOT_PENDING` | Ce RIB n’est pas en attente de contre-appel. |
| `BANK_CALLBACK_NOTE_REQUIRED` | Indiquez la personne et le numéro appelés lors du contre-appel. |
| `SOD_MD_ITEM_VALIDATION` | Le créateur de l’article ({0}) ne peut pas le valider. |
| `SOD_MD_PARTNER_VALIDATION` | Le créateur du tiers ({0}) ne peut pas le valider. |
| `SOD_MD_BANK_CALLBACK` | Le contre-appel doit être fait par un autre utilisateur que le saisisseur du RIB ({0}). |
| `ZONE_KIND_INVALID` | Type de zone invalide : {0}. |
| `ZONE_TEMPERATURE_RANGE_INVALID` | Plage de température invalide. |
| `ADDRESS_KIND_INVALID` | Type d’adresse {0} inconnu (paramétrés : {1}). |
| `ADDRESS_LINE_REQUIRED` | L’adresse (rue, lieu-dit) est obligatoire (5 caractères au moins). |
| `ADDRESS_WILAYA_UNKNOWN` | Wilaya « {0} » absente du référentiel. |
| `ADDRESS_POSTAL_CODE_FORMAT` | Code postal {0} invalide (5 chiffres). |
| `MD_PARTNER_ADDRESS_REQUIRED` | Le tiers {0} doit avoir une adresse de facturation avant validation. |

## Module `payroll`

| Code | Message (FR) |
|---|---|
| `PAY_ITEM_UNKNOWN` | Rubrique de paie inconnue : {0}. |
| `PAY_PERIOD_CLOSED` | La paie de {0} est validée : plus aucune modification. |
| `PAY_OVERTIME_CAP` | PCI 2 : {1} heure(s) supplémentaire(s) pour {0}, au-delà du plafond mensuel. |
| `PAY_MASS_VARIATION` | PCI 2 : la masse salariale de {0} varie de {1} % par rapport au mois précédent : justification requise (20 caractères). |
| `PAY_STATUS_INVALID` | La paie {0} est au statut {1}. |
| `PAY_DEDUCTIONS_NOT_POSTABLE` | Retenues hors schéma de paie ({0} DA) : complétez le schéma comptable. |
| `PAY_NO_EMPLOYEE_FILE` | Aucun dossier salarié n’est rattaché à votre compte. |
| `SOD_PAY_VALIDATION` | Séparation des tâches : {0} a calculé la paie et ne peut pas la valider. |
| `SOD_PAY_PAYMENT` | Séparation des tâches : {0} a calculé ou validé la paie et ne peut pas exécuter le virement. |

## Module `planning`

| Code | Message (FR) |
|---|---|
| `PLN_FORECAST_STALE` | PCI 0 : {0} prévision(s) de plus de {1} jours utilisée(s) par le CBN. |
| `PLN_CAPACITY_EXCEEDED` | PCI 1 : le plan {0} dépasse la capacité sur {1} jour(s)-poste ; dérogation motivée requise. |
| `PLN_RUN_NOT_PROPOSED` | Le calcul {0} n’est plus à valider. |
| `PLN_BOM_CYCLE` | Nomenclature cyclique : l’article {0} se contient lui-même ; corrigez la nomenclature avant le calcul. |

## Module `platform`

| Code | Message (FR) |
|---|---|
| `AUTH_REQUIRED` | Authentification requise. |
| `VALIDATION_FAILED` | Les données saisies sont invalides. |
| `CONCURRENT_MODIFICATION` | Le document a été modifié par un autre utilisateur. Rechargez-le avant de continuer. |
| `ACCESS_DENIED` | Accès refusé : permission {0} requise. |
| `NOT_FOUND` | {0} introuvable : {1}. |
| `DUPLICATE_CODE` | Le code {0} existe déjà. |
| `DUPLICATE_HOLIDAY` | Un jour férié existe déjà le {0}. |
| `INVALID_CODE` | Code invalide : {0}. |
| `INVALID_DECISION` | Décision invalide : {0}. |
| `INVALID_PERMISSION_PATTERN` | Motif de permission invalide : {0} (format module:ressource:action). |
| `REASON_REQUIRED` | Un motif est obligatoire. |
| `ROLE_INACTIVE` | Le rôle {0} est inactif. |
| `SOD_CONFLICT` | Affectation refusée : conflit de séparation des tâches ({0}). Une dérogation motivée approuvée est requise. |
| `SOD_EXECUTION` | Opération refusée par la séparation des tâches ({0}) : la même personne ne peut pas exécuter les deux étapes. |
| `SOD_WF_SELF_APPROVAL` | Auto-approbation interdite : l’initiateur ({0}) ne peut pas valider son propre document. |
| `SOD_SOD_OVERRIDE_APPROVAL` | Le demandeur ({0}) ne peut pas approuver sa propre demande. |
| `SOD_OVERRIDE_JUSTIFICATION_REQUIRED` | Une justification détaillée (10 caractères minimum) est obligatoire. |
| `SOD_OVERRIDE_NOT_PENDING` | Cette dérogation a déjà été traitée. |
| `ACCESS_REVIEW_INCOMPLETE` | Revue incomplète : {0} ligne(s) sans décision. |
| `CAMPAIGN_CLOSED` | La campagne est clôturée. |
| `DELEGATION_PERIOD_INVALID` | Période de délégation invalide. |
| `DELEGATION_TO_SELF` | Impossible de se déléguer à soi-même. |
| `DOCUMENT_INTEGRITY_VIOLATION` | Intégrité du document {0} compromise (empreinte différente). |
| `DOCUMENT_UNDER_RETENTION` | Suppression impossible : document conservé jusqu’au {0}. |
| `HELPDESK_PRIORITY_INVALID` | Priorité invalide : {0} (P1 à P4). |
| `HELPDESK_RESOLUTION_REQUIRED` | La description de la résolution est obligatoire. |
| `IMPORT_FILE_UNREADABLE` | Fichier illisible : {0}. |
| `IMPORT_MISSING_COLUMNS` | Colonnes obligatoires absentes : {0}. |
| `NUMBERING_PATTERN_INVALID` | Format de numérotation invalide : {0} (le jeton SEQ est obligatoire). |
| `NUMBERING_SITE_REQUIRED` | Le site est obligatoire pour cette numérotation. |
| `PARAMETER_INVALID_VALUE` | Valeur {0} invalide pour le type {1}. |
| `TRANSPORT_FORMAT_INVALID` | Paquet de paramétrage invalide. |
| `TRANSPORT_SIGNATURE_INVALID` | Signature du paquet invalide : contenu altéré ou clé différente. |
| `TRANSPORT_UNKNOWN_SECTION` | Section inconnue : {0}. |
| `WORKFLOW_ALREADY_PENDING` | Un circuit de validation est déjà en cours pour {0} {1}. |
| `WORKFLOW_NOT_APPROVER` | Vous n’êtes pas habilité à valider cette étape (rôle {0} requis). |
| `WORKFLOW_NOT_CONFIGURED` | Aucun circuit de validation n’est paramétré pour {0}. |
| `WORKFLOW_REJECT_REASON_REQUIRED` | Le motif du refus est obligatoire. |
| `WORKFLOW_STEPS_REQUIRED` | Le circuit doit comporter au moins une étape. |
| `WORKFLOW_TASK_NOT_PENDING` | Cette tâche a déjà été traitée. |
| `SOD_TRS_PAYMENT_DOUBLE_SIGNATURE` | Double signature refusée : {0} a déjà signé cet ordre de virement. |
| `SOD_TRS_RIB_ENTRY_SIGNATURE` | Signature refusée : {0} a saisi un RIB de cet ordre de virement. |
| `SOD_TRS_MANDATE_SELF_GRANT` | Un utilisateur ne peut pas s’attribuer lui-même un pouvoir de signature. |
| `SOD_ASSET_VALIDATION` | Mise en service refusée : {0} a créé la fiche d’immobilisation. |
| `SOD_ASSET_DISPOSAL` | Validation refusée : {0} a demandé la sortie de l’immobilisation. |
| `SOD_BUDGET_VALIDATION` | Validation refusée : {0} a préparé cette version budgétaire. |
| `SOD_BUDGET_OVERRIDE` | Autorisation refusée : {0} a demandé ce dépassement budgétaire. |
| `SOD_PUR_MATCH_EXCEPTION` | Acceptation refusée : {0} a enregistré cette facture. |
| `SOD_PUR_QUALITY_DECISION` | Décision qualité refusée : {0} a réceptionné la marchandise. |
| `SOD_PUR_CONTRACT_VALIDATION` | Validation refusée : {0} a rédigé ce contrat. |
| `SOD_PUR_ORDER_RECEIPT` | Réception refusée : {0} a émis le bon de commande. |
| `SOD_PUR_ORDER_INVOICE` | Saisie refusée : {0} a émis le bon de commande. |
| `SOD_P2P_INVOICE_BAP` | Bon à payer refusé : {0} a saisi la facture. |
| `INT_ROW_REJECTED` | Ligne {0} refusée ({1}) : {2}. |
| `INT_PAYLOAD_INVALID` | Contenu du message invalide : {0}. |
| `MFA_REQUIRED` | Second facteur d’authentification (MFA) exigé pour vos rôles : reconnectez-vous avec votre code à usage unique. |
| `ACCESS_END_DATE_REQUIRED` | Un accès demandé est toujours daté : la date de fin est obligatoire. |
| `ACCESS_DATES_INVALID` | Période d’accès invalide ({0} → {1}). |
| `ACCESS_DURATION_EXCEEDED` | Durée d’accès de {0} jours supérieure au maximum autorisé ({1} jours). |
| `ACCESS_REQUEST_NOT_PENDING` | La demande d’accès n’est plus en attente (statut {0}). |
| `SOD_IAM_ACCESS_REQUEST` | Validation refusée : {0} ne peut pas valider un accès qu’il a demandé ou dont il bénéficie. |
| `OPS_BACKUP_INVALID` | Compte rendu de sauvegarde invalide (type, cible et horaires obligatoires). |
| `OPS_BACKUP_CHECKSUM_REQUIRED` | Une sauvegarde réussie doit déclarer son empreinte SHA-256. |
| `OPS_BACKUP_NOT_SUCCESSFUL` | La sauvegarde {0} n’est pas réussie : rien à vérifier. |
| `OPS_DR_INVALID` | Exercice PRA invalide (scénario, sauvegarde, horaires et contrôles obligatoires). |
| `OPS_DR_BACKUP_NOT_VERIFIED` | La sauvegarde {0} n’est pas un point de restauration vérifié. |
| `OPS_DR_NOT_RECORDED` | L’exercice PRA est déjà décidé (statut {0}). |
| `OPS_DR_TARGETS` | Exercice hors objectifs : RTO {0} min (cible {1}), RPO {2} min (cible {3}) ou contrôles en échec. |
| `SOD_OPS_DR_VALIDATION` | Validation refusée : {0} a exécuté l’exercice PRA. |
| `OPS_DEPLOY_DOWNGRADE` | Version {0} antérieure à la version {1} déjà déployée en {2} : restaurer une sauvegarde. |
| `OPS_REVERSIBILITY_NOT_REQUESTED` | L’export de réversibilité n’est plus à valider (statut {0}). |
| `OPS_REVERSIBILITY_NOT_PRODUCED` | L’export de réversibilité n’est pas produit (statut {0}). |
| `SOD_OPS_REVERSIBILITY_EXPORT` | Validation refusée : {0} a demandé l’export de réversibilité. |

## Module `pos`

| Code | Message (FR) |
|---|---|
| `POS_SESSION_ALREADY_OPEN` | Une session est déjà ouverte sur la caisse {0}. |
| `POS_SESSION_NOT_OPEN` | La session {0} n’est pas ouverte. |
| `POS_SESSION_NOT_CLOSED` | La session {0} doit être clôturée (comptage) avant validation. |
| `POS_NOT_YOUR_SESSION` | Cette session appartient à {0}. |
| `POS_COUNT_REQUIRED` | Le comptage de la caisse est obligatoire. |
| `POS_CASH_VARIANCE` | Écart de caisse {1} DA sur la session {0} au-delà du seuil : justification obligatoire. |
| `SOD_POS_SESSION_CLOSE` | Séparation des tâches : {0} a tenu la caisse et ne peut pas en valider la clôture. |

## Module `production`

| Code | Message (FR) |
|---|---|
| `PRD_BOM_INPUT_REQUIRED` | La nomenclature doit comporter au moins un composant entrant. |
| `PRD_COST_SHARES_INVALID` | Les clés de répartition du coût des sorties doivent totaliser 1 (actuel {0}). |
| `PRD_BOM_NOT_DRAFT` | La nomenclature {0} n’est plus en brouillon. |
| `PRD_BOM_NOT_ACTIVE` | La nomenclature {0} n’est pas validée. |
| `PRD_QTY_INVALID` | Quantité à produire invalide. |
| `PRD_ORDER_STATUS_INVALID` | L’OF {0} est au statut {1} : opération impossible. |
| `PRD_MISSING_COMPONENTS` | PCI 2 : lancement de l’OF {0} refusé, manquants critiques : {1}. |
| `PRD_NOT_A_COMPONENT` | Cet article n’est pas un composant de l’OF. |
| `PRD_LOT_UNKNOWN` | Lot inconnu : {0}. |
| `PRD_NOT_AN_OUTPUT` | Cet article n’est pas une sortie de l’OF. |
| `PRD_NO_OUTPUT` | Aucune production déclarée sur l’OF {0}. |
| `PRD_UNDECLARED_LOSS` | PCI 4 : perte non déclarée de {1} % sur l’OF {0} ; déclarez les rebuts et déchets. |
| `SOD_P2PR_ORDER_LAUNCH` | Séparation des tâches : {0} a créé l’OF et ne peut pas le lancer. |
| `SOD_P2PR_BOM_APPROVAL` | Séparation des tâches : {0} a rédigé la nomenclature et ne peut pas la valider. |
| `PRD_SERVICE_PRICE_REQUIRED` | Le prix de la prestation de sous-traitance est obligatoire et positif. |
| `PRD_SCALE_CALIBRATION_OVERDUE` | PCI 3 : la balance {0} n’est plus étalonnée (dernier étalonnage : {1}) ; pesée refusée. |
| `PRD_SCALE_READING_REQUIRED` | PCI 3 : poids saisi à la main refusé pour {0} ; utilisez une pesée de balance connectée. |
| `PRD_SCALE_READING_INVALID` | Pesée refusée sur la balance {0} : instable, hors portée ou poids net nul. |
| `PRD_SCALE_READING_UNKNOWN` | Pesée inconnue. |
| `PRD_SCALE_READING_USED` | Cette pesée est déjà utilisée ({0}). |

## Module `purchasing`

| Code | Message (FR) |
|---|---|
| `PCI_P2P_0_COST_CENTER_REQUIRED` | PCI 0 : le centre de coût d’imputation est obligatoire. |
| `PCI_P2P_0_JUSTIFICATION_REQUIRED` | PCI 0 : la justification du besoin est obligatoire (10 caractères minimum). |
| `PCI_P2P_0_SPECIFICATIONS_REQUIRED` | PCI 0 : les spécifications techniques de l’article {0} sont obligatoires. |
| `PCI_P2P_2_CONFLICT_DECLARATION_REQUIRED` | PCI 2 : la déclaration d’absence de conflit d’intérêts est obligatoire pour enregistrer un devis. |
| `PCI_P2P_2_MIN_QUOTES` | PCI 2 : {0} devis reçu(s), {1} exigé(s) pour ce montant. |
| `PCI_P2P_3_PO_WITHOUT_REQUISITION` | PCI 3 : un bon de commande doit être adossé à une demande d’achat approuvée ({0}). |
| `PCI_P2P_3_PO_EXCEEDS_REQUISITION` | PCI 3 : le bon de commande ({0} DZD) dépasse la DA approuvée ({1} DZD) au-delà de la tolérance de {2} %. |
| `PCI_P2P_4_LATE_RECEIPT` | PCI 4 : bon de réception saisi {0} h après la livraison (délai {1} h). |
| `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED` | PCI 5 : la facture {0} présente un écart de prix de {1} % supérieur au seuil ; acceptation motivée ou avoir requis. |
| `PCI_P2P_5_QTY_NOT_RECEIVED` | PCI 5 : la facture {0} porte sur une quantité non reçue ou non acceptée. |
| `PUR_LINES_REQUIRED` | Au moins une ligne est obligatoire. |
| `PUR_DOCUMENT_NOT_EDITABLE` | Le document {0} est au statut {1} : opération impossible. |
| `PUR_NOT_REQUESTER` | Seul le demandeur peut modifier ou soumettre la DA {0}. |
| `PUR_REQUISITION_NOT_APPROVED` | La demande d’achat {0} n’est pas approuvée. |
| `PUR_RFQ_CLOSED` | La consultation {0} est clôturée. |
| `PUR_QUOTE_INCOMPLETE` | Le devis doit chiffrer toutes les lignes de la demande. |
| `PUR_QUOTE_NOT_IN_RFQ` | Ce devis n’appartient pas à la consultation. |
| `PUR_RFQ_NOT_AWARDED` | La consultation {0} n’est pas attribuée pour cette demande. |
| `PUR_SUPPLIER_NOT_AWARDED` | Le fournisseur n’est pas l’attributaire de la consultation {0}. |
| `PUR_CONTRACT_DATES_INVALID` | La date de fin du contrat précède sa date de début. |
| `PUR_CONTRACT_NOT_APPLICABLE` | Le contrat {0} n’est pas applicable (statut, fournisseur ou dates). |
| `PUR_LINE_NOT_IN_REQUISITION` | La ligne n’appartient pas à la demande d’achat. |
| `PUR_LINE_NOT_IN_ORDER` | La ligne n’appartient pas au bon de commande. |
| `PUR_PRICE_REQUIRED` | Aucun prix (devis, contrat ou saisie) pour l’article {0}. |
| `PUR_ACCOUNT_DETERMINATION_MISSING` | Aucune détermination de compte pour l’article {0}. |
| `PUR_ORDER_NOT_RECEIVABLE` | Le bon de commande {0} est au statut {1} : réception impossible. |
| `PUR_DELIVERY_IN_FUTURE` | La date de livraison ne peut pas être dans le futur. |
| `PUR_OVER_RECEIPT` | Surlivraison sur {0} : {1} reçu pour {2} commandé. |
| `PUR_LOT_REQUIRED` | Le numéro de lot est obligatoire pour l’article {0}. |
| `PUR_NOT_IN_QUARANTINE` | Cette ligne de réception n’est pas en quarantaine. |
| `PUR_SUPPLIER_NUMBER_REQUIRED` | Le numéro de facture du fournisseur est obligatoire. |
| `PUR_INVOICE_DUPLICATE` | La facture fournisseur {0} est déjà enregistrée. |
| `PUR_INVOICE_QTY_REQUIRED` | Quantité facturée obligatoire sur la ligne {0}. |
| `PUR_NO_MATCH_EXCEPTION` | La facture {0} n’a pas d’écart de rapprochement à accepter. |

## Module `quality`

| Code | Message (FR) |
|---|---|
| `QUA_PLAN_EMPTY` | Un plan de contrôle doit comporter au moins une caractéristique. |
| `QUA_TOLERANCE_REQUIRED` | Tolérance (minimum ou maximum) obligatoire pour {0}. |
| `QUA_STATUS_INVALID` | {0} est au statut {1} : opération impossible. |
| `QUA_CHARACTERISTIC_UNKNOWN` | Caractéristique inconnue pour ce plan. |
| `QUA_INSTRUMENT_REQUIRED` | PCI 0 : instrument de mesure obligatoire pour {0}. |
| `QUA_INSTRUMENT_CALIBRATION_OVERDUE` | PCI 0 : l’instrument {0} n’est plus étalonné (dernier étalonnage : {1}). |
| `QUA_REAGENT_REQUIRED` | PCI 0 : lot de réactif obligatoire pour {0}. |
| `QUA_RESULT_REQUIRED` | Résultat obligatoire pour {0}. |
| `QUA_RESULTS_OUT_OF_TOLERANCE` | PCI 1 : l’inspection {0} est hors tolérance ; refusez le lot ou faites valider une dérogation. |
| `QUA_DEROGATION_REASON_REQUIRED` | Une dérogation doit être motivée (20 caractères au moins). |
| `QUA_INSPECTION_NOT_ACCEPTED` | PCI 2 : le lot {0} ne peut pas être libéré, inspection(s) non acceptée(s) : {1}. |
| `QUA_TITLE_REQUIRED` | Intitulé obligatoire. |
| `QUA_SEVERITY_INVALID` | Gravité inconnue : {0}. |
| `QUA_DISPOSITION_INVALID` | Décision inconnue : {0}. |
| `QUA_NC_CAPA_REQUIRED` | La non-conformité {0} (majeure ou critique) ne peut être clôturée sans action corrective. |
| `QUA_NC_SCRAP_EXECUTIVE` | PCI 4 : destruction au-delà du seuil, validation de la Direction générale requise. |
| `QUA_OWNER_REQUIRED` | Responsable obligatoire. |
| `QUA_CAPA_METHOD_REQUIRED` | PCI 5 : méthode d’analyse obligatoire (5 pourquoi, Ishikawa, 8D). |
| `QUA_CAPA_ROOT_CAUSE_REQUIRED` | PCI 5 : la cause racine doit être décrite (20 caractères au moins). |
| `QUA_CAPA_ACTIONS_REQUIRED` | Le plan doit comporter au moins une action décrite. |
| `QUA_EVIDENCE_REQUIRED` | Preuve de réalisation obligatoire. |
| `QUA_CAPA_EFFECTIVENESS_TOO_EARLY` | PCI 6 : l’efficacité de la CAPA {0} ne peut être vérifiée qu’à partir du {1}. |
| `QUA_SCOPE_REQUIRED` | Périmètre de l’audit obligatoire. |
| `QUA_FINDING_REQUIRED` | Le constat doit être décrit (10 caractères au moins). |
| `QUA_REPORT_REQUIRED` | Le rapport d’audit doit être rédigé (20 caractères au moins). |
| `QUA_AUDIT_EVIDENCE_REQUIRED` | L’audit {0} ne peut être clôturé sans preuve jointe. |
| `QUA_AUDIT_OPEN_FINDINGS` | L’audit {0} a {1} constat(s) sans plan d’action validé. |
| `QUA_CORRECTIVE_ACTION_REQUIRED` | HACCP : décrivez l’action corrective (10 caractères au moins). |
| `QUA_HACCP_DEVIATION` | HACCP : valeur {1} hors limites critiques du CCP {0}. |
| `QUA_DOCUMENT_FILE_REQUIRED` | Le fichier du document est obligatoire. |
| `SOD_Q2R_DEROGATION` | Séparation des tâches : {0} a saisi les résultats et ne peut pas accorder la dérogation. |
| `SOD_QUA_PLAN_APPROVAL` | Séparation des tâches : {0} a rédigé le plan de contrôle et ne peut pas le valider. |
| `SOD_Q2R_CAPA_PLAN` | Séparation des tâches : {0} est responsable de la CAPA et ne peut pas valider seul son plan. |
| `SOD_Q2R_CAPA_EFFECTIVENESS` | Séparation des tâches : {0} a exécuté la CAPA et ne peut pas en déclarer l’efficacité. |
| `SOD_HACCP_PLAN_APPROVAL` | Séparation des tâches : {0} a défini le CCP et ne peut pas valider ses limites. |
| `SOD_HACCP_VERIFICATION` | Séparation des tâches : {0} a saisi le relevé et ne peut pas le vérifier. |
| `SOD_QUA_DOCUMENT_APPROVAL` | Séparation des tâches : {0} a rédigé le document et ne peut pas l’approuver. |

## Module `sales`

| Code | Message (FR) |
|---|---|
| `SAL_PRICELIST_INVALID` | Tarif incomplet : code et date de début obligatoires. |
| `SAL_PRICELIST_NOT_DRAFT` | Le tarif {0} n’est plus modifiable. |
| `SAL_NO_PRICE` | Aucun tarif en vigueur pour l’article {0}. |
| `SAL_DISCOUNT_INVALID` | Remise invalide : {0} %. |
| `SAL_ORDER_STATUS_INVALID` | La commande {0} est au statut {1} : opération impossible. |
| `SAL_DELIVERY_STATUS_INVALID` | Le BL {0} est au statut {1} : opération impossible. |
| `SAL_POD_SIGNATORY_REQUIRED` | Le nom du signataire du BL est obligatoire. |
| `SAL_NOTHING_TO_INVOICE` | Aucun BL émargé à facturer pour la commande {0}. |
| `SAL_INVOICE_LINE_UNKNOWN` | Ligne de facture inconnue. |
| `SAL_CREDIT_EXCEEDS_INVOICE` | L’avoir dépasse la quantité facturée restante ({0}). |
| `SAL_CREDITNOTE_NOT_DRAFT` | L’avoir n’est plus en brouillon. |
| `SAL_RECEIPT_AMOUNT_INVALID` | Montant d’encaissement invalide. |
| `SAL_RECEIPT_ACCOUNT_REQUIRED` | Le compte de trésorerie est obligatoire. |
| `O2C_PCI_0_PRICE_OVERRIDE` | PCI 0 : le prix saisi pour {0} diffère du tarif ({1}) ; prix manuel interdit. |
| `O2C_PCI_4_POD_REQUIRED` | PCI 4 : BL émargé (preuve de livraison) obligatoire — {0}. |
| `O2C_PCI_5_CUSTOMER_ID` | PCI 5 : RC et NIF du client {0} obligatoires pour facturer. |
| `SOD_O2C_PRICELIST_APPROVAL` | Séparation des tâches : {0} a préparé le tarif et ne peut pas l’activer. |
| `SOD_O2C_DISCOUNT_APPROVAL` | Séparation des tâches : {0} a saisi la commande et ne peut pas valider sa remise. |
| `SOD_O2C_CREDIT_RELEASE` | Séparation des tâches : {0} a saisi la commande et ne peut pas la débloquer. |
| `SOD_O2C_CREDITNOTE` | Séparation des tâches : {0} a créé l’avoir et ne peut pas le valider. |
| `SAL_ANALYSIS_INVALID` | Analyse des ventes invalide : code, libellé, axe (client, article, canal, commercial, mois), période et seuil de marge (0 à 100) sont requis ({0}). |
| `SAL_ANALYSIS_FROZEN` | L’analyse {0} est déjà figée. |
| `SAL_ANALYSIS_RECONCILED` | L’analyse {0} n’est pas rapprochée de la comptabilité (écart {1} DZD, pièces non comptabilisées : {2}) : elle ne peut pas être figée. |
| `SOD_SAL_ANALYSIS_FREEZE` | Séparation des tâches : {0} a produit l’analyse et ne peut pas la figer. |

## Module `supplierportal`

| Code | Message (FR) |
|---|---|
| `PORTAL_NO_ACCOUNT` | Aucun accès fournisseur actif n’est associé à votre compte. |
| `PORTAL_INVOICE_INCOMPLETE` | Le numéro et le montant de la facture sont obligatoires. |
| `PORTAL_INVOICE_DUPLICATE` | La facture {0} a déjà été déposée. |
| `PORTAL_SUBMISSION_PROCESSED` | Ce dépôt a déjà été traité. |

## Module `tax`

| Code | Message (FR) |
|---|---|
| `TAX_RATE_MISSING` | Aucun taux de {0} en vigueur au {1}. |
| `TAX_INACTIVE` | La taxe {0} est désactivée. |
| `TAX_NOT_FLAT` | La taxe {0} est à barème : utilisez le calcul par tranches. |
| `TAX_VAT_CREDIT_NOT_SETTLED` | Crédit de TVA : pas de liquidation à payer ce mois-ci (report du crédit). |

## Module `treasury`

| Code | Message (FR) |
|---|---|
| `TRS_FORMAT_UNKNOWN` | Format de relevé inconnu : {0}. |
| `TRS_STATEMENT_ALREADY_IMPORTED` | Le relevé {0} a déjà été importé. |
| `TRS_STATEMENT_LINE_INVALID` | Ligne {0} du relevé illisible : {1}. |
| `TRS_NOTHING_TO_PAY` | Aucune échéance fournisseur à payer au {0}. |
| `TRS_RIB_NOT_VERIFIED` | Le RIB du fournisseur {0} n’est pas confirmé par contre-appel : paiement impossible. |
| `TRS_RIB_RECENT_CHANGE` | RIB modifié il y a {0} jour(s) (délai de vigilance : {1} jours). |
| `TRS_RIB_CHANGED_SINCE_SIGNATURE` | Le RIB du fournisseur {0} a changé depuis la signature : ordre à refaire. |
| `TRS_NO_MANDATE` | Aucun pouvoir de signature valide couvrant {0} DZD sur ce compte. |
| `TRS_ORDER_STATUS_INVALID` | L’ordre de virement est au statut {0} : signature impossible. |
| `TRS_ORDER_NOT_APPROVED` | L’ordre {0} n’a pas ses deux signatures. |

## Module `warehouse`

| Code | Message (FR) |
|---|---|
| `WMS_TASK_NOT_OPEN` | La tâche {0} n’est plus ouverte. |
| `WMS_LOCATION_UNKNOWN` | Emplacement scanné inconnu ou bloqué : {0}. |
| `WMS_TEMPERATURE_CLASS` | L’article {0} ne peut pas être rangé en {1} (classe de température incompatible). |
| `WMS_QTY_EXCEEDED` | Quantité {0} invalide (maximum {1}). |
| `WMS_PICK_LIST_STATUS_INVALID` | La liste de préparation {0} est au statut {1} : opération impossible. |
| `WMS_WRONG_LOCATION` | Mauvais emplacement : {0} scanné, {1} attendu. |
| `WMS_WRONG_LOT` | Mauvais lot : {0} scanné, {1} alloué (FEFO). |
| `WMS_CONTROL_MISMATCH` | Contrôle final : écart sur le lot {0} ; expédition bloquée. |
| `SOD_O2C_PICKING_CONTROL` | Séparation des tâches : {0} a préparé la commande et ne peut pas en faire le contrôle final. |


## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
