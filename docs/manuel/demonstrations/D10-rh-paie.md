---
title: D10 — Démonstration RH, paie et notes de frais
version: 1.0
owner: Direction des ressources humaines
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D10 — RH : congés, formation, paie et notes de frais (Hire-to-Retire)

| | |
|---|---|
| **Objectif** | démontrer les processus RH avec leurs séparations de tâches : congé demandé en libre-service et approuvé par le manager, clôture annuelle ; formation sur écart de compétences payée par un tiers ; paie calculée, validée et payée par trois personnes ; note de frais justifiée, approuvée, contrôlée et remboursée |
| **Exigences** | SCE-033, SCE-034, SCE-035 ; RH-136 et EXT-0352 (partiels) |
| **Acteurs** | `salarie` (matricule `M0001`, unité PROD), `chef-atelier` (manager de l'unité), `ku-rh`, `manager-rh`, `gest-paie`, `tresorier`, `comptable`, `ku-finance`, `cdg` |
| **Test automatisé** | `e2e/tests/phase9-hr.spec.ts` — `[SCE-033] …`, `[SCE-034] [SCE-035] …`, `[~RH-136] …`, `[~EXT-0352] …` |
| **Mode d'emploi** | [F10](../fonctionnel/F10-rh-paie-frais.md) |

## 1. Congés (SCE-033)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `salarie` | *Libre-service* : congé **annuel** d'une journée | demande **En attente**, jours réservés sur le solde |
| 2 | `chef-atelier` | approuve (manager de l'unité PROD) | **Approuvée** par `chef-atelier`, décompte mis à jour |
| 3 | `ku-rh` | clôture de l'année de congés | report du solde plafonné (idempotent) |

| Salarié | Manager | Key user RH |
|---|---|---|
| ![Salarié](../img/demo/SCE-033-01-salarie.jpg) | ![Manager](../img/demo/SCE-033-02-chef-atelier.jpg) | ![Clôture](../img/demo/SCE-033-03-ku-rh.jpg) |

## 2. Formation sur écart de compétences (SCE-034, SCE-035)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `ku-rh` | dossier `M0001` : écarts au poste `HACCP` et `DECOUPE` ; crée le besoin ; planifie la session (7 h, 15 000 DA) ; présence → **Réalisée** ; joint la feuille d'émargement ; tente le paiement | paiement refusé au planificateur (`HR_TRAINING_PAYMENT`) |
| 2 | `manager-rh` | valide le paiement | session **Payée** ; compétences du salarié mises à jour |

| | |
|---|---|
| ![Formation](../img/demo/SCE-034-01-ku-rh.jpg) | ![Paiement](../img/demo/SCE-034-02-manager-rh.jpg) |

## 3. Paie (RH-136)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `gest-paie` | ouvre la période ; élément variable `M0001` heures supplémentaires = 4 ; *Calculer* ; tente de valider (« Heures supplémentaires de fin d'année ») | campagne **Calculée**, net > 0, bulletin `M0001` ; validation refusée au calculateur (`PAY_VALIDATION`) |
| 4 | `manager-rh` | valide avec la justification de variation | **Validée** ; écritures `PAYROLL` |
| 5 | `tresorier` | paie les salaires | **Payée** ; fichier de virement, écriture `PAYROLL_PAYMENT` |
| 6 | `salarie` | *Mes bulletins* | bulletin de la période visible |

| | |
|---|---|
| ![Pré-requis](../img/demo/RH-136-01-ku-finance.jpg) | ![Centre de coût](../img/demo/RH-136-02-cdg.jpg) |
| ![Calcul](../img/demo/RH-136-03-gest-paie.jpg) | ![Validation](../img/demo/RH-136-04-manager-rh.jpg) |
| ![Paiement](../img/demo/RH-136-05-tresorier.jpg) | ![Mes bulletins](../img/demo/RH-136-06-salarie.jpg) |

## 4. Note de frais (EXT-0352)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `salarie` | note de frais (mission), ligne **Repas** « Déjeuner client » 1 800 DA ; soumet sans justificatif ; joint le ticket ; soumet ; tente d'approuver | soumission refusée sans justificatif (`EXP_RECEIPT_REQUIRED`) ; **Soumise** ; auto-approbation refusée (`EXP_APPROVAL`) |
| 4 | `chef-atelier` | approuve | **Approuvée** |
| 5 | `comptable` | contrôle | **Contrôlée**, écriture `EXPENSE_REPORT` (467 du salarié) |
| 6 | `tresorier` | rembourse | **Remboursée**, écriture `EXPENSE_PAYMENT` |

| | | |
|---|---|---|
| ![Pré-requis](../img/demo/EXT-0352-01-ku-finance.jpg) | ![Centre de coût](../img/demo/EXT-0352-02-cdg.jpg) | ![Salarié](../img/demo/EXT-0352-03-salarie.jpg) |
| ![Manager](../img/demo/EXT-0352-04-chef-atelier.jpg) | ![Comptable](../img/demo/EXT-0352-05-comptable.jpg) | ![Trésorier](../img/demo/EXT-0352-06-tresorier.jpg) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
