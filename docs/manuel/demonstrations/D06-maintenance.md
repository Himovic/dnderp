---
title: D06 — Démonstration Maintenance (GMAO)
version: 1.0
owner: Direction technique
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D06 — Maintenance : préventif sur compteur, pièce sortie par le magasin, permis, recette, clôture, coûts

| | |
|---|---|
| **Objectif** | dérouler un OT préventif déclenché par un compteur avec les contrôles GMAO : pièce réservée puis sortie par le magasin seulement, permis de travail, compte rendu complet et valorisation figée, recette par la production, clôture par un tiers ; correctif sur panne (SCE-031) |
| **Exigences** | D06, SCE-030, SCE-032 ; SCE-031 |
| **Acteurs** | `ku-finance`, `cdg`, `ku-stocks`, `technicien`, `resp-maintenance`, `magasinier`, `chef-atelier`, `ku-maintenance` |
| **Test automatisé** | `e2e/tests/phase8-maintenance.spec.ts` — `[D06] … counter-based preventive work order, part reserved and issued by the store, permit, acceptance, closing and costs` et `[SCE-031] …` |
| **Mode d'emploi** | [F09](../fonctionnel/F09-maintenance.md) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1–3 | `ku-finance`, `cdg`, `ku-stocks` | pré-requis finance ; import de la pièce de rechange `PDR-LAME` | pièce en stock |
| 4 | `technicien` | relevé du compteur horaire de `SCIE-01` : + 600 h | le seuil du plan « Révision moteur toutes les 500 h » est atteint : OT préventif généré |
| 5 | `resp-maintenance` | ouvre l'OT (**Créé**) ; prévoit 1 × `PDR-LAME` (réservée en FEFO), affecte `technicien` → **Planifié** ; valide le permis de travail `PT-…` (consignation) | permis tracé sur l'OT |
| 6 | `technicien` | démarre (**En cours**) ; tente de sortir la pièce | sortie refusée : seul le magasin sort les pièces |
| 7 | `magasinier` | sort 1 `PDR-LAME` | pièce sortie, valorisée **4 500,00** DA ; écriture `MAINTENANCE_CONSUMPTION` |
| 8 | `technicien` | 3,5 h ; compte rendu « Roulements contrôlés, poulies réalignées, lame remplacée, essais conformes » ; *Soumettre* | **Soumis** ; valorisation figée **8 700,00** DA (main-d'œuvre + pièce) |
| 9 | `chef-atelier` | recette : essai à vide et en charge conformes, « Essais à vide puis en charge conformes, consignation levée » | **Réceptionné** |
| 10 | `ku-maintenance` | clôture | **Clôturé** |
| 11 | `cdg` | tableau de bord maintenance | coûts de `SCIE-01` (heures, main-d'œuvre, pièces) |

## Captures

| Étape 1 | Étape 2 | Étape 3 |
|---|---|---|
| ![Pré-requis](../img/demo/D06-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D06-02-cdg.jpg) | ![Pièce importée](../img/demo/D06-03-ku-stocks.jpg) |

### Étape 4 — relevé du compteur
![Compteur](../img/demo/D06-04-technicien.jpg)

### Étape 5 — OT planifié avec permis
![OT planifié](../img/demo/D06-05-resp-maintenance.jpg)

### Étape 6 — démarrage, sortie de pièce refusée au technicien
![OT en cours](../img/demo/D06-06-technicien.jpg)

### Étape 7 — sortie par le magasin
![Pièce sortie](../img/demo/D06-07-magasinier.jpg)

### Étape 8 — compte rendu et valorisation
![OT soumis](../img/demo/D06-08-technicien.jpg)

### Étape 9 — recette par la production
![OT réceptionné](../img/demo/D06-09-chef-atelier.jpg)

### Étape 10 — clôture
![OT clôturé](../img/demo/D06-10-ku-maintenance.jpg)

### Étape 11 — coûts
![Coûts de maintenance](../img/demo/D06-11-cdg.jpg)

## Variante SCE-031 — correctif sur panne

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `chef-atelier` | DI sur `COMP-CF02 — Compresseur chambre froide 2`, criticité **Arrêt production**, « Compresseur à l'arrêt, alarme haute pression » | DI créée, temps d'arrêt démarré |
| 2 | `resp-maintenance` | transforme la DI en OT (**Créé**) ; diagnostic « Pressostat haute pression défectueux, condenseur encrassé » ; affecte `technicien` | **Planifié** |
| 3 | `technicien` | 2 h, compte rendu « Pressostat remplacé, condenseur nettoyé, redémarrage et pressions nominales » | **Soumis** |
| 4 | `chef-atelier` | recette | **Réceptionné**, fin du temps d'arrêt |
| 5 | `resp-maintenance` | tableau de bord | MTTR, disponibilité, arrêts mis à jour |

| | |
|---|---|
| ![DI](../img/demo/SCE-031-01-chef-atelier.jpg) | ![Diagnostic](../img/demo/SCE-031-02-resp-maintenance.jpg) |
| ![Réparation](../img/demo/SCE-031-03-technicien.jpg) | ![Recette](../img/demo/SCE-031-04-chef-atelier.jpg) |

![Indicateurs maintenance](../img/demo/SCE-031-05-resp-maintenance.jpg)

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
