# CLAUDE.md — D&D ERP

Integrated web ERP by D&D | Data&Development, first deployed for INALCA Algérie (meat cutting,
frozen vegetables, cold stores, HACCP, 3 shops, livestock trading). The product is **generic and
parameterised**: nothing INALCA-specific is hard-coded — it lives in parameter data and `seed/`.

Source of truth for scope: `docs/requirements/Cahier_des_charges_ERP_INALCA_Algerie_V2.2.pdf` and
`docs/requirements/exigences_inalca.csv` (573 requirements + SCE-001..042 + D01..D09, rebuilt by
`scripts/extract_requirements.py`). Build plan and status: `PROGRESS.md`, `docs/plans/phase-N.md`.

## Non-negotiable rules
1. **No limits anywhere**: no caps on users, items, companies, sites, lots, documents, roles, tree
   depth… No licensing/seat code. Every list is server-side paginated and indexed.
2. All modules delivered (incl. "optional" ones).
3. Internal controls (PCI) and SoD rules are **blocking system rules**, each with a nominal test and
   a "violation refused" test.
4. Validated documents are immutable (correct by reversal / credit note); audit log is hash-chained.
5. Dual unit of measure (pieces + real weight) end to end: `qty_primary` + `qty_secondary`.
6. Standard-first: thresholds, workflows, rates, formats, numbering are admin-screen parameters.
7. API-first: every business function is a documented REST endpoint (OpenAPI 3.1); the UI only
   consumes these APIs.
8. Security by design: least privilege, RBAC + scopes, MFA, encryption, no secrets in code.
9. Every requirement is linked to ≥1 automated test (see "Traceability").
10. Languages FR (default), AR (full RTL), EN. Reference currency DZD; EUR/USD with dated rates.

## Repository layout
```
backend/            Maven multi-module (Java 21, Spring Boot 3.5, Spring Modulith 1.4)
  pom.xml           parent: versions, Checkstyle, SpotBugs, security overrides, -Dquick, -Psecurity
  platform/         shared kernel (security, audit, workflow, numbering, i18n, parameters…)
  masterdata/       items, units, partners, logistics organisation, data governance
  app/              Spring Boot assembly (ErpApplication, application.yml, architecture tests)
  config/           checkstyle.xml, spotbugs-exclude.xml
ai/                 AI service (Python 3.12 FastAPI: forecasts, anomalies, invoice reading) — proposals only
frontend/           Angular 22 standalone + signals, Angular Material, ngx-translate, PWA
e2e/                Playwright scenarios (phase acceptance, D01-D09, SCE-xxx)
perf/               k6 load test (erp-load.js), token helper, volume seed for a TEST database
deploy/             docker-compose.yml, keycloak realm, postgres init, backup/ (scripts + image), helm/dd-erp
scripts/            extract_requirements.py, traceability.py, generate_keycloak_realm.py
docs/               requirements, adr/, plans/, ops/, user-guides/, manuel/, architecture.md, performance.md, traceability.md
```
Business modules are added as Maven modules **in the phase that delivers them** (ADR 0001).

