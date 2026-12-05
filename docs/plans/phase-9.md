# Phase 9 — Ressources humaines, paie, notes de frais

Référence : cahier des charges §8.6 (Hire-to-Retire, PCI 0 à 5), exigences RH-124 à RH-136, EXT-0313 à EXT-0354,
scénarios SCE-033 à SCE-035.

## Modules
| Module | Contenu |
| --- | --- |
| `hr` | Organisation (unités arborescentes avec responsable et centre de coût), grilles de salaires, postes avec effectif budgété et compétences requises ; recrutement (demande d'embauche dans le plan d'effectif et la grille) ; dossier salarié (contrat, pièces obligatoires, affiliation CNAS, historique de carrière) ; congés (acquisition mensuelle, demande, approbation par le responsable, décompte, report de fin d'année) et absences ; formations (besoins, sessions, présence, évaluations à chaud et à froid, paiement de l'organisme) ; compétences et habilitations (échéances) ; évaluations annuelles (calibration DRH, enveloppe d'augmentation) ; sortie (solde de tout compte, décharge, révocation des accès par la DSI) ; reporting |
| `payroll` | Rubriques paramétrables, barème IRG daté, taux CNAS, éléments variables, calcul des bulletins, contrôle M/M-1, validation, comptabilisation, ordre de virement par la trésorerie, export de la déclaration CNAS |
| `expenses` | Notes de frais par collaborateur, barème par catégorie, justificatif obligatoire au-delà d'un seuil, approbation par le responsable, contrôle comptable, comptabilisation et remboursement |

## Contrôles H2R (bloquants, test nominal + test de violation)
| PCI | Règle | Mise en œuvre |
| --- | --- | --- |
| PCI 0 | Poste au plan d'effectif ; salaire dans la grille ; le manager ne signe pas seul | `HR_POSITION_NOT_BUDGETED`, `HR_SALARY_OUT_OF_GRID` (dérogation DRH motivée) ; SoD `HR_HIRING` |
| PCI 1 | Dossier administratif complet (diplôme, aptitude médicale, CNAS) ; le créateur ne valide pas seul l'entrée | `HR_ONBOARDING_INCOMPLETE` (pièces paramétrées) ; SoD `HR_INTEGRATION` |
| PCI 2 | Variation de masse M/M-1, éléments variables plafonnés ; le calculateur ne paie pas | `PAY_MASS_VARIATION`, `PAY_OVERTIME_CAP` ; SoD `PAY_VALIDATION`, `PAY_PAYMENT` |
| PCI 3 | Formation : budget et présences avant paiement de l'organisme | `HR_TRAINING_BUDGET`, `HR_ATTENDANCE_REQUIRED` ; SoD `HR_TRAINING_PAYMENT` |
| PCI 4 | Calibration DRH des évaluations, enveloppe validée hors évaluateurs | `HR_CALIBRATION_REQUIRED`, `HR_RAISE_ENVELOPE` ; SoD `HR_EVALUATION` |
| PCI 5 | Décharge signée et STC contrôlé ; révocation des accès par la DSI seule | `HR_EXIT_INCOMPLETE` ; permission `hr:access:revoke` (administrateur sécurité) ; SoD `HR_EXIT` |
| Congés | Solde suffisant, approbation par le responsable hiérarchique | `HR_LEAVE_BALANCE_INSUFFICIENT` ; SoD `HR_LEAVE_APPROVAL` |
| Notes de frais | Barème, justificatif, approbation et contrôle distincts | `EXP_POLICY_EXCEEDED`, `EXP_RECEIPT_REQUIRED` ; SoD `EXP_APPROVAL`, `EXP_PAYMENT` |

Nouveaux rôles : **Gestionnaire paie** (`PAYROLL_OFFICER`, `gest-paie`) et **Collaborateur** (`EMPLOYEE`, libre-service,
`salarie`).

## Tests
`HrIT` (recrutement, intégration, congés et report, formation, compétences, évaluation, sortie), `PayrollIT` (calcul,
contrôles, validation, comptabilisation, virement), `ExpensesIT` ; E2E `phase9-hr` : SCE-033 à SCE-035, paie, note de
frais.
