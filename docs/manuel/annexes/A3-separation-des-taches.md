---
title: Annexe A3 — Séparation des tâches
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A3 — Séparation des tâches

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

La séparation des tâches s'applique à deux niveaux :

1. **Incompatibilités d'affectation** : deux permissions qui ne peuvent pas être détenues par le même utilisateur. Une incompatibilité `BLOCKING` empêche l'affectation du rôle ; `WARNING` exige une dérogation motivée et datée.
2. **Règles d'exécution** : sur un document donné, la personne qui prépare ne peut pas valider (`SegregationOfDuties.assertDistinct`). Le refus affiche le code de la règle.

## Incompatibilités d'affectation (37)

| Code | Processus | Description | Permission A | Permission B | Sévérité | Active |
|---|---|---|---|---|---|---|
| `SOD_ADM_1` | ADM | Celui qui affecte les rôles ne valide pas les dérogations SoD. | `platform:assignment:create` | `platform:sod:validate` | ALERT | oui |
| `SOD_ADM_2` | ADM | L'administrateur fonctionnel n'administre pas la sécurité. | `platform:config:admin` | `platform:assignment:create` | BLOCK | oui |
| `SOD_H2R_0` | H2R | Le manager ne signe pas seul une promesse d'embauche. | `hr:offer:create` | `hr:offer:validate` | ALERT | oui |
| `SOD_H2R_1` | H2R | Le créateur de la fiche salarié ne valide pas seul l'entrée en paie. | `hr:employee:create` | `payroll:enrolment:validate` | ALERT | oui |
| `SOD_H2R_2` | H2R | Le gestionnaire paie n'exécute pas le virement des salaires. | `payroll:run:create` | `treasury:transfer:validate` | BLOCK | oui |
| `SOD_H2R_5` | H2R | Seule la DSI révoque les accès (la RH ne les administre pas). | `hr:exit:create` | `platform:user:admin` | BLOCK | oui |
| `SOD_MNT_0` | MNT | Le demandeur ne transforme pas sa DI en OT. | `maintenance:request:create` | `maintenance:workorder:create` | ALERT | oui |
| `SOD_MNT_1` | MNT | Le technicien diagnostiqueur n'émet pas de commande de pièces. | `maintenance:diagnosis:create` | `purchasing:order:create` | BLOCK | oui |
| `SOD_MNT_2` | MNT | Le valideur HSE n'est pas le seul exécutant. | `maintenance:permit:validate` | `maintenance:workorder:update` | ALERT | oui |
| `SOD_MNT_4` | MNT | Le sous-traitant ne valide pas son propre bon. | `maintenance:contractorreport:create` | `maintenance:contractorreport:validate` | BLOCK | oui |
| `SOD_O2C_0` | O2C | L'agent ADV ne peut pas modifier un prix contractuel. | `sales:order:create` | `sales:pricelist:update` | BLOCK | oui |
| `SOD_O2C_1` | O2C | Le commercial ne peut jamais débloquer une commande bloquée pour encours. | `sales:order:create` | `sales:credit:validate` | BLOCK | oui |
| `SOD_O2C_2` | O2C | Le commercial ne réserve ni ne sort de stock manuellement. | `sales:order:create` | `inventory:reservation:create` | BLOCK | oui |
| `SOD_O2C_3` | O2C | Le préparateur ne peut pas être le contrôleur final. | `warehouse:picking:create` | `warehouse:picking:validate` | ALERT | oui |
| `SOD_O2C_4` | O2C | Le transporteur ou le magasinier ne peut pas émettre la facture client. | `logistics:delivery:update` | `sales:invoice:create` | BLOCK | oui |
| `SOD_O2C_4B` | O2C | Le magasinier ne peut pas émettre la facture client. | `inventory:movement:create` | `sales:invoice:create` | BLOCK | oui |
| `SOD_O2C_5` | O2C | Le facturier ne peut pas encaisser. | `sales:invoice:create` | `treasury:receipt:create` | BLOCK | oui |
| `SOD_O2C_6` | O2C | L'agent de recouvrement ne valide pas d'avoir. | `sales:collection:update` | `sales:creditnote:validate` | BLOCK | oui |
| `SOD_O2C_7` | O2C | Le rapprocheur bancaire ne modifie pas les RIB clients. | `treasury:reconciliation:create` | `masterdata:bankaccount:update` | BLOCK | oui |
| `SOD_O2C_7B` | O2C | Le rapprocheur bancaire ne modifie pas le plan comptable. | `treasury:reconciliation:create` | `finance:account:admin` | BLOCK | oui |
| `SOD_P2P_0` | P2P | Le demandeur ne peut pas approuver ses propres demandes d'achat (contrôle à l'exécution). | `purchasing:requisition:create` | `purchasing:requisition:validate` | ALERT | oui |
| `SOD_P2P_1` | P2P | L'approbateur budgétaire ne peut pas être l'acheteur qui négocie. | `purchasing:budget:validate` | `purchasing:rfq:update` | BLOCK | oui |
| `SOD_P2P_2` | P2P | L'acheteur ne peut pas réceptionner la marchandise. | `purchasing:order:create` | `purchasing:receipt:create` | BLOCK | oui |
| `SOD_P2P_3` | P2P | L'émetteur du bon de commande ne peut pas saisir ni valider la facture fournisseur. | `purchasing:order:create` | `purchasing:invoice:create` | BLOCK | oui |
| `SOD_P2P_3B` | P2P | L'émetteur du bon de commande ne peut pas valider la facture fournisseur. | `purchasing:order:create` | `purchasing:invoice:validate` | BLOCK | oui |
| `SOD_P2P_4` | P2P | Le magasinier n'a aucun accès à la trésorerie. | `purchasing:receipt:create` | `treasury:*:*` | BLOCK | oui |
| `SOD_P2P_5` | P2P | Le saisisseur de la facture ne peut pas valider le bon à payer. | `purchasing:invoice:create` | `purchasing:invoice:validate` | ALERT | oui |
| `SOD_P2P_6` | P2P | Le saisisseur de RIB fournisseur ne peut pas signer les virements. | `masterdata:bankaccount:update` | `treasury:payment:validate` | BLOCK | oui |
| `SOD_TRS_1` | P2P | Le préparateur des virements ne les signe pas. | `treasury:payment:create` | `treasury:payment:validate` | BLOCK | oui |
| `SOD_P2PR_2` | P2PR | Le créateur d'un OF ne déclare pas son démarrage. | `production:order:create` | `production:order:release` | ALERT | oui |
| `SOD_P2PR_4` | P2PR | La production ne modifie pas la nomenclature. | `production:declaration:create` | `production:bom:update` | BLOCK | oui |
| `SOD_P2PR_5` | P2PR | La production n'a aucun droit sur la libération qualité. | `production:declaration:create` | `quality:lot:release` | BLOCK | oui |
| `SOD_P2PR_6` | P2PR | Le magasinier valide le physique, le contrôleur de gestion la clôture financière. | `inventory:transfer:validate` | `production:costing:validate` | BLOCK | oui |
| `SOD_Q2R_1` | Q2R | Le technicien de laboratoire ne déroge pas seul. | `quality:result:create` | `quality:derogation:validate` | BLOCK | oui |
| `SOD_Q2R_2` | Q2R | La logistique n'a aucun droit sur le statut qualité. | `logistics:delivery:update` | `quality:lot:release` | BLOCK | oui |
| `SOD_Q2R_3` | Q2R | L'agent qui isole ne décide pas du sort du lot. | `quality:lot:block` | `quality:nonconformity:validate` | ALERT | oui |
| `SOD_Q2R_5` | Q2R | Le responsable CAPA n'est pas le seul valideur du plan. | `quality:capa:create` | `quality:capa:validate` | ALERT | oui |

