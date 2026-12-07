---
title: T01 — Architecture générale
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T01 — Architecture générale

Ce chapitre décrit comment D&D ERP est construit : les composants livrés, leur rôle, la découpe en modules métier,
les règles d'architecture vérifiées automatiquement et les flux entre modules. Les choix structurants sont justifiés
dans les décisions d'architecture (ADR) du dossier [`docs/adr`](../../adr/).

## 1. Principes directeurs

| Principe | Traduction concrète |
|---|---|
| **Produit générique et paramétré** | Rien de propre à INALCA n'est écrit dans le code : sociétés, sites, seuils, comptes, numérotations, circuits de validation, taux et barèmes sont des données (paramètres, règles, schémas comptables). Les données INALCA de démonstration sont dans `seed/` et ne sont jamais chargées en production. |
| **Aucune limite** | Pas de plafond sur le nombre d'utilisateurs, sociétés, sites, articles, lots, documents, rôles ou niveaux d'arborescence ; aucune notion de licence. Toutes les listes sont paginées côté serveur et indexées. |
| **API d'abord** | Chaque fonction métier est un point d'accès REST documenté en OpenAPI 3.1. L'interface web n'utilise que ces API : tout ce que fait un utilisateur peut être fait par un système tiers autorisé. |
| **Contrôle interne bloquant** | Les contrôles du PCI (plan de contrôle interne) et la séparation des tâches sont des règles système qui refusent l'opération, avec un code d'erreur explicite. Chaque règle a un test « cas nominal » et un test « violation refusée ». |
| **Immuabilité** | Un document validé (écriture, facture, mouvement de stock…) ne se modifie plus : on le corrige par contre-passation ou avoir. Le journal d'audit est chaîné par hachage. |
| **Double unité** | Toute quantité est portée en unité principale (pièces, cartons) et en poids réel (`qty_primary` + `qty_secondary`) de la réception à la facture. |
| **Sécurité dès la conception** | Moindre privilège, RBAC avec périmètres, MFA pour les rôles sensibles, chiffrement, aucun secret dans le code. |
| **Trilingue** | Français (par défaut), arabe (interface entièrement de droite à gauche), anglais. Devise de référence DZD, EUR/USD avec cours datés. |

## 2. Vue de contexte (C4 niveau 1)

```mermaid
flowchart LR
  subgraph Utilisateurs
    U1[Utilisateurs internes<br/>32 rôles]
    U2[Fournisseurs<br/>portail B2B]
    U3[Clients<br/>portail B2B]
    U4[Magasins / terminaux<br/>PWA hors ligne]
  end
  ERP((D&D ERP))
  KC[Keycloak<br/>SSO / MFA]
  EXT1[Banques<br/>relevés, virements]
  EXT2[Balances, sondes<br/>de température]
  EXT3[Systèmes partenaires<br/>WMS, reporting groupe]
  PBI[Power BI / outils BI]
  U1 & U2 & U3 & U4 --> ERP
  ERP <--> KC
  ERP <--> EXT1
  EXT2 --> ERP
  ERP <--> EXT3
  PBI --> ERP
```

- Les utilisateurs s'authentifient **toujours** via Keycloak (OIDC) ; l'ERP ne voit jamais de mot de passe.
- Les systèmes tiers dialoguent par API REST avec une **clé d'API** (clients API) ou par **interfaces** déclarées
  (entrantes : `POST /api/v1/integration/inbound/{code}` ; sortantes : POST HTTP signés sur événements).
- Power BI lit les indicateurs par un flux en lecture seule (`/api/v1/bi/feed/...`).

## 3. Vue des conteneurs (C4 niveau 2)

```mermaid
flowchart TB
  B[Navigateur / PWA<br/>Angular 22] -->|HTTPS + jeton OIDC| W[Frontend<br/>nginx, port 8080 conteneur]
  B -->|HTTPS REST /api/v1| A[Backend API<br/>Java 21, Spring Boot 3.5]
  B -->|OIDC code + PKCE| K[Keycloak 26.4]
  A -->|JWKs| K
  A -->|JDBC| P[(PostgreSQL 16<br/>1 schéma par module)]
  K -->|JDBC| P2[(Base keycloak)]
  A -->|HTTP interne| I[Service IA<br/>Python 3.12 FastAPI]
  A -->|S3 optionnel| M[(MinIO / S3<br/>pièces jointes)]
  BK[Tâche de sauvegarde<br/>pg_dump chiffré] -->|dump| P
  BK -->|clé API BACKUP_AGENT| A
```

