# Phase 1 — Socle `platform` + référentiels `masterdata`

## Critères d'acceptation (§11)
Tests verts pour : RBAC, SoD à l'attribution et à l'exécution, workflow à seuils, audit chaîné
vérifié, numérotation sans trou, import générique avec rejets, double unité.

## Conception

### platform
| Brique | Contenu | API publique (`platform.api`) |
| --- | --- | --- |
| Organisation | sociétés (devise, fuseau, week-end, exercice), sites, jours fériés datés (fêtes religieuses saisies chaque année) | `OrganizationDirectory` |
| IAM | catalogue de permissions `module:resource:action` déclaré par chaque module (`PermissionCatalog`), rôles (motifs avec `*`), comptes utilisateurs (validité début/fin), affectations rôle × périmètre (GLOBAL, COMPANY, SITE, WAREHOUSE, COST_CENTER, SALES_TEAM) datées ; provisionnement JIT au premier login depuis les rôles Keycloak, soumis au contrôle SoD | `AccessControl` |
| SoD | matrice de paires de permissions incompatibles (BLOCK/ALERT) ; contrôle à l'affectation avec dérogation motivée validée par un administrateur sécurité distinct ; règles d'exécution « l'auteur ≠ le valideur » activables ; campagne de revue des droits avec PV | `SegregationOfDuties` |
| Audit | journal append-only (trigger anti UPDATE/DELETE), chaînage SHA-256, verrou consultatif pour l'ordre, vérification quotidienne, recherche et export | `AuditTrail` |
| Numérotation | séquences par société / type / exercice / site, format `FA-{YYYY}-{SEQ:6}`, sans trou (verrou ligne, consommée dans la transaction) | `NumberingService` |
| Paramètres & règles | paramètres typés datés par société ; règles de contrôle BLOCK / WARN / OFF avec seuil | `Parameters`, `ControlRules` |
| Workflow | circuits par type de document, étapes séquentielles/parallèles, conditions (montant DA, attributs), délégations datées, escalade, signature électronique simple, boîte « À valider », auto-approbation interdite ; événement `WorkflowCompleted` | `WorkflowService` |
| GED | documents rattachés à toute entité, versions, empreinte, recherche plein texte, conservation légale (10 ans par défaut), stockage S3/MinIO ou fichiers | `DocumentStore` |
| Notifications | in-app, e-mail SMTP (si configuré), webhooks signés HMAC | `Notifications` |
| Import / export | gestionnaires par objet (`ImportHandler`), CSV/XLSX, validation ligne à ligne, rapport de rejets, simulation, idempotence par clé naturelle ; exports journalisés | `ImportHandler` (SPI) |
| Vues & recherche | vues de liste sauvegardées, favoris, recherche globale (`SearchProvider` SPI) | — |
| Helpdesk | tickets P1-P4, SLA paramétrables, escalade, statistiques | — |
| Console | santé, événements en attente, vérification d'audit, jobs | — |
| Transport | export/import JSON signé (HMAC) et versionné du paramétrage, diff avant import | — |

### masterdata
Unités et conversions (globales ou par article), double quantité (`qty_primary` + `qty_secondary`
avec contrôle de tolérance de poids), familles en arborescence illimitée, articles (types,
conditionnements, GTIN, conservation, DLC/DDM, lot, FEFO/FIFO, TVA, catégorie comptable) avec
circuit de création validé par le propriétaire de la donnée (créateur ≠ valideur) et détection
de doublons (trigrammes), tiers (rôles multiples, RC/NIF/NIS/AI avec formats paramétrables,
adresses wilaya/commune, contacts, RIB avec clé de contrôle, modification sous contre-appel
tracé par un autre utilisateur, plafond d'encours), entrepôts / zones / emplacements (température,
capacités, quarantaine, isolement NC, magasins), gouvernance (propriétaires, champs obligatoires,
complétude, doublons).

## Décisions
- ADR 0007 : l'ERP est maître des autorisations ; Keycloak n'alimente que le provisionnement initial.
- ADR 0008 : permissions par motifs (`purchasing:*:read`) ; la SoD compare des motifs (recouvrement).
- Valeurs par défaut des autres modules (paramètres, règles de contrôle) : SPI `ConfigurationCatalog`
  plutôt qu'écriture inter-schémas.
- Jeux de données de démonstration : `seed/sql`, appliqués uniquement si `erp.seed.locations` est défini.

## Résultat
Tous les critères d'acceptation sont verts (voir PROGRESS.md, section Phase 1).
