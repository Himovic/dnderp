---
title: F04 — Achats, import / transit et portail fournisseur
version: 1.0
owner: Direction des achats
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F04 — Achats, import / transit et portail fournisseur (Procure-to-Pay)

Menus **Approvisionnement & stocks → Achats** (onglets *Demandes d'achat*, *Commandes*, *Factures fournisseurs*,
*Alertes*), **Import & transit** et **Portail fournisseur**. Acteurs : demandeurs (`planificateur`, tout service),
valideurs N+1 / DFC / DG, acheteur (`acheteur`), magasinier (`magasinier`), comptable (`comptable`), key user
finance (`ku-finance`), fournisseur (`fournisseur-emb`).

## 1. Vue d'ensemble du processus

```mermaid
flowchart LR
  DA[Demande d'achat<br/>demandeur] -->|circuit à seuils<br/>+ engagement budget| AP[DA approuvée]
  AP -->|< seuil| BC[Bon de commande<br/>acheteur]
  AP -->|≥ seuil PCI 2| CO[Consultation<br/>≥ 3 devis] --> CMP[Comparatif<br/>décision motivée] --> BC
  BC --> BR[Réception<br/>magasinier, double unité, lot]
  BR --> FA[Facture fournisseur<br/>comptable, rapprochement 3 voies]
  FA -->|écart > tolérance| EX[Acceptation motivée<br/>autre utilisateur]
  FA --> BAP[Bon à payer<br/>key user finance] --> PAY[Paiement<br/>trésorerie, double signature]
```

## 2. Demandes d'achat (DA)

![Demandes d'achat](../img/ecrans/ach-01-demandes.jpg)

1. *Nouvelle demande d'achat* : centre de coût, date de besoin, libellé, **justification du besoin**, lignes
   (article, spécifications, pièces / colis, poids réel, prix estimé), pièces jointes.
2. *Enregistrer* → **Brouillon** ; *Soumettre* → **En approbation**.
3. Le **circuit d'approbation** est calculé selon le montant (paramètre de workflow : responsable N+1, puis DFC,
   puis DG au-delà des seuils) ; chaque valideur traite la DA depuis **À valider**. Le demandeur ne peut pas
   approuver sa propre demande (`SOD_P2P_0`).
4. À l'approbation, le montant est **engagé** sur le budget du centre de coût (`BUDGET_EXCEEDED` si dépassement).

| Nouvelle DA | DA approuvée et son circuit |
|---|---|
| ![Nouvelle DA](../img/ecrans/ach-02-demande-nouvelle.jpg) | ![DA détail](../img/ecrans/ach-03-demande-detail.jpg) |

## 3. Consultation et choix du fournisseur (PCI 2)

- Au-delà du seuil de la tranche (ex. 100 000 DA), le bon de commande direct est refusé : *« PCI 2 : 3 devis
  minimum »* (`PCI_P2P_2_MIN_QUOTES`).
- *Consultation* depuis la DA : saisir chaque offre (fournisseur, prix par ligne) et cocher la **déclaration
  d'absence de conflit d'intérêts**.
- Le **comparatif** classe les offres (moins-disant en tête) ; l'acheteur sélectionne l'offre et saisit le **motif
  de décision** → consultation **AWARDED** ; la commande au fournisseur retenu est alors possible.
- Contrats et conditions (prix datés, remises, validité) alimentent les prix ; l'historique des prix et
  l'évaluation des fournisseurs (délais, qualité, conformité) sont tenus automatiquement.

## 4. Bons de commande (BC)

![Commandes](../img/ecrans/ach-04-commandes.jpg)

- Un BC est **toujours adossé à une DA approuvée** (invariant non désactivable) et ne peut pas la dépasser
  (`PCI_P2P_3_PO_EXCEEDS_REQUISITION`).
- Créé depuis la DA (fournisseur) → **Émise** ; la confirmation du fournisseur (portail) est tracée.
- Pour les articles à poids variable, le prix porte sur le **poids réel**.

![Bon de commande](../img/ecrans/ach-05-commande-detail.jpg)

## 5. Réceptions

Sur le BC, le magasinier saisit pour chaque ligne les **pièces**, le **poids réel**, le **lot** (et sa péremption
pour un article à durée de vie), le numéro de **BL** fournisseur, puis *Réceptionner* :