| Conteneur | Image | Technologie | Rôle | Port exposé (DEV) |
|---|---|---|---|---|
| `frontend` | `dd-erp/frontend` | Angular 22 (standalone, signals, Angular Material), servi par nginx (utilisateur 101) | Application web et PWA ; `config.json`, CSP et en-têtes générés au démarrage depuis les variables d'environnement | 8081 |
| `backend` | `dd-erp/backend` | Java 21, Spring Boot 3.5.16, Spring Modulith 1.4.9, JdbcTemplate/JPA, Flyway, springdoc 2.8 (utilisateur 10001) | API REST `/api/v1/**`, OpenAPI `/v3/api-docs`, Swagger UI `/swagger-ui.html`, Actuator | 8080 |
| `ai` | `dd-erp/ai` | Python 3.12, FastAPI, uvicorn (utilisateur 10001) | Prévisions, détection d'anomalies, lecture de factures PDF — **propose uniquement** | aucun (réseau interne) |
| `postgres` | `postgres:16-alpine` | PostgreSQL 16, extension `pg_trgm` | Base `dd_erp` (un schéma par module) et base `keycloak` | 5432 |
| `keycloak` | `keycloak/keycloak:26.4` | Keycloak | Royaume `dd-erp` : SSO, MFA TOTP, politique de mot de passe, anti force brute, journal des connexions | 8180 |
| `minio` | `pgsty/minio` | Stockage objet S3 | Stockage des pièces jointes si `ERP_STORAGE_TYPE=s3` | 9000 / 9001 |
| `rabbitmq`, `redis` | images officielles | — | Provisionnés par la pile DEV en prévision d'évolutions (bus de messages, cache) ; **non utilisés par la version actuelle** et non requis en recette / production (le chart Helm ne les déploie pas) | 5672 / 15672, 6379 |
| `backup` | `dd-erp/backup` | postgres:16-alpine + bash, openssl | Sauvegarde nocturne chiffrée (`deploy/backup/backup.sh`), déclarée à l'ERP | — |

> Les événements entre modules transitent par la **table d'outbox** `platform.event_publication` (registre Spring
> Modulith), les verrous des tâches planifiées par la table `platform.shedlock` (ShedLock JDBC) et les livraisons
> d'interfaces sortantes par HTTP : l'ERP n'a besoin que de PostgreSQL pour fonctionner.

## 4. Vue des composants de l'API (C4 niveau 3)

L'API est un **monolithe modulaire** (ADR 0001) : un seul déployable, mais 31 modules Maven dont les frontières sont
vérifiées à chaque compilation.

```
backend/
├── pom.xml            parent : versions, Checkstyle, SpotBugs, surcharges de sécurité, profils -Dquick et -Psecurity
├── platform/          noyau partagé : sécurité, IAM, SoD, audit, workflow, numérotation, paramètres, règles, GED,
│                      notifications, imports, recherche, assistance, transport, exploitation, KPI SPI
├── masterdata/        articles, unités, conversions, tiers, organisation logistique, gouvernance des données
├── finance/ treasury/ tax/ assets/ budget/ consolidation/              phase 2 — finance
├── purchasing/ importtransit/ supplierportal/                          phase 3 — achats
├── inventory/ warehouse/                                               phase 4 — stocks et entrepôt
├── sales/ crm/ pos/ logistics/ customerportal/                         phase 5 — ventes
├── production/ planning/ livestock/                                    phase 6 — production
├── quality/ coldchain/                                                 phase 7 — qualité
├── maintenance/                                                        phase 8 — maintenance
├── hr/ payroll/ expenses/                                              phase 9 — ressources humaines
├── bi/                                                                 phase 10 — pilotage
├── integration/ ai/                                                    phase 11 — interfaces et IA
├── app/               assemblage Spring Boot (ErpApplication, application.yml, tests d'architecture et transverses)
└── config/            checkstyle.xml, spotbugs-exclude.xml
```

