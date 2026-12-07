---
title: T08 — Données, migrations et événements
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T08 — Données, migrations et événements

## 1. Une base, un schéma par module

- Une base PostgreSQL 16 `dd_erp` ; **un schéma par module** (ADR 0002) : `platform`, `masterdata`, `finance`,
  `treasury`, `tax`, `assets`, `budget`, `consolidation`, `purchasing`, `importtransit`, `supplierportal`,
  `inventory`, `warehouse`, `sales`, `crm`, `pos`, `logistics`, `customerportal`, `production`, `planning`,
  `livestock`, `quality`, `coldchain`, `maintenance`, `hr`, `payroll`, `expenses`, `bi`, `integration`, `ai`.
- Un module ne lit ni n'écrit les tables d'un autre : il passe par son API ou ses événements. Seule exception
  contrôlée : l'export de réversibilité (lecture de tous les schémas, deux personnes, ADR 0020).
- 280 tables ; le **dictionnaire de données complet** (tables et colonnes de chaque schéma) est en
  [annexe A8](../annexes/A8-dictionnaire-de-donnees.md).

## 2. Conventions de modélisation

| Élément | Convention |
|---|---|
| Identifiant | UUID (`id`) ; codes métier uniques par société (`company_id`, `code`) |
| Colonnes techniques | `created_at`, `created_by`, `updated_at`, `updated_by` (renseignés automatiquement), `version` (verrouillage optimiste) — classes `AuditableEntity` / `CompanyScopedEntity` |
| Texte | `VARCHAR` (jamais `CHAR(n)`, refusé par la validation Hibernate) |
| Montants | `NUMERIC` : DZD 2 décimales, prix unitaires 4, quantités et poids 3 ; `BigDecimal` en Java (`double`/`float` interdits) |
| Dates | `DATE` pour les dates métier, `TIMESTAMPTZ` (UTC) pour les instants ; `java.time` en Java |
| Double unité | `qty_primary` (unité de stock : pièces, cartons) + `qty_secondary` (poids réel, kg) sur toutes les lignes de flux |
| Multilingue | `name_fr`, `name_ar`, `name_en` / `label_fr`, `label_ar`, `label_en` |
| Immuabilité | règles ou déclencheurs PostgreSQL interdisant `UPDATE`/`DELETE` sur les journaux (`inventory.movement`, `platform.audit_log`) ; statut + contre-passation pour les documents |
| Index | index composites (`company_id`, clé de tri des listes) ; trigrammes `pg_trgm` pour les recherches par sous-chaîne (`masterdata` V4) |

## 3. Migrations

- Scripts Flyway par module : `backend/<module>/src/main/resources/db/migration/<module>/V<n>__<description>.sql`,
  appliqués au démarrage par le `ModuleFlywayMigrator` de la plateforme, **module par module** (une table
  `flyway_schema_history` par schéma), avant la création de l'`EntityManagerFactory`.
- Hibernate en `ddl-auto=validate` : toute divergence entre le code et le schéma empêche le démarrage.
- Règles : une migration livrée n'est **jamais modifiée** (on en ajoute une nouvelle) ; une migration ne touche que le
  schéma de son module ; les valeurs par défaut destinées à d'autres modules passent par leurs SPI
  (`ConfigurationCatalog`, `PermissionCatalog`) ou par une migration de ce module (ex. un nouveau schéma comptable est
  ajouté par une migration `finance`).
- Le niveau de migration de chaque schéma est enregistré à chaque démarrage dans le journal des déploiements.

## 4. Événements de domaine et outbox

```mermaid
flowchart LR
  S[Service métier] -->|publishEvent dans la transaction| O[(platform.event_publication<br/>outbox)]
  O -->|après commit ou synchrone| L1[Écouteur module A]
  O --> L2[Écouteur module B]
  O --> I[Capture integration<br/>→ interfaces sortantes]
```

- Les événements sont des `record` Java publiés dans l'API du module (ex. `PurchasingEvents.GoodsReceived`,
  `WarehouseEvents.Shipped`, `InventoryEvents.LotCreated`, `SalesEvents.InvoicePosted`, `ProductionEvents`,
  `WorkflowCompleted`).
- Spring Modulith les enregistre dans `platform.event_publication` **dans la même transaction** que le changement
  d'état (outbox transactionnelle) ; une publication non terminée est rejouée au redémarrage, ou depuis la console.
