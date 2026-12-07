---
title: F06 — Ventes, CRM, points de vente, logistique et portail client
version: 1.0
owner: Direction commerciale
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F06 — Ventes, CRM, points de vente, logistique et portail client (Order-to-Cash)

Groupe **Commerce** : *Ventes* (onglets *Commandes*, *Factures*, *Recouvrement*, *Tarifs*), *CRM*, *Point de
vente*, *Logistique*, *Portail client*. Acteurs : commercial / caissier (`commercial`), direction commerciale
(`ku-commercial`), crédit (`daf`), entrepôt (`magasinier`, `chef-entrepot`), comptable (`comptable`), trésorier
(`tresorier`), client (`client-gros`).

## 1. Processus

```mermaid
flowchart LR
  T[Tarifs datés<br/>remises, promotions] --> C[Commande<br/>commercial]
  C -->|remise > barème| R[Remise à valider<br/>direction commerciale]
  C -->|encours dépassé| K[Bloquée crédit<br/>DAF]
  C --> CF[Confirmée<br/>allocation FEFO]
  R --> CF
  K --> CF
  CF --> P[Préparation WMS<br/>scan + contrôle] --> E[Expédition<br/>BL]
  E --> TR[Tournée<br/>véhicule frigo] --> POD[BL émargé<br/>preuve de livraison]
  POD --> F[Facture<br/>comptable] --> AV[Avoir<br/>validé par un tiers]
  F --> ENC[Encaissement + lettrage<br/>trésorier]
```

## 2. Tarifs, remises et promotions (PCI 0)

![Tarifs](../img/ecrans/ven-07-tarifs.jpg)

- **Tarifs** datés : tarif général, par **groupe de prix**, par **client** ; prix par article et unité de prix
  (kg ou pièce). Un tarif est préparé puis **activé par un autre utilisateur** (`O2C_PRICELIST_APPROVAL`).
- Le prix d'une ligne de commande est **toujours** celui du tarif en vigueur ; un prix saisi différent est refusé
  (`O2C_PCI_0_PRICE_OVERRIDE`).
- **Barème de remises** par groupe de prix et / ou article (ex. 5 % tous, 8 % grossistes) ; **promotions** datées
  (ex. `PROMO-PP` −10 %) qui s'ajoutent à la remise.

## 3. Commandes

![Commandes clients](../img/ecrans/ven-01-commandes.jpg)

1. *Nouvelle commande* : client, référence client, centre de coût, lignes (article, pièces, poids, remise %). Le
   prix vient du tarif.
2. *Enregistrer* → **Brouillon** ; *Soumettre* :
   - **remise au-delà du barème** → **Remise à valider** ; seule la direction commerciale valide, avec motif, et
     jamais l'auteur (`O2C_DISCOUNT_APPROVAL`) — le commercial reçoit *« Accès refusé : permission
     sales:discount:validate requise »* ;
   - **encours** (solde client + commandes confirmées non facturées + commande) au-delà du plafond, ou échus
     au-delà de la tolérance → **Bloquée crédit** ; seul le crédit (DAF) débloque avec motif (`O2C_CREDIT_RELEASE`) ;
   - sinon → **Confirmée**.
3. À la confirmation, le système **alloue** le stock en FEFO (lots disponibles uniquement) ; le reste est un
   **reliquat** (*Allouer les reliquats* plus tard).

| Nouvelle commande | Commande confirmée (allocation, BL, factures) |
|---|---|
| ![Nouvelle commande](../img/ecrans/ven-02-commande-nouvelle.jpg) | ![Commande](../img/ecrans/ven-03-commande-detail.jpg) |

## 4. Livraison et tournées (PCI 4)

- La préparation et l'expédition se font dans le WMS ([F05 §7](F05-stocks-entrepot.md#7-entrepôt-wms)) ; le **bon
  de livraison** (BL) naît de l'expédition.
- **Logistique → Tournées** : choisir le véhicule (ex. `FRIGO-01`) et le chauffeur, cocher les BL à livrer,
  *Planifier la tournée* (ordre de passage) → **Planifiée** → *Départ* → **En cours**.
- Pendant la tournée : **relevés de température** du véhicule frigorifique ; un relevé hors plage alerte la qualité
  et bloque la clôture tant qu'elle n'a pas été acquittée (`LOG_TEMPERATURE_EXCURSION`).
- À chaque arrêt, la **preuve de livraison** : nom du signataire et scan du BL émargé (GED) → BL **Livré**.
- Retour : kilométrage, *Retour et clôture* → **Clôturée**, coût de transport calculé.

| Tournées | Tournée clôturée (arrêts, températures, coût) |
|---|---|
| ![Tournées](../img/ecrans/log-01-tournees.jpg) | ![Tournée](../img/ecrans/log-02-tournee-detail.jpg) |

## 5. Facturation, avoirs (PCI 5 et 6)