### 4.1 Anatomie d'un module

```
backend/<module>/
├── pom.xml
└── src/main/java/dz/dnd/erp/<module>/
    ├── <Api>.java                 API publique (interfaces, records, événements) — seule partie visible des autres modules
    └── internal/                  implémentation privée
        ├── <Service>.java         services métier (@Service("<module>XxxService") : noms uniques)
        ├── <Module>Configuration  ModuleSchema, PermissionCatalog, ConfigurationCatalog, ImportHandler, KpiProvider…
        └── web/                   contrôleurs REST /api/v1/<module>/…
└── src/main/resources/
    ├── db/migration/<module>/V<n>__*.sql    migrations Flyway du seul schéma du module
    └── i18n/<module>_messages{,_fr,_ar,_en}.properties   messages d'erreur métier
```

### 4.2 Règles d'architecture vérifiées automatiquement

| Règle | Contrôle |
|---|---|
| Un module n'utilise que l'API publique des autres (pas de `..internal..`) | `ModularityTest` (Spring Modulith `verify()`) |
| `platform` n'expose que les interfaces nommées `api` et `persistence` | `ModularityTest` |
| Chaque entité déclare `@Table(schema = "<module>")` | `ArchitectureRulesTest` (ArchUnit) |
| Pas de `double`/`float` (montants et poids en `BigDecimal`), pas de `java.util.Date`/`Calendar` | ArchUnit |
| Contrôleurs dans des paquets `..web..` | ArchUnit |
| Style : 2 espaces, 120 colonnes, pas d'import joker | Checkstyle (`backend/config/checkstyle.xml`) |
| Défauts courants (null, ressources, concurrence) | SpotBugs |

## 5. Communication entre modules

Deux mécanismes seulement (jamais d'accès direct aux tables d'un autre module) :

1. **Appel d'une API publiée** — interface Java du module fournisseur, exécutée dans la même transaction.
   Exemples : `Ledger.post(...)` (comptabilisation), `StockService.reserve(...)` (réservation FEFO),
   `ItemCatalog.requireUsable(...)`, `Employees.payable(...)`, `PurchaseRequisitions` (DA proposée par la maintenance).
2. **Événements de domaine** — publiés par le module propriétaire, enregistrés dans l'outbox transactionnelle
   (`platform.event_publication`) puis consommés. Exemples : `PurchasingEvents.GoodsReceived` → l'inventaire crée le
   stock ; `WarehouseEvents.Shipped` → les ventes créent le bon de livraison ; `InventoryEvents.LotCreated` → la
   qualité ouvre une inspection. Les événements non traités sont republiés au redémarrage
   (`republish-outstanding-events-on-restart`), et la console d'administration permet de les republier.

```mermaid
sequenceDiagram
  participant ACH as purchasing
  participant INV as inventory
  participant FIN as finance (Ledger)
  participant QUA as quality
  ACH->>ACH: réception du BC (magasinier)
  ACH-->>INV: GoodsReceived (même transaction)
  INV->>INV: mouvement de stock + lot (contrôles INV_LOT_*)
  INV->>FIN: Ledger.post(PURCHASE_RECEIPT)
  INV-->>QUA: LotCreated
  QUA->>QUA: inspection ouverte selon le plan de contrôle
```

Les principales API inter-modules sont listées dans [`CLAUDE.md`](../../../CLAUDE.md) (section « Backend
conventions ») ; leurs contrats sont dans les paquets racines de chaque module.

## 6. Services transverses de la plateforme