## Commands
```bash
# Backend (needs Docker for Testcontainers)
cd backend && mvn -B verify                 # build + all tests + Checkstyle + SpotBugs
cd backend && mvn -B -Dquick verify         # skip static analysis
cd backend && mvn -B -Dquick -DskipTests install
cd backend && mvn -B -Psecurity verify      # OWASP Dependency-Check (NVD_API_KEY recommended)

# Frontend
cd frontend && npm ci && npx ng lint && npx ng test --watch=false && npx ng build
cd frontend && npx ng serve                 # http://localhost:4200 (API on :8080, Keycloak on :8180)

# Full stack (from repo root)
docker compose up -d --build --wait         # web :8081, API :8080, Keycloak :8180 (admin/admin)
cd e2e && npm ci && npx playwright test --trace off

# Traceability matrix
python3 scripts/traceability.py             # -> docs/traceability.md + docs/traceability.csv
python3 scripts/traceability.py --check-must  # phase 12 gate
python3 scripts/generate_keycloak_realm.py  # regenerate deploy/keycloak/dd-erp-realm.json

# Deployment and load test
helm lint --strict deploy/helm/dd-erp && helm template erp deploy/helm/dd-erp
eval "$(node perf/get-token.mjs)" && k6 run -e VUS=20 -e HOLD=2m perf/erp-load.js
```
Demo users: one per Annexe G role (`admin`, `secadmin`, `ku-finance`, `comptable`, `acheteur`,
`magasinier`, `resp-qualite`, `direction`, `auditeur`, …) plus `tresorier` (TREASURER, ADR 0009) and the
second users of the two-person rules `chef-comptable` (ACCOUNTANT) and `daf` (KEY_USER_FINANCE), and the
supplier-portal account `fournisseur-emb` (SUPPLIER_PORTAL, linked to F-EMB-001); stock/WMS duties: `magasinier`
picks, `chef-entrepot` controls and ships, `ku-qualite`/`resp-qualite` block and release lots, `cdg` validates
counts, `ku-stocks` imports the opening stock (`inventory.opening-stock`); O2C (ADR 0013): `commercial` enters
orders and runs the Corso register, `ku-commercial` approves discounts and validates the Z, `daf` releases credit
blocks and validates credit notes, `comptable` invoices, `tresorier` records receipts, `client-gros` is the
customer-portal account (C-GROS-001); production (ADR 0014): `planificateur` creates orders and runs the MRP,
`chef-atelier` (PRODUCTION_LEAD) launches and declares, `magasinier` issues lots, `cdg` validates BOMs and closes orders;
quality (ADR 0015): `technicien-cq` (QUALITY_TECHNICIAN) samples, measures and declares NCs, `resp-qualite` decides,
derogates and validates CAPA, `ku-qualite` gives the second release, `cdg` / `direction` approve scraps; maintenance
(ADR 0016): `resp-maintenance` (MAINTENANCE_MANAGER) converts requests, validates permits and contractor reports,
`technicien` diagnoses and executes, `magasinier` issues spare parts, `chef-atelier` accepts, `ku-maintenance` closes;
H2R (ADR 0017): `ku-rh` creates files, plans training and closes the leave year, `manager-rh` validates hires,
integrations, training payments, appraisals and payroll, `gest-paie` (PAYROLL_OFFICER) records variable elements and
computes, `tresorier` pays salaries and expense reports, `salarie` (EMPLOYEE, file M0001, unit PROD managed by
`chef-atelier`) uses leave, expense and payslip self-service, `comptable` checks expense reports, `secadmin` revokes access;
BI (ADR 0018): `cdg` administers KPIs, computes and freezes the history, `direction` / `daf` validate KPI changes;
integration (ADR 0019): `admin` declares interfaces and API clients and corrects rejected message content, `secadmin`
validates interfaces and activates API clients, the key users (`ku-stocks`, `ku-finance`, …) replay the messages of their
flows; AI assistant: `cdg` forecasts / analyses KPIs, `comptable` / `ku-finance` read supplier invoices;
password `DemoErp2026!` — demo only. Realm generated by `scripts/generate_keycloak_realm.py` (`ROLES`, `EXTRA_USERS`).

Sandbox notes (Claude Code cloud container): Maven Central may rate-limit; `~/.m2/settings.xml`
mirrors to `https://maven-central.storage-download.googleapis.com/maven2`. Image builds behind the
TLS proxy need `MAVEN_MIRROR_URL=<mirror> EXTRA_CA_FILE=/root/.ccr/ca-bundle.crt docker compose build`.
Start Docker with `dockerd &` if `docker info` fails.

## Backend conventions
- Base package `dz.dnd.erp.<module>`; one Spring Modulith application module per business domain.
  Public API in the module root package (or `@NamedInterface` packages); implementation in
  `..internal..` packages — other modules must not touch it (`ModularityTest` verifies).
  Platform exposes only the `api` and `persistence` named interfaces.
