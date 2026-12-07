---
title: D07 — Démonstration Finance et trésorerie
version: 1.0
owner: Direction financière
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D07 — Finance : écriture validée, paiement à double signature, relevé bancaire, rapprochement, balance

| | |
|---|---|
| **Objectif** | démontrer la chaîne comptable et de trésorerie : écriture saisie puis validée par un autre utilisateur, ordre de paiement préparé par la trésorerie et signé par deux personnes habilitées distinctes, fichier bancaire, import du relevé, rapprochement automatique et frais bancaires, balance |
| **Exigences** | D07, SCE-008 (TRS-018 partiel) |
| **Acteurs** | `ku-finance`, `cdg`, `comptable`, `chef-comptable`, `tresorier`, `direction`, `daf` |
| **Test automatisé** | `e2e/tests/phase2-finance.spec.ts` — `[D07] [SCE-008] … invoice, double-signed payment, statement import, reconciliation and reporting` |
| **Mode d'emploi** | [F03](../fonctionnel/F03-finance.md) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1 | `ku-finance` | *Comptabilité → Paramétrage* : initialise le plan SCF et l'exercice de l'année | exercice et périodes ouverts |
| 2 | `cdg` | crée le centre de coût `ADM` « Administration » | axe analytique disponible |
| 3 | `comptable` | écriture au journal des achats, référence `FA-E2E-…` « Facture Emballages Sahel — films sous vide » : 613 (HT, `ADM`) / 4456 (TVA) / 401 `F-EMB-001` (TTC) ; tente de la valider | totaux équilibrés ; **Brouillon** — validation refusée à l'auteur (`FIN_JOURNAL_VALIDATION`) |
| 4 | `chef-comptable` | valide l'écriture | **Validée** (immuable, numérotée) |
| 5 | `tresorier` | *Trésorerie → Paiements* : proposition de paiement sur la banque `BNA-CORSO` → ordre **À signer** (lignes Emballages Sahel, référence) ; tente de signer | signature refusée au préparateur |
| 5 | `direction` | première signature ; tente la seconde | **1re signature** ; *« Double signature refusée »* |
| 6 | `daf` | seconde signature | ordre **Approuvé** |
| 7 | `tresorier` | exécute l'ordre et télécharge le fichier de virement ; importe le relevé (virement + commission de 1 500 DA) ; comptabilise les frais sur `ADM` | **Exécuté** ; *« 2 opérations importées, 1 rapprochées »* ; relevé **Rapproché** |
| 8 | `chef-comptable` | *Rapports → Balance* | comptes 613, 627 (frais bancaires) et 512 (banque) mouvementés |

## Captures

### Étapes 1 et 2 — paramétrage
| | |
|---|---|
| ![Exercice](../img/demo/D07-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D07-02-cdg.jpg) |

### Étape 3 — écriture en brouillon
![Écriture saisie](../img/demo/D07-03-comptable.jpg)

### Étape 4 — validation par le chef comptable
![Écriture validée](../img/demo/D07-04-chef-comptable.jpg)

### Étape 5 — première signature, double signature refusée
![Première signature](../img/demo/D07-05-direction.jpg)

### Étape 6 — seconde signature
![Ordre approuvé](../img/demo/D07-06-daf.jpg)

### Étape 7 — exécution, relevé et rapprochement
![Rapprochement](../img/demo/D07-07-tresorier.jpg)

### Étape 8 — balance
![Balance](../img/demo/D07-08-chef-comptable.jpg)

## Points de contrôle démontrés

- saisie / validation séparées ; écriture validée immuable (correction par contrepassation) ;
- paiement : préparateur sans droit de signature, **deux signataires distincts** au-delà du seuil ;
- rapprochement automatique par référence et montant, frais comptabilisés avec centre de coût ;
- états produits directement depuis les écritures validées.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
