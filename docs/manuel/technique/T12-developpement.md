---
title: T12 — Guide du développeur
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T12 — Guide du développeur

Ce guide explique comment faire évoluer D&D ERP sans casser ses principes. Il complète les conventions de
[`CLAUDE.md`](../../../CLAUDE.md) et le chapitre [T01 — Architecture](T01-architecture.md).

## 1. Poste de travail

```bash
git clone <dépôt> && cd dnderp
docker compose up -d postgres keycloak                 # dépendances
cd backend && mvn -B -Dquick -DskipTests install       # première construction
java -jar app/target/*.jar                             # API sur :8080 (seed DEV si ERP_SEED_LOCATIONS=classpath:seed)
cd ../frontend && npm ci && npx ng serve               # http://localhost:4200
```

## 2. Ajouter une fonction dans un module existant

1. **Migration** : `V<n+1>__<description>.sql` dans `db/migration/<module>/` (schéma du module uniquement, `VARCHAR`,
   index sur les colonnes de filtre/tri, colonnes `company_id` et techniques).
2. **Entité / dépôt** ou JdbcTemplate dans `..internal..` ; entité `@Table(schema = "<module>")` héritant
   d'`AuditableEntity` ou `CompanyScopedEntity`.
3. **Service** : dans l'ordre, `AccessControl.require("module:ressource:action")`, contrôles métier
   (`ControlRules.enforce`, `SegregationOfDuties.assertDistinct`), numérotation (`NumberingService.next`), écriture,
   comptabilisation (`Ledger.post` avec un type d'événement, jamais de compte en dur), audit (`AuditTrail.record`
   avant/après), publication d'événement si d'autres modules doivent réagir.
4. **Permissions et paramètres** : déclarer les nouvelles permissions (`PermissionCatalog`), paramètres et règles
   (`ConfigurationCatalog` : clé, type, défaut, description ; règle : code, mode, seuil) — créés au démarrage, jamais
   écrasés.
5. **Erreurs** : `BusinessException("CODE")` et `error.CODE` dans `<module>_messages{,_fr,_ar,_en}.properties`.
6. **Contrôleur REST** dans `..web..`, chemin `/api/v1/<module>/…`, tag OpenAPI, liste paginée (`page`, `size`,
   `sort`).
7. **Tests** : nominal + « violation refusée » pour chaque contrôle, annotés `@Requirement(...)`.
8. **Interface** : route dans `features/<domaine>/<domaine>.routes.ts`, appels par `ApiClient`, listes par
   `data-table`, libellés dans `fr.json`, `ar.json`, `en.json`, `data-testid` sur les éléments testés, scénario E2E si
   c'est un parcours.
9. **Documentation** : ADR si un choix est ambigu (« le plus paramétrable »), mise à jour de ce manuel, `CHANGELOG.md`,
   régénération de l'OpenAPI (`docs/api/`) et de la matrice (`scripts/traceability.py`).

## 3. Ajouter un module métier

1. `backend/<module>/pom.xml` (dépendance `platform`, et les API publiques nécessaires), ajout au `pom.xml` parent et
   à `app/pom.xml`.
2. Paquet racine `dz.dnd.erp.<module>` : API publique (interfaces, records, événements) ; implémentation dans
   `internal`.
3. Bean `ModuleSchema("<module>", ordre)` ; première migration `V1__<module>_model.sql`.
4. Messages : basename `i18n/<module>_messages` ajouté à `spring.messages.basename` (`application.yml`).
5. Domaine dans `frontend/src/app/features/domains.ts` (groupe, icône) et route paresseuse dans `app.routes.ts`.
6. Vérifier `ModularityTest` et `ArchitectureRulesTest`.

## 4. Points d'extension (SPI)

| SPI | Pour… | Exemple livré |
|---|---|---|
| `PermissionCatalog` | déclarer les permissions du module | chaque module |
| `ConfigurationCatalog` | paramètres et règles de contrôle par défaut | `purchasing` (PCI 0 à 5) |
| `ImportHandler` | import CSV/XLSX idempotent (devient aussi une interface `import:<type>`) | `masterdata.item`, `inventory.opening-stock` |
| `InboundHandler` | interface entrante spécifique | — |
| `SearchProvider` | résultats de la recherche globale | articles, tiers |
| `KpiProvider` | indicateurs du module | `SalesKpis`, `MaintenanceKpis`… |
| `ClosingCheck` | contrôle bloquant de clôture de période | `INV_STOCK_EQUALS_LEDGER` |
| `LotReleaseGuard` | refuser la libération d'un lot | qualité : inspection non acceptée |
| `ApiKeyResolver` | authentifier une clé d'API | `integration` |

## 5. Ce qu'il ne faut jamais faire

- Lire ou écrire une table d'un autre module (utiliser son API ou ses événements).
- Écrire un compte comptable, un seuil, un taux ou un nom de société dans le code.
- Modifier une migration livrée, ou modifier / supprimer un document validé (contre-passer).
- Utiliser `double`, `float`, `Date`, `Calendar`.
- Mettre un secret dans le code, le chart ou la base.
- Limiter le nombre d'un objet (utilisateurs, sociétés, lots…) ou renvoyer une liste non paginée.
- Marquer un test comme couvrant complètement une exigence qu'il ne prouve qu'en partie.

## 6. Régénérer les artefacts

```bash
python3 scripts/traceability.py                 # matrice docs/traceability.{md,csv}
python3 scripts/generate_keycloak_realm.py      # royaume DEV
python3 scripts/generate_manual_annexes.py      # annexes A1..A10 du manuel (pile démarrée)
curl -s http://localhost:8080/v3/api-docs | python3 -m json.tool > docs/api/dd-erp-openapi.json
cd e2e && DOC_SHOTS_DIR=../docs/manuel/img/demo npx playwright test --trace off   # captures des scénarios
cd e2e && npx playwright test -c docs.config.ts                                    # captures des écrans
```

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