- **One PostgreSQL schema per module**, declared with a `ModuleSchema("<module>", order)` bean;
  migrations in `src/main/resources/db/migration/<module>/V<n>__*.sql`, applied by the platform
  `ModuleFlywayMigrator` (one history table per schema). Hibernate runs with `ddl-auto=validate`.
  Use `VARCHAR`, never `CHAR(n)` (Hibernate validation rejects `bpchar`). A module's migrations only
  touch its own schema: defaults for other modules go through the catalogue SPIs below.
- Module SPIs (platform `api`): `PermissionCatalog` (permissions `module:resource:action`),
  `ConfigurationCatalog` (default parameters and BLOCK/WARN/OFF control rules, created at start-up,
  never overwritten), `ImportHandler` (generic CSV/XLSX import, idempotent on a natural key),
  `SearchProvider` (global search).
- Platform services for business modules: `AccessControl.require("module:resource:action")` before any
  protected operation; `SegregationOfDuties.assertDistinct("RULE", preparer, validator)`;
  `AuditTrail.record(...)` on every state change (before/after); `NumberingService.next(...)` inside the
  document's transaction (gapless); `WorkflowService.start(...)` + listen to `WorkflowCompleted`;
  `ControlRules.enforce/enforceMax(code, company, ...)` for PCI thresholds; `Parameters` for values;
  `DocumentStore` for attachments; `Notifications` for users/roles/webhooks.
- Finance APIs for other modules: `Ledger` (`post(PostingRequest)` with the parameterised scheme of an
  event type — never hard-code accounts —, balances, open items, lettering, rates), `ClosingCheck` SPI
  (contribute a blocking control to the period closing), `TaxEngine` (dated rates, VAT, stamp duty),
  `BudgetControl` (availability, `commit`/`consume`/`cancel` of commitments, rule `BUDGET_EXCEEDED`).
  A module that needs a new posting event adds its scheme through a finance migration or the admin screen.
- Purchasing API: `PurchaseOrders` (read orders/invoices of a supplier, supplier confirmation) and
  `PurchasingEvents` (`GoodsReceived`, `ReceiptQualityDecided`, `InvoiceApproved`) — inventory (phase 4)
  creates stock from `GoodsReceived`; `ImportEvents.LandedCostsAllocated` carries landed unit costs.
- Inventory API (phase 4): `StockService` (FEFO `available`/`reserve`/`reserveAt`/`issue`, `receive`, `relocate`,
  lots) and `InventoryEvents` (`LotStatusChanged`, `PutawayRequired`); every valued movement is posted in the same
  transaction (closing control `INV_STOCK_EQUALS_LEDGER`, ADR 0012). Warehouse API: `WarehouseOrders` (pick list
  with FEFO reservation, cross-docking, cancel) and `WarehouseEvents.Shipped` (stock issued and `GOODS_ISSUE`
  posted — sales must not post the cost of goods again).
- Sales API (phase 5): `SalesOrders` (create/submit an order through the price, discount and credit controls,
  `unitPrice`), `SalesDeliveries` (delivery notes to route, proof of delivery for logistics), `CustomerAccounts`
  (catalogue, orders and invoices of a customer for the portal), `SalesEvents` (`DeliveryCreated`, `InvoicePosted`).
  Master data `PartnerOnboarding.propose(...)` creates a DRAFT partner (CRM conversion) validated by its data owner.
  Service bean names must be unique across modules (`@Service("salesOrderService")`, controllers likewise).
- Production API (phase 6): `ProductionPlans` (active BOM of an item, open orders, `reschedule`, `createFromPlan`) and
  `ProductionEvents`; outputs are received in `QUARANTINE` through `StockService.receive`, WIP is posted with
  `PRODUCTION_CONSUMPTION`/`PRODUCTION_OUTPUT`/`PRODUCTION_VARIANCE`; planning reads firm demand from
  `SalesOrders.openDemand` (ADR 0014). Livestock posts `LIVESTOCK_*` schemes and creates carcass lots by slaughter.
