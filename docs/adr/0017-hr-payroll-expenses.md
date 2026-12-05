# ADR 0017 — RH, paie et notes de frais (H2R)

- Statut : accepté (phase 9)

## Décisions
1. **Trois modules.** `hr` (organisation, postes, dossiers, temps, talents), `payroll` (éléments variables, calcul,
   validation, virement, déclarations) et `expenses` (notes de frais). La paie et les notes de frais ne lisent jamais
   les tables RH : elles passent par l'API publiée `Employees` (salariés payables d'un mois, jours non payés, centre
   de coût, RIB, matricule CNAS, compte utilisateur).
2. **Rôles ajoutés.** L'Annexe G ne prévoit ni gestionnaire de paie ni libre-service : rôles `PAYROLL_OFFICER`
   (`gest-paie`, calcule et saisit les éléments variables) et `EMPLOYEE` (`salarie`, congés, notes de frais et
   bulletins en libre-service) ajoutés (plateforme V15, realm). Le manager hiérarchique est porté par l'unité
   organisationnelle (`manager_username`) : il valide congés, évaluations et notes de frais de son unité sans droit
   global.
3. **Recrutement et intégration (PCI 0/1).** Embauche uniquement sur poste budgété (`HR_POSITION_NOT_BUDGETED`),
   validée par un autre utilisateur que le demandeur (`HR_HIRING`) ; salaire hors grille accepté seulement avec un
   commentaire (`HR_SALARY_OUT_OF_GRID`). Le dossier n'entre en paie qu'après validation par un tiers
   (`HR_INTEGRATION`) avec les pièces du paramètre `hr.onboarding-documents`, le n° CNAS et le RIB
   (`HR_ONBOARDING_INCOMPLETE`).
4. **Congés (SCE-033).** Acquisition paramétrée (`hr.leave-days-per-month`, 2,5 j), jours ouvrés selon
   `hr.weekend-days` (vendredi, samedi), jours en attente réservés sur le solde, validation par le manager jamais par
   le demandeur (`HR_LEAVE_APPROVAL`), clôture annuelle idempotente avec report plafonné (`hr.leave-carry-max`).
   Les congés sans solde et absences injustifiées alimentent la paie (`Employees.unpaidDays`).
5. **Talents (SCE-034/035).** Compétences et habilitations (validité en mois, alerte d'expiration planifiée)
   requises par poste, écarts calculés ; formation : besoin → session → présence (la présence met à jour les
   compétences) → paiement validé par un autre utilisateur que le planificateur (`HR_TRAINING_PAYMENT`), feuille
   d'émargement obligatoire (`HR_ATTENDANCE_REQUIRED`), budget annuel paramétré (`HR_TRAINING_BUDGET`). Évaluations
   par campagne, calibration obligatoire, enveloppe d'augmentations validée par la DRH (`HR_EVALUATION`,
   `HR_RAISE_ENVELOPE`).
6. **Sortie (PCI 6).** Solde de tout compte calculé (congés restants + indemnité paramétrée), restitutions, quitus,
   révocation des accès par l'administrateur sécurité, jamais par la RH qui a initié la sortie (`HR_EXIT`).
7. **Paie algérienne paramétrée.** Rubriques (`pay_item`) et barème IRG datés par société (tranches 0 / 23 / 27 / 30
   / 33 / 35 %, exonération 30 000 DA, abattement 40 % borné [1 000 ; 1 500]) ; CNAS 9 % salarié / 26 % employeur ;
   absences = base × jours / 22 ; heures supplémentaires = base / 173,33 × 1,5 plafonnées (`PAY_OVERTIME_CAP`). Tous
   ces taux sont des paramètres ; seul le moteur de calcul est du code.
8. **Contrôles paie (PCI 2).** Recalcul possible tant que la paie n'est pas validée ; validation par un autre
   utilisateur que le calculateur (`PAY_VALIDATION`) avec justification si la variation M/M-1 dépasse le seuil
   (`PAY_MASS_VARIATION`, 10 %) ; écriture `PAYROLL` par bulletin (compte 421 lettrable par salarié, analytique =
   centre de coût) ; virement par la trésorerie, distincte du calculateur et du valideur (`PAY_PAYMENT`,
   `PAYROLL_PAYMENT`). Fichier de virement et déclaration CNAS en CSV ; bulletins visibles par le salarié une fois
   validés.
9. **Notes de frais.** Lignes par catégorie (indemnités kilométriques = km × `expenses.km-rate`), plafonds par
   catégorie (`expenses.limits`) dépassables seulement avec justification (`EXP_POLICY_EXCEEDED`), justificatif
   obligatoire au-delà de `expenses.receipt-threshold` (`EXP_RECEIPT_REQUIRED`) ; approbation par le manager
   (`EXP_APPROVAL`), contrôle comptable et écriture `EXPENSE_REPORT` (467 par salarié), remboursement par la
   trésorerie distincte de l'approbateur et du contrôleur (`EXP_PAYMENT`, `EXPENSE_PAYMENT`).

## Conséquences
Les écritures de paie et de frais utilisent l'identifiant du salarié comme tiers des comptes 42x/467 (lettrage par
salarié) ; la finance ne valide pas ce tiers contre les données de base. Les modèles de bulletin et les déclarations
annuelles (DAS) sont des formats d'export ajoutables sans changer le moteur.