## Règles d'exécution (70)

| Code | Processus | Description | Active |
|---|---|---|---|
| `SOD_OVERRIDE_APPROVAL` | ADM | Le demandeur d'une dérogation SoD ne peut pas l'approuver. | oui |
| `WF_SELF_APPROVAL` | ADM | Un initiateur ne peut pas approuver une tâche de son propre circuit de validation. | oui |
| `BI_KPI_CHANGE` | BI | Le demandeur d'une modification du paramétrage d'un indicateur ne la valide pas. | oui |
| `INT_API_CLIENT` | DSI | Le créateur d'un client API ne l'active pas. | oui |
| `INT_INTERFACE_CHANGE` | DSI | L'auteur d'une fiche interface ne la valide pas. | oui |
| `INT_PAYLOAD_FIX` | DSI | Le correcteur du contenu d'un message en erreur ne le rejoue pas. | oui |
| `OPS_DR_VALIDATION` | DSI | L'exécutant d'un exercice de restauration ne le valide pas. | oui |
| `OPS_REVERSIBILITY_EXPORT` | DSI | Le demandeur d'un export de réversibilité ne le valide pas. | oui |
| `ASSET_DISPOSAL` | FIN | La sortie d'une immobilisation est validée par un autre utilisateur que le demandeur. | oui |
| `ASSET_VALIDATION` | FIN | Le créateur d'une fiche d'immobilisation ne la met pas en service. | oui |
| `BUDGET_OVERRIDE` | FIN | Le demandeur d'un dépassement budgétaire ne l'autorise pas. | oui |
| `BUDGET_VALIDATION` | FIN | Le préparateur d'une version budgétaire ne la valide pas. | oui |
| `FIN_JOURNAL_VALIDATION` | FIN | Le saisisseur d'une écriture manuelle ne la valide pas. | oui |
| `EXP_APPROVAL` | H2R | L'auteur d'une note de frais ne l'approuve ni ne la contrôle. | oui |
| `EXP_PAYMENT` | H2R | L'approbateur ou le contrôleur d'une note de frais ne la rembourse pas. | oui |
| `H2R_PAYROLL_ENROLMENT` | H2R | L'entrée en paie est validée par un autre agent que le créateur de la fiche. | oui |
| `HR_EVALUATION` | H2R | Un évaluateur ne valide pas l'enveloppe d'augmentation. | oui |
| `HR_EXIT` | H2R | L'agent qui calcule le STC ne révoque pas les accès. | oui |
| `HR_HIRING` | H2R | Le demandeur d'un recrutement ne le décide pas. | oui |
| `HR_INTEGRATION` | H2R | Le créateur d'une fiche salarié ne valide pas seul son entrée en paie. | oui |
| `HR_LEAVE_APPROVAL` | H2R | Un salarié n'approuve pas son propre congé. | oui |
| `HR_TRAINING_PAYMENT` | H2R | L'organisateur d'une formation n'en valide pas le paiement. | oui |
| `PAY_PAYMENT` | H2R | Le calculateur ou le valideur de la paie n'exécute pas le virement. | oui |
| `PAY_VALIDATION` | H2R | Le gestionnaire qui calcule la paie ne la valide pas. | oui |
| `IAM_ACCESS_REQUEST` | IAM | Le demandeur d'un accès (ou son bénéficiaire) ne le valide pas. | oui |
| `INV_ADJUSTMENT` | INV | Le saisisseur d'un ajustement de stock ne le valide pas. | oui |
| `INV_TRANSFER_RECEIPT` | INV | L'expéditeur d'un transfert inter-sites n'en valide pas la réception. | oui |
| `MD_ITEM_VALIDATION` | MD | Le créateur d'un article ne le valide pas. | oui |
| `MD_PARTNER_VALIDATION` | MD | Le créateur d'un tiers ne le valide pas. | oui |
| `MNT_ACCEPTANCE` | MNT | La recette de remise en service n'est pas faite par un exécutant de l'OT. | oui |
| `MNT_CLOSING` | MNT | L'exécutant d'un OT ne clôture pas sa valorisation. | oui |
| `MNT_CONTRACTOR_REPORT` | MNT | Le sous-traitant ne valide pas son bon. | oui |
| `MNT_CONTRACT_APPROVAL` | MNT | Le rédacteur d'un contrat prestataire ne le valide pas. | oui |
| `MNT_PERMIT` | MNT | Le valideur du permis de travail n'est pas le seul exécutant. | oui |
| `MNT_REQUEST_TO_WORKORDER` | MNT | Le demandeur ne transforme pas sa DI en OT. | oui |
| `MNT_STOP_APPROVAL` | MNT | Le demandeur d'un arrêt programmé ne l'approuve pas (approbation par la production). | oui |
| `CRM_CONVERSION` | O2C | Le commercial qui convertit une opportunité ne valide pas le tiers créé. | oui |
| `O2C_CREDITNOTE` | O2C | Le créateur d'un avoir ne le valide pas. | oui |
| `O2C_CREDIT_RELEASE` | O2C | L'agent qui saisit la commande ne la débloque pas pour encours. | oui |
| `O2C_DISCOUNT_APPROVAL` | O2C | L'agent qui saisit la commande ne valide pas sa remise hors barème. | oui |
| `O2C_PICKING_CONTROL` | O2C | Le préparateur n'effectue pas le contrôle final. | oui |
| `O2C_PRICELIST_APPROVAL` | O2C | L'auteur d'un tarif ne l'active pas (séparation fixation / saisie des prix). | oui |
| `POS_SESSION_CLOSE` | O2C | Le caissier ne valide pas seul la clôture de sa caisse. | oui |
| `SAL_ANALYSIS_FREEZE` | O2C | L'auteur d'une analyse des ventes ne la fige pas. | oui |
| `MD_BANK_CALLBACK` | P2P | Le contre-appel d'un RIB est réalisé par un autre utilisateur que le saisisseur. | oui |
| `P2P_INVOICE_BAP` | P2P | Le saisisseur de la facture ne valide pas le bon à payer. | oui |
| `P2P_REQUISITION_APPROVAL` | P2P | Le demandeur ne peut pas approuver sa demande d'achat. | oui |
| `PUR_CONTRACT_VALIDATION` | P2P | Le rédacteur d'un contrat fournisseur ne le valide pas. | oui |
| `PUR_MATCH_EXCEPTION` | P2P | L'écart de rapprochement d'une facture est accepté par un autre utilisateur que le saisisseur. | oui |
| `PUR_ORDER_INVOICE` | P2P | L'émetteur du bon de commande n'enregistre pas la facture fournisseur. | oui |
| `PUR_ORDER_RECEIPT` | P2P | L'acheteur qui a émis le bon de commande ne réceptionne pas la marchandise. | oui |
| `PUR_QUALITY_DECISION` | P2P | La décision qualité sur une réception est prise par un autre utilisateur que le réceptionnaire. | oui |
| `TRS_MANDATE_SELF_GRANT` | P2P | Un utilisateur ne s'attribue pas lui-même un pouvoir de signature. | oui |
| `TRS_PAYMENT_DOUBLE_SIGNATURE` | P2P | Les deux signatures d'un ordre de virement sont de deux personnes différentes. | oui |
| `TRS_RIB_ENTRY_SIGNATURE` | P2P | Le saisisseur d'un RIB ne signe pas un ordre de virement qui le contient. | oui |
| `P2PR_BOM_APPROVAL` | P2PR | Le rédacteur d'une nomenclature ne la valide pas. | oui |
| `P2PR_ORDER_LAUNCH` | P2PR | Le créateur d'un OF ne le lance pas en fabrication. | oui |
| `P2PR_ORDER_RELEASE` | P2PR | Le créateur de l'OF ne le lance pas. | oui |
| `HACCP_PLAN_APPROVAL` | Q2R | Le rédacteur d'un CCP ne valide pas ses limites critiques. | oui |
| `HACCP_VERIFICATION` | Q2R | L'opérateur qui saisit un relevé HACCP ne le vérifie pas. | oui |
| `INV_EXPIRY_CHANGE` | Q2R | Le demandeur d'une correction de date de péremption ne la valide pas. | oui |
| `Q2R_CAPA_EFFECTIVENESS` | Q2R | L'exécutant d'une CAPA ne déclare pas son efficacité. | oui |
| `Q2R_CAPA_PLAN` | Q2R | Le responsable CAPA ne valide pas seul son plan. | oui |
| `Q2R_DEROGATION` | Q2R | L'analyste qui constate un écart n'accorde pas la dérogation. | oui |
| `Q2R_ISOLATION_DECISION` | Q2R | L'agent qui isole un lot ne décide pas de son sort. | oui |
| `Q2R_RELEASE_DOUBLE_VALIDATION` | Q2R | La libération d'un lot requiert deux valideurs AQ distincts. | oui |
| `QUA_DOCUMENT_APPROVAL` | Q2R | Le rédacteur d'un document qualité ne l'approuve pas. | oui |
| `QUA_PLAN_APPROVAL` | Q2R | Le rédacteur d'un plan de contrôle ne le valide pas. | oui |
| `INV_REVALUATION` | STK | Le demandeur d'une réévaluation du coût moyen ne la valide pas. | oui |
| `INV_VALUATION_VALIDATION` | STK | L'auteur d'une valorisation du stock ne la valide pas. | oui |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