- Quality API (phase 7): `NonConformities.raise(...)` (system NC, isolates the lot); inventory publishes `LotQuality`
  (block / isolate / quarantine / approved scrap without inventory permissions — the quality workflows enforce their
  own duties) and the `LotReleaseGuard` SPI (quality refuses releases while an inspection is not accepted) and the
  `InventoryEvents.LotCreated` event (opens inspections). Cold chain uses `NonConformities` and `LotQuality` (ADR 0015).
- Maintenance (phase 8): spare parts through `StockService` (FEFO reservation at release, store issue posted with
  `MAINTENANCE_CONSUMPTION`), reorder and service requisitions through the purchasing API `PurchaseRequisitions`
  (system-proposed DRAFT, normal workflow) (ADR 0016).
- HR API (phase 9): `Employees` (employee view with cost centre, manager, RIB, CNAS number; `payable(company, month)`,
  `unpaidDays`, `byUsername`) — payroll and expenses never read HR tables; payroll posts `PAYROLL` / `PAYROLL_PAYMENT`
  and expenses `EXPENSE_REPORT` / `EXPENSE_PAYMENT` per employee with the employee id as partner of 42x/467 (ADR 0017).
  The hierarchical manager is the org unit's `manager_username` (approves leave, appraisals, expense reports).
- BI (phase 10): a module publishes its KPIs with a `KpiProvider` bean (platform `api`; `value`, `breakdown` by
  dimension, `details` with a `link` column; helpers in `KpiSupport`) computed on its own tables, without
  `AccessControl` (scheduled calls) — the `bi` module never reads business tables, it stores settings, snapshots,
  alerts and exports (ADR 0018, `docs/bi-data-model.md`). Confidential KPIs need `bi:confidential:admin` (not granted
  by `*:*:read`).
- Integration (phase 11): an inbound interface is an `InboundHandler` bean (platform `api`; every `ImportHandler` is
  also exposed as `import:<objectType>`) declared on a validated interface sheet — `POST /api/v1/integration/inbound/{code}`
  with `Idempotency-Key`; outbound interfaces subscribe to domain events (`module.Event`, `module.*`) captured by the
  integration module and delivered by signed HTTP POST with retries. External systems authenticate with `X-Api-Key`
  (platform `ApiKeyResolver` SPI, hashed keys, one technical role, expiry, quota, call log). Never store a secret
  on an interface: `secret_env` names an environment variable (ADR 0019).
- AI (phase 11): the Python service `ai/` (FastAPI, internal network, `ERP_AI_URL`) only proposes; the `ai` module
  stores suggestions applied by a user decision (forecast → KPI target change request through the BI API `BiKpis`,
  validated by another user). The assistant is optional: an unavailable service never blocks a business flow.
- Security and operations (phase 12, ADR 0020): roles flagged `mfa_required` need an OTP in Keycloak (conditional
  OTP flow) and the API refuses their tokens without a second factor (`MFA_REQUIRED`, `amr`/`acr` checked; API keys
  exempt); demo users of those roles share the demo-only TOTP secret `DemoErpOtpSecret2026` (`e2e/tests/helpers.ts`
  `totp()`, which waits for the next window when Keycloak refuses a reused code). `MFA_ROLES` of
  `generate_keycloak_realm.py` must equal `app_role.mfa_required` (`MfaRealmConsistencyIT`); `/me` hides the
  `MFA_REQUIRED` marker. Dated roles go through access requests validated by another user (`IAM_ACCESS_REQUEST`); logins and MFA
  refusals are journaled. Backups run outside the app (`deploy/backup/`, image `deploy/backup/Dockerfile`) and are
  reported with the key of an API client of technical role `BACKUP_AGENT` (`OPS_BACKUP_ENCRYPTED`, `OPS_BACKUP_RPO`);
  DR exercises, deployments (one row per start, downgrade refused) and reversibility exports (the only code that reads
  every module schema, two-person) live under `/api/v1/platform/operations|reversibility-exports`.