- Quand la cohérence comptable l'exige, l'écouteur est **synchrone** (même transaction) : ex. l'inventaire écoute
  `GoodsReceived` dans la transaction de la réception, pour qu'une réception sans emplacement valide soit refusée plutôt
  que de créer un écart stock / comptabilité (ADR 0012).

## 5. Comptabilisation : un seul point d'entrée

Tout module qui génère une écriture appelle `Ledger.post(PostingRequest)` avec un **type d'événement** (ex.
`PURCHASE_RECEIPT`, `GOODS_ISSUE`, `PAYROLL`) et des montants ; le **schéma comptable** paramétré traduit l'événement
en lignes (comptes, sens, tiers, échéance, analytique). Aucun compte n'est écrit dans le code. Les 36 schémas livrés
sont en [annexe A6](../annexes/A6-schemas-comptables.md) ; un nouveau schéma s'ajoute par migration `finance`.

Contrôles de cohérence à la clôture (SPI `ClosingCheck`) : chaque module peut ajouter un contrôle bloquant de clôture
de période, par exemple `INV_STOCK_EQUALS_LEDGER` (valeur du stock au CUMP = solde des comptes de stock).

## 6. Données de démonstration (`seed/`)

| Script | Contenu (fictif) |
|---|---|
| `V1__inalca_demo_baseline.sql` | société INALCA Algérie, sites (usine, entrepôts frigorifiques, 3 magasins), jours fériés 2026, unités, familles, articles (carcasses, découpes, légumes surgelés, emballages), tiers, entrepôts, zones (dont quarantaine et isolement NC), emplacements |
| `V2__finance_demo.sql` | comptes bancaires de la société, RIB des tiers, mandats de signature des virements |
| `V3__purchasing_demo.sql` | fournisseurs, compte du portail fournisseur `fournisseur-emb` ↔ F-EMB-001 |
| `V4__sales_demo.sql` | clients, tarif, prix, remises, promotion, caisses de magasin, compte du portail client `client-gros` ↔ C-GROS-001 |
| `V5__production_demo.sql` | nomenclatures de découpe (lignes et opérations), postes de charge, parcs à bétail |
| `V6__quality_demo.sql` | plans de contrôle et caractéristiques, instruments, CCP HACCP, capteurs de température et leurs emplacements, balances connectées |
| `V7__maintenance_demo.sql` | arborescence d'équipements, compteurs, plans préventifs et leurs pièces, pièces de rechange (articles) |
| `V8__hr_demo.sql` | organisation (unité PROD managée par `chef-atelier`), grilles, postes et compétences requises, salarié M0001 (`salarie`) et ses compétences |

- Les identifiants RC / NIF / NIS / RIB sont **inventés** (ils ne passent que les contrôles de format et de clé).
- Le jeu est empaqueté sous `classpath:seed` et appliqué **après** les migrations des modules, seulement si
  `erp.seed.locations` est renseigné ; refusé en `PROD`. Le code de production ne référence jamais un identifiant du
  jeu (`DemoSeedIT` valide le jeu à chaque construction).
- Données de volume pour les tests de charge : `perf/volume-seed.sql` (milliers d'articles par année simulée, refusé
  sur une base ayant connu un déploiement `PROD`).

## 7. Reprise de données

| Objet | Moyen |
|---|---|
| Articles, tiers | import CSV/XLSX `masterdata.item`, `masterdata.partner` (simulation puis import, idempotent sur le code) ; le tiers importé suit la gouvernance (validation par le propriétaire de la donnée) |
| Stock initial | import `inventory.opening-stock` (article, lot, péremption, emplacement, pièces, poids, coût) par `ku-stocks`, comptabilisé `INVENTORY_OPENING` contre `inventory.opening-counter-account` |
| Soldes comptables d'ouverture | écriture d'à-nouveaux dans le journal d'ouverture |
| Encours clients / fournisseurs | factures d'ouverture ou écritures de reprise lettrables |
| Salariés | création des dossiers RH (puis validation d'intégration) |
| Flux récurrents | interface entrante `import:<objectType>` |

## 8. Volumétrie et performance

Toutes les listes sont paginées côté serveur et s'appuient sur des index ; les mesures (15 000 articles, 50
utilisateurs) et les plans d'exécution vérifiés sont dans le [rapport de performance](../../performance.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
