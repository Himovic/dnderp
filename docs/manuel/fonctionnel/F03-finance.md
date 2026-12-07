---
title: F03 — Finance, trésorerie, fiscalité, immobilisations, budgets et consolidation
version: 1.0
owner: Direction financière
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F03 — Finance, trésorerie, fiscalité, immobilisations, budgets et consolidation

Groupe de menus **Finance** : *Comptabilité*, *Trésorerie*, *Fiscalité*, *Immobilisations*, *Budgets*,
*Consolidation*. Acteurs : key user finance (`ku-finance`, `daf`), comptables (`comptable`, `chef-comptable`),
trésorier (`tresorier`), contrôle de gestion (`cdg`), direction (`direction`, signataire).

## 1. Comptabilité générale et analytique

### 1.1 Paramétrage (onglet *Paramétrage*)

![Paramétrage comptable](../img/ecrans/fin-06-parametrage.jpg)

- **Initialiser** la société : plan comptable **SCF** (classes 1 à 7), journaux (`ACH`, `VTE`, `BQ`, `OD`, `IMMO`,
  `PAIE`, `STK`…), exercice et 12 périodes. Plusieurs plans sont possibles (plan groupe via table de passage).
- **Centres de coût** et axes analytiques sans limite ; un compte peut exiger un axe (saisie refusée sinon) ; clés de
  ventilation contrôlées à 100 %.
- **Cours de change** datés (EUR, USD… ; types `SPOT`, `AVERAGE`, `CLOSING`), DZD devise de référence.
- **Schémas de comptabilisation** : pour chaque type d'événement métier (`PURCHASE_RECEIPT`, `CUSTOMER_INVOICE`,
  `GOODS_ISSUE`, `PAYROLL`, `MAINTENANCE_CONSUMPTION`…), le journal et les lignes (compte, sens, tiers, analytique).
  Aucun compte n'est écrit dans le code : changer un compte = changer le schéma. Les 36 schémas livrés sont en
  [annexe A6](../annexes/A6-schemas-comptables.md).

### 1.2 Écritures (onglet *Écritures*)

![Liste des écritures](../img/ecrans/fin-01-ecritures.jpg)

La liste réunit les écritures saisies et les écritures **automatiques** des modules (ventes, stocks, production,
caisses, paie, maintenance…), avec numéro, date, référence, libellé, montant et statut.

**Saisir une écriture manuelle** (*Nouvelle écriture*) :

1. Choisir le journal, la date, la référence, le libellé.
2. Ajouter les lignes : compte, tiers (comptes 40x / 41x), libellé, débit / crédit, centre de coût.
3. Les totaux s'affichent ; l'écriture **déséquilibrée** ne peut pas être enregistrée.
4. *Enregistrer* → statut **Brouillon** (modifiable).
5. *Valider* par **un autre comptable** (`FIN_JOURNAL_VALIDATION`) → statut **Validée**, numéro définitif sans trou
   par journal et exercice. Une pièce justificative peut être exigée par journal ou au-delà d'un seuil.

| Saisie | Écriture validée (Z de caisse) |
|---|---|
| ![Nouvelle écriture](../img/ecrans/fin-02-ecriture-nouvelle.jpg) | ![Détail](../img/ecrans/fin-03-ecriture-detail.jpg) |