- Stock valuation and expiry (phase 12): every CUMP change is kept in `inventory.cost_history`; manual revaluation
  (`INV_REVALUATION`, `INV_REVALUATION_VARIANCE`) and dated valuations reconciled with stock accounts
  (`INV_VALUATION_RECONCILED`); lot creation rules `INV_LOT_*` apply to every receipt flow (a lot-managed item with a
  shelf life needs an expiry date); expiry corrections are two-person (`INV_EXPIRY_CHANGE`). Sales analyses are
  reconciled with class 70 before being frozen (`SAL_ANALYSIS_RECONCILED`). Dashboard layouts are configurable
  (`PUT /api/v1/bi/dashboards/{code}/cards`); integration monitoring keeps runs, incidents and hourly health.
- Deployment: Helm chart `deploy/helm/dd-erp` (no secret in values; `helm lint --strict` in CI job `deploy-lint`);
  images run as numeric non-root users; the web server CSP is rendered at start-up from `API_URL` / `OIDC_ISSUER`
  (`frontend/deploy/40-render-config.sh`, no inline script: `inlineCritical` is off). Load tests: `perf/erp-load.js`
  (k6, p95 thresholds as `-e` parameters, weekly workflow `perf.yml`), report `docs/performance.md`.
- Documentation (`docs/README.md`): controlled docs (`docs/ops/`, `docs/user-guides/`, `docs/manuel/`) carry a front
  matter (version, owner, author ≠ reviewer, review date) and a `## Historique` table whose last row is the version;
  every ADR has a `- Statut :` line; `CHANGELOG.md` has one entry per phase — `DocumentationTest` (app) enforces all of
  it, plus internal links, anchors and images. The detailed French manual `docs/manuel/` has technical chapters T01-T12,
  functional chapters F00-F12, demonstrations D01-D12 and annexes A1-A10 (generated by
  `scripts/generate_manual_annexes.py` against the DEV stack — do not edit by hand). Screenshots: `e2e/docs/capture.spec.ts`
  (`npx playwright test -c docs.config.ts`, → `docs/manuel/img/ecrans`) and `shot()` in E2E scenarios when
  `DOC_SHOTS_DIR=../docs/manuel/img/demo`. When a screen or a workflow changes, update its F / D chapter and recapture.
- GED: `GET /api/v1/platform/dms/register` (paginated document register of a company, `platform:dms:read`) feeds the
  `dms` screen; the shell switches to an overlay menu under 720 px (`layout/shell.ts`).
- External users (supplier portal `SUPPLIER_PORTAL`, customer portal `CUSTOMER_PORTAL`) have no internal permission:
  the portal module resolves their partner from an explicit account link and filters every call (ADR 0011, 0013).
- Master data API for other modules: `ItemCatalog` (`requireUsable`, `checkDualQuantity`, `convert`),
  `PartnerDirectory` (`requireUsable`, bank accounts with `changedAt` for anti-fraud),
  `LogisticsDirectory` (locations, zone kinds QUARANTINE / NC_ISOLATION…), `DualQuantity` record.
- Entities extend `AuditableEntity` / `CompanyScopedEntity` (UUID id, created/updated at/by,
  `@Version`), and declare `@Table(schema = "<module>")` (ArchUnit enforces it).
- No access to another module's tables: call its published API or listen to its events
  (Spring Modulith event publication registry = transactional outbox in `platform.event_publication`).
- Money/weights: `BigDecimal` only (DZD scale 2, unit prices scale 4, quantities scale 3);
  `double/float` are forbidden by ArchUnit. `java.time` only (no `Date`/`Calendar`).
- Business errors: `throw new BusinessException("PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED", args…)`; add
  `error.<CODE>` to `i18n/<module>_messages{,_fr,_ar,_en}.properties` and the basename to
  `spring.messages.basename`. Responses are RFC 9457 problem details with a `code` property.
