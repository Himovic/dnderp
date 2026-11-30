# ADR 0002 — Un schéma PostgreSQL et un historique Flyway par module

- Statut : accepté (phase 0)

## Décision
- Chaque module déclare un bean `ModuleSchema("<module>", ordre)` ; ses scripts sont dans
  `db/migration/<module>/`. Le `ModuleFlywayMigrator` du module platform applique les migrations
  module par module (table `flyway_schema_history` dans chaque schéma), avant la création de
  l'EntityManagerFactory.
- Hibernate en `ddl-auto=validate` ; schéma par défaut `platform` ; chaque entité déclare
  `@Table(schema = "<module>")` (règle ArchUnit).
- La numérotation des versions est indépendante par module : un module peut évoluer sans
  coordination globale.

## Alternatives écartées
Un seul Flyway multi-emplacements (numérotation globale, couplage entre équipes) ; une base par
module (transactions distribuées inutiles à ce stade).