| Service (`platform` `api`) | Usage par les modules |
|---|---|
| `AccessControl.require("module:ressource:action")` | Vérifie la permission avant toute opération protégée |
| `SegregationOfDuties.assertDistinct("REGLE", preparateur, valideur)` | Refuse que la même personne prépare et valide |
| `ControlRules.enforce / enforceMax(code, société, …)` | Applique un contrôle PCI (BLOCK / WARN / OFF, seuil) |
| `Parameters` | Lit un paramètre daté, par société |
| `NumberingService.next(...)` | Numéro de document sans trou, dans la transaction du document |
| `WorkflowService.start(...)` + événement `WorkflowCompleted` | Circuit de validation paramétré |
| `AuditTrail.record(...)` | Journal d'audit avant/après, chaîné par hachage |
| `DocumentStore` | Pièces jointes et GED (versions, empreinte) |
| `Notifications` | Notifications aux utilisateurs, rôles et webhooks |
| `PermissionCatalog`, `ConfigurationCatalog`, `ImportHandler`, `SearchProvider`, `KpiProvider`, `InboundHandler`, `ClosingCheck`, `ApiKeyResolver` | SPI par lesquels un module déclare ses permissions, paramètres et règles, imports, résultats de recherche, indicateurs, interfaces entrantes, contrôles de clôture, clés d'API |

Le détail de chacun est au chapitre [T06 — Services de la plateforme](T06-plateforme.md).

## 7. Frontend

- **Angular 22** en composants autonomes (*standalone*), signaux et détection `OnPush` ; préfixe de sélecteur `erp-`.
- Un fichier de routes chargé à la demande par domaine (`src/app/features/<domaine>/<domaine>.routes.ts`) ; le
  catalogue de navigation (`features/domains.ts`) groupe 32 domaines en 7 familles : Référentiel, Finance,
  Approvisionnement, Ventes, Opérations, Ressources humaines, Pilotage.
- Authentification `angular-oauth2-oidc` (code + PKCE S256, client public `dd-erp-web`) ; l'intercepteur
  `apiInterceptor` ajoute le jeton et l'en-tête `Accept-Language`.
- Toutes les API passent par `ApiClient` (typé, `Page<T>`) ; les listes utilisent `shared/data-table.ts`
  (pagination et tri côté serveur), les états bornés `shared/simple-table.ts`, les onglets `shared/tab-nav.ts`.
- Traductions `public/i18n/{fr,ar,en}.json` (mêmes clés, vérifié par `translations.spec.ts`) ; l'arabe positionne
  `<html dir="rtl">`.
- Configuration d'exécution lue dans `/config.json` (URL de l'API, émetteur OIDC, client, environnement) : la même
  image sert DEV, TEST et PROD.
- PWA : service worker, route `/warehouse/mobile` pour les terminaux de scan (file d'opérations hors ligne).

## 8. Service IA

Le conteneur `ai` (FastAPI) n'est joignable que par le backend (`ERP_AI_URL`). Il calcule :

| Fonction | Méthode |
|---|---|
| Prévision d'un indicateur | lissage de Holt (avec saisonnalité si au moins deux saisons d'historique), intervalle à 95 % |
| Détection d'anomalies | score robuste (médiane / MAD), seuil `ai.anomaly-threshold` |
| Lecture de facture PDF | extraction de numéro, date, NIF, HT, TVA, TTC ; confiance réduite si HT + TVA ≠ TTC |

Le module Java `ai` enregistre chaque résultat comme **proposition** ; seul un utilisateur habilité l'applique. Si le
service est arrêté, l'assistant répond `AI_UNAVAILABLE` (503) et rien d'autre n'est affecté (ADR 0019).

## 9. Chiffres clés de la version livrée

| Élément | Nombre |
|---|---|
| Modules Maven backend | 31 (dont `app`) |
| Schémas PostgreSQL | 30 + `platform` |
| Tables | 280 (voir [annexe A8](../annexes/A8-dictionnaire-de-donnees.md)) |
| Opérations REST | 705 sur 608 chemins (voir [annexe A9](../annexes/A9-api.md)) |
| Rôles livrés | 32 (voir [annexe A1](../annexes/A1-roles.md)) |
| Permissions | 978 (voir [annexe A2](../annexes/A2-permissions.md)) |
| Règles SoD | 37 incompatibilités + 70 règles d'exécution ([annexe A3](../annexes/A3-separation-des-taches.md)) |
| Règles de contrôle PCI | 81 ([annexe A4](../annexes/A4-regles-de-controle.md)) |
| Paramètres | 134 ([annexe A5](../annexes/A5-parametres.md)) |
| Schémas comptables | 36 ([annexe A6](../annexes/A6-schemas-comptables.md)) |
| Exigences tracées | 573 + 42 scénarios + 9 démonstrations ([matrice](../../traceability.md)) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