- REST controllers live in `..web..` packages, under `/api/v1/<module>/…`, tagged for OpenAPI.
- Constructor injection only. Code and comments in English; UI labels FR/AR/EN.
- Style: 2-space indent, 120 columns, no wildcard imports (Checkstyle `config/checkstyle.xml`).
- Security: stateless JWT resource server (Keycloak). Issuer = public Keycloak URL, JWKs fetched
  through `OIDC_JWK_SET_URI`; audience `dd-erp-api` required. Keycloak's technical roles
  (`offline_access`, `uma_authorization`, `default-roles-*`) are ignored.

## Frontend conventions
- Standalone components, signals, `ChangeDetectionStrategy.OnPush`, selector prefix `erp-`.
- One lazily loaded route file per domain: `src/app/features/<domain>/<domain>.routes.ts`;
  navigation catalogue in `src/app/features/domains.ts`.
- Runtime config from `/config.json` (rendered by the nginx container from env vars).
- All labels through ngx-translate: `public/i18n/{fr,ar,en}.json` must keep identical keys
  (`translations.spec.ts` checks). Arabic sets `<html dir="rtl">` (`LanguageService`).
- API calls go through `ApiClient` (`core/api/api-client.ts`, typed, `Page<T>`) and `apiInterceptor`
  (bearer token + `Accept-Language`). Errors: `Notify.error(e)` shows the translated problem detail.
- Lists use `shared/data-table.ts` (server-side page/sort; pass `fetch` and a `reloadKey`); bounded
  report results (balances, schedules, statements) use `shared/simple-table.ts`; feature tabs use
  `shared/tab-nav.ts` (`base`, `prefix`, `tabs`).
- Current company: `CompanyContext` (selector in the toolbar). Use `data-testid` attributes for E2E.

## Tests
- Module integration tests extend a base class (`PlatformIntegrationTest`, `MasterdataIntegrationTest`,
  `PurchasingIntegrationTest` — published in the purchasing test-jar with P2P fixtures for downstream modules —,
  `InventoryIntegrationTest` — inventory test-jar: company with cold-store/shop warehouses, receipts —,
  `SalesIntegrationTest` — sales test-jar: price list, stock, customers, ship/sign helpers, `bothDutiesRole(...)` for
  execution-SoD violation tests —, `HrIntegrationTest` — hr test-jar: organisation, positions, active employees):
  one shared Spring context and PostgreSQL container per module. Use `TestUsers.as(username, roles…)`
  (SSO roles imported through SoD at first use) and `unique(prefix)` names: the database is shared.
- `@Requirement` is repeatable: one annotation for fully covered IDs, another with `partial = true`.
- Demo data: `seed/sql/V<n>__*.sql` (fictitious INALCA data) is packaged under `classpath:seed` and
  applied after module migrations only when `erp.seed.locations` is set (docker-compose DEV default;
  `DemoSeedIT` validates it). Never reference seed IDs from production code.
- Requirement ID lookup: `docs/requirements/INDEX.md` (EXT objects × 3 aspects, SCE, D).

## Traceability (rule 9)
- Java: annotate tests with `@Requirement("FIN-001")` or `@Requirement(value = {"EXT-0416"}, partial = true)`
  (`dz.dnd.erp.testsupport.Requirement`, from the platform test-jar).
- Playwright / Vitest: put tags in the title: `test('[SCE-003] …')`; prefix `~` for partial
  coverage: `[~DSI-163]`.
- A requirement is **PASS** (and `STD` in `docs/traceability.csv`) only when a non-partial linked
  test is green; otherwise PARTIAL / FAIL / NOT_RUN / NOT_COVERED. Never mark a test complete if it
  only proves part of the requirement.

## Working agreement
- Work phase by phase (see `PROGRESS.md`); write `docs/plans/phase-N.md` first; never start the next
  phase before the acceptance criteria are green.
- Ambiguity → choose the most parameterisable option, record it in `docs/adr/`, continue.
- After each phase: update `CLAUDE.md`, `PROGRESS.md`, run `scripts/traceability.py`, export
  OpenAPI to `docs/api/`, commit.