![Factures clients](../img/ecrans/ven-04-factures.jpg)

- *Facturer* depuis la commande : **refusé sans BL émargé** (*« PCI 4 : BL émargé (preuve de livraison)
  obligatoire »*, `O2C_PCI_4_POD_REQUIRED`). La facture reprend **uniquement** les lignes des BL émargés (quantités
  et poids livrés, prix et remise de la commande) : commande ↔ BL ↔ facture concordent par construction.
- RC et NIF du client obligatoires (`O2C_PCI_5_CUSTOMER_ID`) ; TVA datée ; échéance selon les conditions du
  client ; écriture `CUSTOMER_INVOICE` (client TTC, ventes HT par catégorie, TVA collectée, timbre).
- **Avoir** : quantités à créditer (limitées au facturé restant), motif → **Brouillon** ; validé par un **autre**
  utilisateur que l'auteur (`O2C_CREDITNOTE`), jamais par le recouvrement (`SOD_O2C_6`).

![Facture, avoir validé et encaissement](../img/ecrans/ven-05-facture-detail.jpg)

## 6. Recouvrement et encaissements (PCI 7)

![Recouvrement](../img/ecrans/ven-06-recouvrement.jpg)

- **Balance âgée** par tranches (non échu, 1-30, 31-60, 61-90, plus de 90 jours de retard) ; **relances** préventive puis curatives
  par niveaux paramétrés (*Lancer les relances*), chacune envoyée une seule fois.
- **Encaissement** (trésorier, depuis la facture) : montant, mode (virement, chèque, espèces), compte de trésorerie,
  référence ; il solde les factures dans l'ordre des échéances et **lettre** facture, avoirs et règlement quand le
  solde est nul → facture **Réglée**. La facturation et l'encaissement sont séparés (`SOD_O2C_5`).

## 7. CRM

![Pipeline commercial](../img/ecrans/crm-01-opportunites.jpg)

- Pipeline par étapes **Piste → Qualifiée → Proposition → Négociation → Gagnée / Perdue** avec montant et
  **probabilité** par étape (paramètre) ; montant pondéré par colonne.
- Passer en *Qualifiée* exige une note de qualification ; activités planifiées (visites, appels) et réalisées.
- **Conversion** d'une opportunité gagnée : RC, NIF, code → création du client en **brouillon** (gouvernance des
  tiers, validation par le propriétaire de la donnée avant toute commande).

## 8. Points de vente (magasins)

| Caisses et sessions | Session validée (Z) |
|---|---|
| ![Caisses](../img/ecrans/pos-01-caisses.jpg) | ![Session](../img/ecrans/pos-02-session.jpg) |

1. *Ouvrir* une caisse (fond de caisse) ou reprendre la session ouverte.
2. Vente : article, pièces, **poids pesé** ; prix du tarif du client comptoir ; *Encaisser* (ex. 1 × 6 500 DA + TVA
   19 % = 7 735,00 DA). La sortie de stock est FEFO sur l'emplacement du magasin ; les tickets sont idempotents
   (terminaux hors ligne).
3. Clôture : saisir le **montant compté** → **Comptée** (écart calculé).
4. **Z de caisse** validé par le responsable magasin, autre que le caissier (`POS_SESSION_CLOSE`), avec
   justification si l'écart dépasse le seuil (`POS_CASH_VARIANCE`) → **Validée (Z)** ; écritures de ventes, coût des
   marchandises et écart de caisse.

## 9. Portail client

![Portail client](../img/ecrans/ven-08-portail-client.jpg)

Le client (compte externe relié à sa fiche) voit son **catalogue à ses prix**, commande (référence, pièces) — la
commande suit les mêmes contrôles (prix du tarif, encours) — et consulte **ses** commandes, factures et relevé.

## 10. Contrôles du cycle O2C

| PCI | Contrôle | Code |
|---|---|---|
| 0 | prix du tarif, tarif activé par un tiers, remise hors barème validée | `O2C_PCI_0_PRICE_OVERRIDE`, `O2C_PRICELIST_APPROVAL`, `O2C_DISCOUNT_APPROVAL` |
| 1 | encours et échus | `O2C_CREDIT_RELEASE`, `SOD_O2C_1` |
| 2 | allocation FEFO par le système | — |
| 4 | facture seulement sur BL émargé | `O2C_PCI_4_POD_REQUIRED` |
| 5 | identifiants fiscaux du client | `O2C_PCI_5_CUSTOMER_ID` |
| 6 | avoir validé par un tiers | `O2C_CREDITNOTE`, `SOD_O2C_6` |
| 7 | encaissement séparé de la facturation, lettrage | `SOD_O2C_5` |

Démonstrations : [D02 — ventes](../demonstrations/D02-ventes.md) et
[D12 — scénarios complémentaires](../demonstrations/D12-scenarios-complementaires.md) (CRM, caisse, portail).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
