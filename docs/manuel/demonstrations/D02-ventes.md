---
title: D02 — Démonstration Ventes (Order-to-Cash)
version: 1.0
owner: Direction commerciale
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D02 — Ventes : de la commande à l'encaissement lettré

| | |
|---|---|
| **Objectif** | commande avec remise hors barème validée par la direction commerciale, préparation FEFO par scan, contrôle à l'aveugle, tournée frigorifique avec preuve de livraison, facture, avoir validé par un tiers, encaissement lettré |
| **Exigences** | D02, SCE-005, SCE-006, SCE-009, SCE-011 |
| **Acteurs** | `ku-finance`, `cdg`, `ku-stocks`, `commercial`, `ku-commercial`, `magasinier`, `chef-entrepot`, `comptable`, `daf`, `tresorier` |
| **Test automatisé** | `e2e/tests/phase5-sales.spec.ts` — `[D02] … order with discount approval, FEFO preparation, trip with proof of delivery, invoice, credit note and lettered receipt` |
| **Mode d'emploi** | [F06](../fonctionnel/F06-ventes-crm-pos-logistique.md), [F05 §7](../fonctionnel/F05-stocks-entrepot.md#7-entrepôt-wms) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | exercice initialisé, centre de coût `ADM` | pré-requis comptables |
| 3 | `ku-stocks` | import du stock d'ouverture de `FF-BOV` (faux-filet sous vide) | lot disponible en chambre froide |
| 4 | `commercial` | commande `C-GROS-001`, référence `BC-…`, 2 × `FF-BOV`, remise 10 % ; *Soumettre* ; tente d'approuver lui-même (« Volume annuel négocié ») | **Remise à valider** ; auto-approbation refusée (*« permission sales:discount:validate requise »*) |
| 5 | `ku-commercial` | approuve la remise, motif « Client stratégique, volume annuel » | commande **Confirmée**, stock alloué en FEFO |
| 6 | `magasinier` | préparation par scan : emplacement, lot, 2 pièces, 10,2 kg | liste de préparation **Préparée** |
| 7 | `chef-entrepot` | contrôle à l'aveugle (lot, 2 pièces, 10,2 kg) → **Contrôlée** ; expédie (centre de coût `ADM`) → **Expédiée** ; planifie la tournée `FRIGO-01`, départ, relevé de température 2,5 °C | BL créé ; tournée **En cours** |
| 8 | `comptable` | tente de facturer | **refusé** : *« PCI 4 : BL émargé (preuve de livraison) obligatoire »* |
| 9 | `magasinier` (livreur) | à l'arrêt « Grossiste » : signataire « M. Benali (réception) » et scan du BL émargé | arrêt **Livré** |
| 10 | `chef-entrepot` | retour : 64 km, *Retour et clôture* | tournée **Clôturée**, coût de transport calculé |
| 11 | `comptable` | facture la commande ; crée un avoir d'1 unité, motif « Un colis refusé : rupture du sous-vide » ; tente de le valider | facture **Comptabilisée** ; validation de son propre avoir refusée |
| 12 | `daf` | valide l'avoir | avoir **Validé** |
| 13 | `tresorier` | encaissement par virement `VIR-…` | lettrage facture / avoir / règlement ; facture **Réglée** |

## Captures

### Étapes 1 à 3 — pré-requis
| | | |
|---|---|---|
| ![Exercice](../img/demo/D02-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D02-02-cdg.jpg) | ![Stock d'ouverture](../img/demo/D02-03-ku-stocks.jpg) |

### Étape 4 — commande en remise à valider
![Commande en remise à valider](../img/demo/D02-04-commercial.jpg)

### Étape 5 — remise approuvée par la direction commerciale
![Commande confirmée](../img/demo/D02-05-ku-commercial.jpg)

### Étape 6 — préparation par scan
![Préparation](../img/demo/D02-06-magasinier.jpg)

### Étape 7 — contrôle, expédition et tournée
![Tournée en cours](../img/demo/D02-07-chef-entrepot.jpg)

### Étape 8 — facturation refusée sans preuve de livraison
![Refus PCI 4](../img/demo/D02-08-comptable.jpg)

### Étape 9 — preuve de livraison
![BL émargé](../img/demo/D02-09-magasinier.jpg)

### Étape 10 — clôture de la tournée
![Tournée clôturée](../img/demo/D02-10-chef-entrepot.jpg)

### Étape 11 — facture et avoir
![Facture et avoir](../img/demo/D02-11-comptable.jpg)

### Étape 12 — avoir validé par un tiers
![Avoir validé](../img/demo/D02-12-daf.jpg)

### Étape 13 — encaissement et lettrage
![Facture réglée](../img/demo/D02-13-tresorier.jpg)

## Points de contrôle démontrés

- prix du tarif imposé, remise hors barème validée par un rôle habilité distinct (PCI 0) ;
- allocation FEFO par le système, préparation par scan, contrôle à l'aveugle (quantités masquées) ;
- facture **seulement** sur BL émargé (PCI 4), lignes issues des BL ;
- avoir validé par un autre utilisateur (PCI 6) ; encaissement par la trésorerie, distincte de la facturation (PCI 7).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
