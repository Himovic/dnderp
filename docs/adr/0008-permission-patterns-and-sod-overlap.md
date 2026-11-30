# ADR 0008 — Permissions par motifs et SoD par recouvrement

- Statut : accepté (phase 1)

## Décision
- Une permission concrète a la forme `module:ressource:action` (action ∈ read, create, update,
  validate, admin). Chaque module publie son catalogue (`PermissionCatalog`).
- Un rôle porte des **motifs** où chaque segment peut valoir `*` (`purchasing:*:read`, `*:*:read`).
  Le nombre de rôles et de motifs est illimité.
- Une règle SoD associe deux motifs A et B. Un utilisateur est en conflit si au moins un de ses motifs
  **recouvre** A et un autre (ou le même) recouvre B. Deux motifs se recouvrent si, segment par
  segment, l'un est `*` ou s'ils sont égaux. Les conflits sont évalués sur l'ensemble des affectations
  valides, quel que soit le périmètre (choix le plus prudent).
- Sévérité BLOCK : affectation refusée sauf dérogation motivée approuvée par un autre administrateur
  sécurité (consommée à l'affectation). ALERT : affectation acceptée, sécurité notifiée.
- Les contrôles « l'auteur ≠ le valideur » sont des règles d'exécution (`sod_execution_rule`)
  appelées par les services (`SegregationOfDuties.assertDistinct`) ; leur désactivation exige un motif
  et est auditée.
- Test de non-régression : aucun rôle livré n'est, à lui seul, en conflit bloquant
  (`IamIT.everyDeliveredRoleIsFreeOfBlockingConflictsOnItsOwn`).

## Conséquences
La validation des documents par circuit (workflow) repose sur le **rôle** de l'étape, pas sur une
permission `validate` globale : la Direction n'a besoin que de `*:*:read` et des étapes de circuits.