**Corriger** une écriture validée : *Extourner* avec un motif → écriture inverse liée (l'originale reste intacte).
Autres fonctions : écritures récurrentes (abonnements), **lettrage** automatique, manuel ou partiel des comptes de
tiers avec seuil d'écart, échéancier.

### 1.3 États (onglet *États*)

![États](../img/ecrans/fin-04-etats.jpg)

*Balance générale*, *Grand livre*, *Bilan actif*, *Bilan passif*, *Compte de résultat* (TCR), *Balance âgée
clients*, *Flux de trésorerie* ; filtres période et compte ; export. Les balances auxiliaires et journaux sont
disponibles par l'API.

### 1.4 Clôtures (onglet *Clôtures*)

![Clôtures](../img/ecrans/fin-05-cloture.jpg)

- Les 12 périodes de l'exercice sont listées avec leur statut ; *Clôturer* une période exécute les **contrôles
  bloquants** contribués par les modules : écritures en brouillon, rapprochement bancaire à jour
  (`TRS_BANK_RECONCILED`), dotations aux amortissements passées (`ASSETS_DEPRECIATION_POSTED`), **stock = comptes
  de stock** (`INV_STOCK_EQUALS_LEDGER`), analyses des ventes rapprochées de la classe 70…
- Une période peut être fermée **par module** (ex. fermer les achats avant la comptabilité).
- La clôture annuelle solde les comptes de gestion et reporte les à-nouveaux ; le délai de clôture est mesuré
  (indicateur BI).

## 2. Trésorerie

Onglets *Paiements*, *Rapprochement*, *Prévisions*, *Comptes bancaires*.

| Comptes bancaires | Paiements |
|---|---|
| ![Comptes](../img/ecrans/tre-01-comptes.jpg) | ![Paiements](../img/ecrans/tre-02-paiements.jpg) |

### 2.1 Paiements fournisseurs (double signature)

1. **Proposer** (trésorier) : choisir le compte bancaire, la date d'échéance limite et la date d'exécution ;
   l'ERP regroupe les factures échues des fournisseurs dont le **RIB est actif et confirmé par contre-appel** →
   ordre de paiement **À signer**.
2. **Signer** : deux signataires **distincts** disposant d'un **mandat** sur ce compte, dans la limite de son
   plafond et de sa période (`TRS_PAYMENT_DOUBLE_SIGNATURE`). Le trésorier prépare mais ne signe pas
   (`SOD_TRS_1`) ; le saisisseur d'un RIB ne signe pas un ordre qui le contient (`TRS_RIB_ENTRY_SIGNATURE`).
3. **Exécuter** (trésorier) : génération du **fichier de virement**, contrôle que les RIB n'ont pas changé depuis la
   signature (`TRS_RIB_CHANGED_SINCE_SIGNATURE`), comptabilisation, statut **Exécuté**.

![Ordre de paiement signé et exécuté](../img/ecrans/tre-03-paiement-detail.jpg)

Les mandats de signature sont attribués par un key user finance qui ne peut pas s'en attribuer
(`TRS_MANDATE_SELF_GRANT`). Caisses, chèques et effets sont gérés dans le même module.

### 2.2 Rapprochement bancaire

![Rapprochement](../img/ecrans/tre-04-rapprochement.jpg)

1. Choisir le compte et le **format de relevé** (modèles CSV paramétrables), déposer le fichier.
2. Rapprochement **automatique** par règles (montant, référence, date) : *« 2 opérations importées, 1
   rapprochée »*.
3. Traiter les **exceptions** : opérations bancaires non rapprochées (ex. frais → *Comptabiliser les frais* avec un
   centre de coût) et écritures non rapprochées.
4. L'état de rapprochement affiche le solde comptable, le solde bancaire et l'écart ; **Rapproché** quand l'écart
   est nul.

### 2.3 Prévisions et encaissements

![Prévisions](../img/ecrans/tre-05-previsions.jpg)

Prévisions de trésorerie par semaine (encaissements et décaissements prévus issus des échéances clients et
fournisseurs, lignes prévisionnelles saisies, solde prévu et réalisé). Les **encaissements clients** se saisissent
depuis la facture de vente ([F06](F06-ventes-crm-pos-logistique.md)).

## 3. Fiscalité

![Fiscalité](../img/ecrans/fin-07-fiscalite.jpg)

- Table **datée** des taxes et taux : TVA 19 % / 9 % / 0 % (codes `TVA19`, `TVA9`, `TVA0`), droit de timbre sur
  les paiements en espèces, IBS, IRG (barème), TAP, retenues à la source… Ajouter ou retirer une taxe ne demande
  aucun développement ; un nouveau taux s'ajoute avec sa date d'effet.
- **Déclaration G50** : *Préparer* l'état préparatoire du mois (TVA collectée, déductible, timbre, IRG retenu…),
  puis *Liquider la TVA* (écriture de liquidation).

## 4. Immobilisations

![Registre des immobilisations](../img/ecrans/fin-08-immobilisations.jpg)

- Fiche : code, libellé, catégorie (durée et mode par défaut), valeur brute, date de mise en service, centre de
  coût, composants.
- Amortissement **linéaire** ou **dégressif**, plan calculé ; *Comptabiliser les dotations* de la période.
- Validation de la fiche et des sorties (cession, mise au rebut) par un autre utilisateur (`ASSET_VALIDATION`,
  `ASSET_DISPOSAL`, sorties validées par la direction) ; inventaire physique des immobilisations.

## 5. Budgets

![Budgets](../img/ecrans/fin-09-budget.jpg)

- Versions **initiale** et **révisées** par compte × centre de coût × période, validées par un autre utilisateur
  (`BUDGET_VALIDATION`).
- **Contrôle budgétaire** : les demandes d'achat **engagent** le budget à l'approbation, la facture le consomme ;
  un dépassement est bloqué (`BUDGET_EXCEEDED`, BLOCK par défaut, paramétrable WARN) sauf autorisation de la
  direction (`BUDGET_OVERRIDE`).
- Tableau budget / réalisé / écart / consommation par compte et centre de coût.

## 6. Consolidation

![Consolidation](../img/ecrans/fin-10-consolidation.jpg)

- **Périmètres** illimités ; méthode par société : intégration globale (intérêts minoritaires calculés),
  proportionnelle, exclue.
- Table de passage SCF → plan groupe ; **conversion** DZD → devise de présentation (classes 1 à 5 au cours de
  clôture, 6 et 7 au cours moyen), écart de conversion sur un compte paramétré.
- **Éliminations intra-groupe** par préfixes de comptes et tiers « sociétés sœurs » ; un reliquat non concordant
  au-delà du seuil est signalé (`CONSO_IC_MISMATCH`).
- Chaque exécution est conservée (jamais écrasée) et exportable en CSV (liasse).

## 7. Contrôles clés du domaine

| Code | Contrôle |
|---|---|
| `FIN_JOURNAL_VALIDATION` | l'auteur d'une écriture ne la valide pas |
| `TRS_PAYMENT_DOUBLE_SIGNATURE`, `SOD_TRS_1` | deux signataires distincts, le préparateur ne signe pas |
| `TRS_RIB_RECENT_CHANGE` | RIB modifié récemment : alerte (BLOCK paramétrable) |
| `TRS_RIB_CHANGED_SINCE_SIGNATURE` | RIB modifié après signature : exécution refusée |
| `BUDGET_EXCEEDED` | dépassement budgétaire bloqué |
| `INV_STOCK_EQUALS_LEDGER`, `TRS_BANK_RECONCILED` | contrôles bloquants de clôture |

Démonstration pas à pas : [D07 — finance et trésorerie](../demonstrations/D07-finance.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
