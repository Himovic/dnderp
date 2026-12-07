---
title: F10 — Ressources humaines, paie et notes de frais
version: 1.0
owner: Direction des ressources humaines
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F10 — Ressources humaines, paie et notes de frais (Hire-to-Retire)

Groupe **Personnel** : *Ressources humaines* (onglets *Vue d'ensemble*, *Salariés*, *Recrutement*, *Congés &
absences*, *Formation*, *Évaluations*), *Paie* (*Bulletins de paie*, *Mes bulletins*), *Notes de frais* (*Mes notes
de frais*, *Notes à traiter*). Acteurs : key user RH (`ku-rh`), manager RH / DRH (`manager-rh`), gestionnaire de
paie (`gest-paie`), managers hiérarchiques (ex. `chef-atelier`), trésorier, comptable, administrateur sécurité,
salarié (`salarie`, libre-service).

Le **manager hiérarchique** d'un salarié est le responsable de son unité organisationnelle ; il valide congés,
évaluations et notes de frais de son unité sans droit global.

## 1. Vue d'ensemble et organisation

![Vue d'ensemble RH](../img/ecrans/rh-01-vue-ensemble.jpg)

Effectif, embauches en cours, taux d'absentéisme, turnover, congés en attente, heures de formation, habilitations
expirées ; effectif par unité (unités arborescentes avec responsable, centre de coût et masse salariale) ;
habilitations à renouveler. Grilles de salaires et **postes** (effectif budgété, compétences requises) structurent
l'organisation.

## 2. Salariés

| Salariés | Dossier salarié |
|---|---|
| ![Salariés](../img/ecrans/rh-02-salaries.jpg) | ![Dossier](../img/ecrans/rh-03-salarie-detail.jpg) |

Dossier : matricule, identité, poste, unité, contrat (CDI, CDD…), salaire de base, **n° CNAS**, **RIB**, pièces du
dossier (GED), **compétences** et écarts au poste, carrière, absences, sortie.

- **Recrutement** (onglet *Recrutement*) : demande d'embauche **sur un poste budgété** (`HR_POSITION_NOT_BUDGETED`),
  dans la grille (hors grille : commentaire obligatoire, `HR_SALARY_OUT_OF_GRID`), validée par un autre utilisateur
  que le demandeur (`HR_HIRING`).
- **Intégration** : le dossier n'entre en paie qu'après validation par un tiers (`HR_INTEGRATION`) avec les pièces
  obligatoires (paramètre), le n° CNAS et le RIB (`HR_ONBOARDING_INCOMPLETE`).
- **Sortie** : solde de tout compte (congés restants + indemnité paramétrée), restitutions, quitus ; **révocation
  des accès** par l'administrateur sécurité, jamais par la RH qui a initié la sortie (`HR_EXIT`).

![Recrutement](../img/ecrans/rh-04-recrutement.jpg)

## 3. Congés et absences

| Vue RH | Libre-service du salarié |
|---|---|
| ![Congés RH](../img/ecrans/rh-05-conges.jpg) | ![Libre-service](../img/ecrans/rh-08-libre-service-conges.jpg) |

- Acquisition mensuelle paramétrée (2,5 jours), jours ouvrés selon les jours de week-end paramétrés (vendredi,
  samedi) et les jours fériés.
- Le salarié voit **acquis / pris / en attente / disponible**, choisit le type (annuel, sans solde, maladie…) et les
  dates → *Demander un congé* ; les jours demandés sont **réservés** sur le solde.
- Le **manager** de l'unité approuve ou refuse (jamais le demandeur : `HR_LEAVE_APPROVAL`) ; le décompte est mis à
  jour.
- **Clôture annuelle** (key user RH) : report du solde **plafonné**, idempotente. Les congés sans solde et absences
  injustifiées alimentent la paie.

## 4. Formation et compétences

![Formation](../img/ecrans/rh-06-formation.jpg)

**Besoin** (matricule, motif) → **session** (intitulé, organisme, date, durée, coût) → **présence** (la présence met
à jour les compétences) → **feuille d'émargement** obligatoire (`HR_ATTENDANCE_REQUIRED`) → **paiement** validé par
un autre utilisateur que le planificateur (`HR_TRAINING_PAYMENT`), dans le budget annuel (`HR_TRAINING_BUDGET`).
Habilitations avec validité en mois et alerte d'expiration.

## 5. Évaluations

![Évaluations](../img/ecrans/rh-07-evaluations.jpg)

Campagnes annuelles : évaluation par le manager, **calibration** obligatoire par la DRH, enveloppe d'augmentations
validée (`HR_EVALUATION`, `HR_RAISE_ENVELOPE`).

## 6. Paie algérienne

![Campagnes de paie](../img/ecrans/pai-01-campagnes.jpg)

1. Le gestionnaire de paie ouvre la période (mois) et saisit les **éléments variables** (heures supplémentaires,
   primes, absences…) par matricule.
2. *Calculer la paie* : pour chaque salarié payable du mois — salaire de base, absences (base × jours / 22), heures
   supplémentaires (base / 173,33 × 1,5, plafonnées), cotisation **CNAS 9 %** salarié / 26 % employeur, **IRG** au
   barème daté (tranches 0 / 23 / 27 / 30 / 33 / 35 %, exonération 30 000 DA, abattement 40 % borné), net à payer.
   Tous les taux sont des paramètres datés ; recalcul possible tant que la paie n'est pas validée.
3. **Validation** par la DRH, jamais par le calculateur (`PAY_VALIDATION`), avec **justification** si la masse
   varie de plus de 10 % par rapport au mois précédent (`PAY_MASS_VARIATION`) → écritures `PAYROLL` par bulletin
   (421 par salarié, centre de coût).
4. **Paiement** par la trésorerie, distincte du calculateur et du valideur (`PAY_PAYMENT`) : fichier de virement,
   écriture `PAYROLL_PAYMENT`, statut **Payée** ; export de la **déclaration CNAS**.
5. Le salarié consulte ses bulletins validés en libre-service (*Mes bulletins*).

| Campagne payée (bulletins, CNAS, IRG, net) | Bulletins du salarié |
|---|---|
| ![Paie](../img/ecrans/pai-02-campagne-detail.jpg) | ![Mes bulletins](../img/ecrans/pai-04-mes-bulletins.jpg) |

## 7. Notes de frais

| Mes notes de frais | Notes à traiter | Note remboursée |
|---|---|---|
| ![Mes notes](../img/ecrans/ndf-01-mes-notes.jpg) | ![À traiter](../img/ecrans/ndf-02-toutes-notes.jpg) | ![Note](../img/ecrans/ndf-03-note-detail.jpg) |

1. Le salarié crée la note (objet), ajoute les lignes : catégorie (repas, hébergement, transport, **kilométrique** =
   km × taux), description, montant ; plafonds par catégorie dépassables seulement avec justification
   (`EXP_POLICY_EXCEEDED`).
2. **Justificatif** obligatoire au-delà du seuil (`EXP_RECEIPT_REQUIRED`) : la soumission est refusée sans lui.
3. **Approbation** par le manager (jamais le salarié : `EXP_APPROVAL`) → **contrôle comptable** et écriture
   `EXPENSE_REPORT` (467 par salarié) → **remboursement** par la trésorerie distincte de l'approbateur et du
   contrôleur (`EXP_PAYMENT`) → **Remboursée**.

## 8. Contrôles du domaine

| Code | Contrôle |
|---|---|
| `HR_HIRING`, `HR_POSITION_NOT_BUDGETED`, `HR_INTEGRATION` | embauche budgétée et validée, intégration complète par un tiers |
| `HR_LEAVE_APPROVAL` | congé approuvé par le manager |
| `HR_TRAINING_PAYMENT`, `HR_ATTENDANCE_REQUIRED` | formation payée par un tiers sur émargement |
| `PAY_VALIDATION`, `PAY_MASS_VARIATION`, `PAY_PAYMENT` | paie validée et payée par des personnes distinctes |
| `EXP_APPROVAL`, `EXP_RECEIPT_REQUIRED`, `EXP_PAYMENT` | note de frais justifiée, approuvée, contrôlée, remboursée par des personnes distinctes |
| `HR_EXIT` | accès révoqués par la sécurité |

Démonstration : [D10 — RH, paie et notes de frais](../demonstrations/D10-rh-paie.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
