---
title: D01 — Démonstration Achats (Procure-to-Pay)
version: 1.0
owner: Direction des achats
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D01 — Achats : de la demande d'achat à la facture approuvée

| | |
|---|---|
| **Objectif** | dérouler le cycle P2P complet avec ses contrôles bloquants : approbation, réception partielle, écart de prix, bon à payer sur exception motivée, visibilité fournisseur |
| **Exigences** | D01, SCE-001, SCE-003, SCE-004 ; consultation : SCE-002 |
| **Acteurs** | `ku-finance`, `cdg`, `planificateur`, `acheteur`, `magasinier`, `comptable`, `fournisseur-emb` |
| **Test automatisé** | `e2e/tests/phase3-purchasing.spec.ts` — `[D01] … requisition, approval, order, partial receipts, invoice exception and BAP` et `[SCE-002] consultation with three quotes…` |
| **Mode d'emploi** | [F04](../fonctionnel/F04-achats-import.md) |

Chaque capture provient de l'exécution réelle du test (pile docker compose, données de démonstration), dans l'ordre
des étapes ; le nom du fichier indique le scénario, l'étape et l'utilisateur connecté.

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1 | `ku-finance` | initialise le plan comptable et l'exercice (*Comptabilité → Paramétrage*) | exercice ouvert (pré-requis des écritures) |
| 2 | `cdg` | crée le centre de coût `ADM` | axe analytique disponible |
| 3 | `planificateur` | demande d'achat `CRT-5KG` « Cartons 5 kg pour la découpe », 500 × 40 DA, *Soumettre* | DA **En approbation** ; budget contrôlé |
| 4 | `cdg` | approuve depuis *À valider* | *« Document approuvé »* ; le demandeur ne peut pas approuver sa propre DA |
| 5 | `acheteur` | crée la commande vers `F-EMB-001` depuis la DA, *Émettre* | commande **Émise** ; prix du contrat / de l'offre |
| 6 | `magasinier` | réception partielle 300 (lot `LOT-CRT-1`, BL `BL-0001`) puis 200 (`LOT-CRT-2`) | commande **Partiellement reçue** puis **Reçue** ; stock créé |
| 7 | `comptable` | saisit la facture fournisseur à 40,80 DA | rapprochement à trois voies : **Écart** (2 % sur le prix) |
| 8 | `ku-finance` | *Bon à payer* : **refusé** (*« PCI 5 »*) ; accepte l'exception avec le motif « Hausse du prix du carton notifiée par le fournisseur » ; BAP | facture **Approuvée**, écriture `JE-ACH-…` |
| 9 | `fournisseur-emb` | se connecte au portail fournisseur | voit **sa** commande et sa facture *APPROVED_UNPAID* |

## Captures

### Étapes 1 et 2 — pré-requis finance
![Exercice initialisé](../img/demo/D01-01-ku-finance.jpg)

![Centre de coût ADM](../img/demo/D01-02-cdg.jpg)

### Étape 3 — demande d'achat soumise
![DA en approbation](../img/demo/D01-03-planificateur.jpg)

### Étape 4 — approbation par le contrôle de gestion
![DA approuvée](../img/demo/D01-04-cdg.jpg)

### Étape 5 — commande émise
![Commande émise](../img/demo/D01-05-acheteur.jpg)

### Étape 6 — réceptions partielles
![Commande reçue](../img/demo/D01-06-magasinier.jpg)

### Étape 7 — facture en écart
![Facture en écart de prix](../img/demo/D01-07-comptable.jpg)

### Étape 8 — bon à payer sur exception motivée
![Facture approuvée](../img/demo/D01-08-ku-finance.jpg)

### Étape 9 — portail fournisseur
![Portail fournisseur](../img/demo/D01-09-fournisseur-emb.jpg)

## Variante SCE-002 — consultation à trois offres

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `planificateur` | DA de 3 000 × 40 DA = 120 000 DA (au-delà du seuil de mise en concurrence) | DA **En approbation** |
| 4 | `cdg` | approuve la DA | DA approuvée |
| 5 | `acheteur` | tente une commande directe vers `F-EMB-001` | **refusée** (*« PCI 2 »*) : trois offres obligatoires |
| 5 | `acheteur` | ouvre la consultation (**OPEN**) ; saisit les offres `F-EMB-001` 39, `F-TRANS-001` 38,5, `E-ALI-001` 41 avec la déclaration d'absence de conflit d'intérêts ; le comparatif classe le moins-disant en tête (115 500 DA) ; attribue avec le motif « Moins-disant, qualité conforme à la fiche technique » | consultation **AWARDED** ; commande vers `F-TRANS-001` **Émise** |

| | |
|---|---|
| ![SCE-002 étape 1](../img/demo/SCE-002-01-ku-finance.jpg) | ![SCE-002 étape 2](../img/demo/SCE-002-02-cdg.jpg) |
| ![SCE-002 étape 3](../img/demo/SCE-002-03-planificateur.jpg) | ![SCE-002 étape 4](../img/demo/SCE-002-04-cdg.jpg) |

![Consultation attribuée](../img/demo/SCE-002-05-acheteur.jpg)

## Points de contrôle démontrés

- séparation demandeur / approbateur, acheteur / réceptionnaire / comptable / approbateur du BAP ;
- mise en concurrence obligatoire au-delà du seuil (PCI 2) ;
- rapprochement commande ↔ réception ↔ facture à tolérance paramétrée (PCI 5), exception **motivée et tracée** ;
- portail fournisseur filtré sur le tiers lié au compte.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