- réception partielle → statut **Reçue partiellement**, le **reliquat** reste ouvert ; le solde → **Reçue** ;
- les marchandises sous contrôle qualité entrent en **quarantaine** ; une réception en retard sur la date prévue est
  signalée (`PCI_P2P_4_LATE_RECEIPT`, alerte) ;
- la réception crée le stock (lots, emplacements) et l'écriture `PURCHASE_RECEIPT` (stock / 408) dans la même
  transaction ;
- l'acheteur ne peut pas réceptionner (`SOD_P2P_2`).

## 6. Factures fournisseurs et bon à payer (PCI 5)

![Factures fournisseurs](../img/ecrans/ach-06-factures.jpg)

1. Le comptable saisit la facture depuis le BC (quantités, prix facturés, numéro de facture).
2. **Rapprochement BC ↔ BR ↔ facture** : écart de prix ou de quantité au-delà de la tolérance (1 % par défaut,
   `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED`), quantité facturée non reçue (`PCI_P2P_5_QTY_NOT_RECEIVED`) → statut
   **Écart** avec le détail ligne par ligne.
3. Le **bon à payer** est refusé tant que l'écart n'est pas traité : *« PCI 5 »*. Deux voies : **acceptation
   motivée** par un autre utilisateur (key user finance), ou avoir fournisseur qui ramène la facture dans la
   tolérance.
4. *Bon à payer* (`SOD_P2P_5` : jamais le saisisseur) → **Approuvée** ; écriture `SUPPLIER_INVOICE_MATCHED` (solde
   du 408, TVA déductible, dette fournisseur, écart de prix sur le compte paramétré) ; la facture devient payable
   par la trésorerie ([F03](F03-finance.md#21-paiements-fournisseurs-double-signature)).

## 7. Alertes

![Alertes achats](../img/ecrans/ach-08-alertes.jpg)

Échéances de contrats, retards de livraison, réceptions non saisies, factures en écart ; **réceptions en quarantaine
qualité** avec décision (acceptation ou refus motivé : un refus contre-passe la réception au coût d'origine).

## 8. Import et transit

![Dossiers d'importation](../img/ecrans/imp-01-dossiers-import.jpg)

- **Dossier d'importation** adossé à un BC : incoterm (CFR, FOB, CIF…), devise et cours, montant, mode de paiement
  (crédit documentaire, remise documentaire, transfert libre), **domiciliation bancaire**.
- Expéditions et documents (connaissement, facture, certificats sanitaire et halal…) ; les documents obligatoires
  (paramètre) sont contrôlés avant dédouanement (`IMP_DOCUMENTS_MISSING`).
- Dédouanement : déclaration, droits, TVA import (déductible, `IMPORT_VAT`), frais de transit.
- **Clôture** : chaque frais est réparti sur les lignes reçues par valeur, poids ou quantité et incorporé au stock
  (`LANDED_COST`) ; le **coût de revient import** recalcule le coût moyen des articles.

## 9. Portail fournisseur

![Portail fournisseur](../img/ecrans/ach-09-portail-fournisseur.jpg)

Le fournisseur se connecte avec un compte **externe** relié explicitement à sa fiche tiers (accordé et révoqué par
les achats) : il voit **ses** commandes (*Confirmer*), dépose ses factures (GED) et suit **ses** factures et
paiements (statut, échéance). Il n'a aucun droit sur les écrans internes ; un document d'un autre tiers répond
« introuvable ».

## 10. Contrôles internes du cycle P2P

| PCI | Contrôle | Code |
|---|---|---|
| 0 | le demandeur n'approuve pas sa DA | `SOD_P2P_0` |
| 1 | circuit d'approbation à seuils, budget engagé | workflow, `BUDGET_EXCEEDED` |
| 2 | nombre minimal de devis par tranche, absence de conflit d'intérêts | `PCI_P2P_2_MIN_QUOTES` |
| 3 | BC adossé à une DA approuvée, sans dépassement | `PCI_P2P_3_PO_EXCEEDS_REQUISITION` |
| 4 | réception par le magasin (pas l'acheteur), délai de saisie | `SOD_P2P_2`, `PCI_P2P_4_LATE_RECEIPT` |
| 5 | rapprochement 3 voies, bon à payer par un autre utilisateur | `PCI_P2P_5_*`, `SOD_P2P_5` |

Démonstration pas à pas : [D01 — achats](../demonstrations/D01-achats.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
