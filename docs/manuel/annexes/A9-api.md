---
title: Annexe A9 — Catalogue des API REST
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A9 — Catalogue des API REST

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la description OpenAPI. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

609 chemins et 706 opérations décrits en OpenAPI 3.1.0 (`docs/api/dd-erp-openapi.json`, servi en direct par `/v3/api-docs` et l'interface Swagger `/swagger-ui.html`). Toutes les opérations (sauf `/api/v1/platform/public/info`) exigent un jeton OIDC (audience `dd-erp-api`) ou une clé d'API (`X-Api-Key`) ; les listes sont paginées (`page`, `size`, `sort`).

| Module | Opérations |
|---|---|
| `ai` | 8 |
| `assets` | 13 |
| `bi` | 19 |
| `budget` | 9 |
| `coldchain` | 8 |
| `consolidation` | 9 |
| `crm` | 9 |
| `customerportal` | 11 |
| `expenses` | 10 |
| `finance` | 39 |
| `hr` | 47 |
| `importtransit` | 12 |
| `integration` | 27 |
| `inventory` | 43 |
| `livestock` | 11 |
| `logistics` | 13 |
| `maintenance` | 46 |
| `masterdata` | 33 |
| `payroll` | 10 |
| `planning` | 8 |
| `platform` | 115 |
| `pos` | 8 |
| `production` | 22 |
| `purchasing` | 35 |
| `quality` | 46 |
| `sales` | 40 |
| `supplierportal` | 12 |
| `tax` | 7 |
| `treasury` | 18 |
| `warehouse` | 18 |

## `ai`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/ai/companies/{companyId}/invoice-extraction` | Propose the fields of a supplier invoice read from its PDF |
| POST | `/api/v1/ai/companies/{companyId}/kpis/{code}/anomalies` | Propose the unusual values of a KPI history |
| POST | `/api/v1/ai/companies/{companyId}/kpis/{code}/forecast` | Propose a forecast of a KPI from its monthly history |
| GET | `/api/v1/ai/companies/{companyId}/suggestions` | Proposals of the assistant |
| GET | `/api/v1/ai/status` | Availability of the AI service |
| GET | `/api/v1/ai/suggestions/{id}` | A proposal with its result |
| POST | `/api/v1/ai/suggestions/{id}/accept` | Accept a proposal (forecast: KPI target change request validated by another user) |
| POST | `/api/v1/ai/suggestions/{id}/reject` | Reject a proposal |

## `assets`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/assets/assets/{id}` | asset |
| POST | `/api/v1/assets/assets/{id}/activate` | Commission an asset (another user than the creator): schedule and optional acquisition |
| POST | `/api/v1/assets/assets/{id}/disposal` | requestDisposal |
| POST | `/api/v1/assets/assets/{id}/disposal/validate` | validateDisposal |
| POST | `/api/v1/assets/assets/{id}/transfer` | transfer |
| GET | `/api/v1/assets/categories` | categories |
| PUT | `/api/v1/assets/categories/{code}` | saveCategory |
| POST | `/api/v1/assets/companies/{companyId}/assets` | create_10 |
| POST | `/api/v1/assets/companies/{companyId}/depreciation-runs` | Post pending depreciation up to a date (idempotent) |
| POST | `/api/v1/assets/companies/{companyId}/inventory-campaigns` | openCampaign_1 |
| GET | `/api/v1/assets/companies/{companyId}/register` | register_1 |
| POST | `/api/v1/assets/inventory-campaigns/{id}/close` | close_7 |
| POST | `/api/v1/assets/inventory-campaigns/{id}/scans` | scan |

## `bi`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/bi/alerts/{id}/acknowledgement` | Acknowledgement of a KPI alert with the analysis / action taken |
| POST | `/api/v1/bi/changes/{id}/decision` | Approval or rejection of a KPI parameter change, never by the requester |
| GET | `/api/v1/bi/companies/{companyId}/alerts` | alerts_1 |
| GET | `/api/v1/bi/companies/{companyId}/changes` | changes |
| GET | `/api/v1/bi/companies/{companyId}/dashboards/{code}` | Cards of a dashboard for a month (value, level against thresholds, 12-month trend, alert) |
| GET | `/api/v1/bi/companies/{companyId}/exports` | exports_2 |
| GET | `/api/v1/bi/companies/{companyId}/kpis` | KPI parameters of the company (thresholds, target, confidentiality, owner) |
| GET | `/api/v1/bi/companies/{companyId}/kpis/{code}` | Drill-down: filtered value, breakdown by dimension, monthly history |
| POST | `/api/v1/bi/companies/{companyId}/kpis/{code}/changes` | Change request of a KPI's parameters (applied after validation by another user) |
| GET | `/api/v1/bi/companies/{companyId}/kpis/{code}/details` | Source documents of a KPI value (last drill-down level), paginated |
| POST | `/api/v1/bi/companies/{companyId}/kpis/{code}/export` | Controlled export (right, purpose for confidential KPIs, watermark, log) |
| POST | `/api/v1/bi/companies/{companyId}/snapshots` | Computes the monthly snapshots (one KPI or all), backfill included |
| POST | `/api/v1/bi/companies/{companyId}/snapshots/freeze` | Freezes the history of an ended month |
| GET | `/api/v1/bi/companies/{companyId}/snapshots/verification` | Snapshots whose fingerprint no longer matches their value (should be empty) |
| GET | `/api/v1/bi/dashboards` | Dashboards the user may read |
| GET | `/api/v1/bi/dashboards/{code}/cards` | dashboardCards |
| PUT | `/api/v1/bi/dashboards/{code}/cards` | Configure the cards of a dashboard (KPIs, order, default drill-down dimension) |
| GET | `/api/v1/bi/feed/companies/{companyId}/kpis` | BI connector: KPI dimension (Power BI, read-only) |
| GET | `/api/v1/bi/feed/companies/{companyId}/snapshots` | BI connector: monthly KPI facts, paginated, incremental from a period |

## `budget`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/budget/companies/{companyId}/availability` | availability |
| GET | `/api/v1/budget/companies/{companyId}/budget-vs-actual` | budgetVsActual |
| POST | `/api/v1/budget/companies/{companyId}/overrides` | requestOverride_1 |
| GET | `/api/v1/budget/companies/{companyId}/versions` | versions |
| POST | `/api/v1/budget/companies/{companyId}/versions` | create_9 |
| POST | `/api/v1/budget/overrides/{id}/decision` | decide_2 |
| POST | `/api/v1/budget/versions/{id}/approve` | Approve a submitted version (another user than the preparer); it becomes the reference |
| PUT | `/api/v1/budget/versions/{id}/lines` | saveLines |
| POST | `/api/v1/budget/versions/{id}/submit` | submit_6 |

## `coldchain`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/coldchain/companies/{companyId}/excursions` | excursions |
| GET | `/api/v1/coldchain/companies/{companyId}/sensors` | sensors |
| POST | `/api/v1/coldchain/companies/{companyId}/sensors` | addSensor |
| GET | `/api/v1/coldchain/excursions/{id}` | excursion |
| POST | `/api/v1/coldchain/excursions/{id}/acknowledge` | Acknowledgement by quality once ended, with a motivated decision on the product |
| GET | `/api/v1/coldchain/sensors/{id}` | sensor |
| GET | `/api/v1/coldchain/sensors/{id}/daily` | daily |
| POST | `/api/v1/coldchain/sensors/{id}/readings` | Reading (IoT gateway or manual round); out of range beyond the tolerance confirms an excursion |

## `consolidation`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/consolidation/perimeters` | perimeters |
| POST | `/api/v1/consolidation/perimeters` | create_8 |
| POST | `/api/v1/consolidation/perimeters/{id}/elimination-rules` | rule |
| POST | `/api/v1/consolidation/perimeters/{id}/intercompany-partners` | icPartner |
| PUT | `/api/v1/consolidation/perimeters/{id}/members/{companyId}` | member |
| GET | `/api/v1/consolidation/perimeters/{id}/runs` | runs_3 |
| POST | `/api/v1/consolidation/perimeters/{id}/runs` | Run a consolidation for a period (stored, never overwritten) |
| GET | `/api/v1/consolidation/runs/{runId}` | summary |
| GET | `/api/v1/consolidation/runs/{runId}/export` | export_5 |

## `crm`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/crm/activities/mine` | myActivities |
| POST | `/api/v1/crm/activities/{id}/done` | done |
| GET | `/api/v1/crm/companies/{companyId}/opportunities` | list_4 |
| POST | `/api/v1/crm/companies/{companyId}/opportunities` | create_7 |
| GET | `/api/v1/crm/companies/{companyId}/pipeline` | pipeline |
| GET | `/api/v1/crm/opportunities/{id}` | get_7 |
| POST | `/api/v1/crm/opportunities/{id}/activities` | activity |
| POST | `/api/v1/crm/opportunities/{id}/convert` | Convert into a customer (draft partner validated by the data owner); the opportunity is won |
| POST | `/api/v1/crm/opportunities/{id}/stage` | stage |

## `customerportal`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/customerportal/accounts/{username}/revoke` | revoke_3 |
| GET | `/api/v1/customerportal/companies/{companyId}/accounts` | accounts_1 |
| POST | `/api/v1/customerportal/companies/{companyId}/accounts` | grant_1 |
| GET | `/api/v1/customerportal/me` | profile |
| GET | `/api/v1/customerportal/me/catalogue` | catalogue |
| GET | `/api/v1/customerportal/me/invoices` | invoices_3 |
| GET | `/api/v1/customerportal/me/orders` | orders_4 |
| POST | `/api/v1/customerportal/me/orders` | place |
| GET | `/api/v1/customerportal/me/orders/{id}` | order_5 |
| GET | `/api/v1/customerportal/me/price` | price_1 |
| GET | `/api/v1/customerportal/me/statement` | statement_1 |

## `expenses`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/expenses/companies/{companyId}/reports` | list_3 |
| POST | `/api/v1/expenses/companies/{companyId}/reports` | create_6 |
| GET | `/api/v1/expenses/reports/{id}` | get_6 |
| POST | `/api/v1/expenses/reports/{id}/approval` | Approval by the manager, never by the requester |
| POST | `/api/v1/expenses/reports/{id}/control` | Accounting control and posting |
| POST | `/api/v1/expenses/reports/{id}/lines` | line |
| DELETE | `/api/v1/expenses/reports/{id}/lines/{lineId}` | removeLine |
| POST | `/api/v1/expenses/reports/{id}/lines/{lineId}/receipt` | receipt |
| POST | `/api/v1/expenses/reports/{id}/payment` | Reimbursement by treasury, another user than the approver and the controller |
| POST | `/api/v1/expenses/reports/{id}/submit` | Submission: receipts and over-limit justifications mandatory |

## `finance`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/finance/accounts` | accounts |
| POST | `/api/v1/finance/accounts` | createAccount |
| POST | `/api/v1/finance/analytic/allocation-keys` | key |
| POST | `/api/v1/finance/analytic/axes` | axis |
| GET | `/api/v1/finance/analytic/values` | values |
| POST | `/api/v1/finance/analytic/values` | value |
| GET | `/api/v1/finance/closing-runs` | runs_5 |
| GET | `/api/v1/finance/entries` | entries |
| POST | `/api/v1/finance/entries` | Manual entry (draft; validated by another accountant) |
| DELETE | `/api/v1/finance/entries/{id}` | delete |
| GET | `/api/v1/finance/entries/{id}` | entry |
| PUT | `/api/v1/finance/entries/{id}` | update_3 |
| GET | `/api/v1/finance/entries/{id}/history` | History of an entry: creation, draft updates (before / after), validation and number, reversal |
| POST | `/api/v1/finance/entries/{id}/reverse` | Reversal of a validated entry (validated entries are immutable) |
| POST | `/api/v1/finance/entries/{id}/validate` | validate_6 |
| PUT | `/api/v1/finance/exchange-rates` | rate |
| POST | `/api/v1/finance/fiscal-years` | openYear |
| POST | `/api/v1/finance/fiscal-years/{id}/close` | closeYear_1 |
| GET | `/api/v1/finance/history/{entityType}/{entityId}` | History of a finance object (Period, Journal, Lettering, AnalyticAxis, AnalyticValue, AllocationKey, Account, PostingScheme, FiscalYear, ExchangeRate) |
| GET | `/api/v1/finance/journals` | journals |
| PUT | `/api/v1/finance/journals` | configureJournal |
| POST | `/api/v1/finance/lettering` | letter |
| POST | `/api/v1/finance/lettering/auto` | autoLetter |
| POST | `/api/v1/finance/lettering/{code}/cancel` | Cancel a lettering with a reason (items open again; past aged balances unchanged) |
| GET | `/api/v1/finance/open-items` | openItems |
| GET | `/api/v1/finance/periods` | periods |
| POST | `/api/v1/finance/periods/{id}/close` | Run the closing check-list and close the period when no blocking control fails |
| POST | `/api/v1/finance/periods/{id}/close-module` | closeModule |
| POST | `/api/v1/finance/periods/{id}/reopen` | reopen |
| GET | `/api/v1/finance/posting-schemes` | schemes |
| PUT | `/api/v1/finance/posting-schemes/{eventType}` | saveScheme |
| GET | `/api/v1/finance/reports/aged-balance` | agedBalance |
| GET | `/api/v1/finance/reports/auxiliary-balance` | auxiliaryBalance |
| GET | `/api/v1/finance/reports/cash-flow` | cashFlow |
| GET | `/api/v1/finance/reports/general-ledger` | generalLedger |
| GET | `/api/v1/finance/reports/journal` | journal |
| GET | `/api/v1/finance/reports/statement` | SCF statements: BALANCE_ASSETS, BALANCE_LIABILITIES, INCOME |
| GET | `/api/v1/finance/reports/trial-balance` | trialBalance |
| POST | `/api/v1/finance/setup/initialise` | SCF chart, default journals, fiscal year and cost-centre axis for a company |

## `hr`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/hr/campaigns/{id}` | campaign |
| POST | `/api/v1/hr/campaigns/{id}/calibration` | Calibration review of the scores by HR (PCI 4) |
| POST | `/api/v1/hr/campaigns/{id}/envelope` | Raise envelope validated outside the evaluators; raises applied (PCI 4) |
| POST | `/api/v1/hr/campaigns/{id}/evaluations` | evaluate_1 |
| GET | `/api/v1/hr/companies/{companyId}/authorizations/expiring` | expiring_1 |
| GET | `/api/v1/hr/companies/{companyId}/campaigns` | campaigns_1 |
| POST | `/api/v1/hr/companies/{companyId}/campaigns` | openCampaign |
| GET | `/api/v1/hr/companies/{companyId}/employees` | employees |
| POST | `/api/v1/hr/companies/{companyId}/employees` | createEmployee |
| POST | `/api/v1/hr/companies/{companyId}/grades` | grade |
| GET | `/api/v1/hr/companies/{companyId}/hiring` | hiring |
| POST | `/api/v1/hr/companies/{companyId}/hiring` | Hiring request within the headcount plan (PCI 0) |
| GET | `/api/v1/hr/companies/{companyId}/leave` | leaveRequests |
| POST | `/api/v1/hr/companies/{companyId}/leave/close-year` | Year-end carry-over of the remaining balances (capped) |
| GET | `/api/v1/hr/companies/{companyId}/leave/to-decide` | toDecide |
| GET | `/api/v1/hr/companies/{companyId}/me` | Self-service: my file, leave balance and requests |
| POST | `/api/v1/hr/companies/{companyId}/org-units` | unit |
| GET | `/api/v1/hr/companies/{companyId}/organisation` | organisation |
| POST | `/api/v1/hr/companies/{companyId}/positions` | position |
| GET | `/api/v1/hr/companies/{companyId}/report` | report_1 |
| POST | `/api/v1/hr/companies/{companyId}/skills` | skill |
| GET | `/api/v1/hr/companies/{companyId}/training` | training |
| POST | `/api/v1/hr/companies/{companyId}/training-sessions` | session |
| GET | `/api/v1/hr/employees/{id}` | employee |
| POST | `/api/v1/hr/employees/{id}/absences` | absence |
| POST | `/api/v1/hr/employees/{id}/access-revocation` | Revocation of the accesses by the security administration only (PCI 5) |
| POST | `/api/v1/hr/employees/{id}/assignment` | assignment |
| POST | `/api/v1/hr/employees/{id}/discharge` | discharge |
| POST | `/api/v1/hr/employees/{id}/documents` | attach_1 |
| POST | `/api/v1/hr/employees/{id}/exit` | Exit and final settlement (STC); the security administration is notified |
| POST | `/api/v1/hr/employees/{id}/exit/close` | closeExit |
| POST | `/api/v1/hr/employees/{id}/file` | file |
| GET | `/api/v1/hr/employees/{id}/gaps` | Skills required by the position vs held (SCE-035) |
| POST | `/api/v1/hr/employees/{id}/integration` | Entry into payroll: complete legal file, another user than the creator (PCI 1) |
| GET | `/api/v1/hr/employees/{id}/leave` | leave |
| POST | `/api/v1/hr/employees/{id}/leave` | requestLeave |
| POST | `/api/v1/hr/employees/{id}/skills` | assess |
| POST | `/api/v1/hr/hiring/{id}/decision` | HR decision, never by the requester; out-of-grid salary needs a motivated derogation |
| POST | `/api/v1/hr/leave/{id}/decision` | Approval by the manager of the unit or HR, never by the requester |
| POST | `/api/v1/hr/positions/{id}/headcount` | headcount |
| POST | `/api/v1/hr/positions/{id}/skills` | requireSkill |
| POST | `/api/v1/hr/training-needs` | need |
| GET | `/api/v1/hr/training-sessions/{id}` | getSession |
| POST | `/api/v1/hr/training-sessions/{id}/attendance` | attendance |
| POST | `/api/v1/hr/training-sessions/{id}/cold-evaluation` | cold |
| POST | `/api/v1/hr/training-sessions/{id}/documents` | sessionDocument |
| POST | `/api/v1/hr/training-sessions/{id}/payment` | Provider payment: attendance sheet, budget, another user than the organiser (PCI 3) |

## `importtransit`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/importtransit/companies/{companyId}/files` | files |
| POST | `/api/v1/importtransit/companies/{companyId}/files` | create_4 |
| GET | `/api/v1/importtransit/files/{id}` | file_1 |
| POST | `/api/v1/importtransit/files/{id}/clearance` | Customs clearance (domiciliation and mandatory documents controlled) |
| POST | `/api/v1/importtransit/files/{id}/close` | Close the file: allocate and capitalise landed costs |
| POST | `/api/v1/importtransit/files/{id}/costs` | cost |
| POST | `/api/v1/importtransit/files/{id}/documents` | document |
| POST | `/api/v1/importtransit/files/{id}/domiciliation` | domiciliate |
| GET | `/api/v1/importtransit/files/{id}/exchange-difference` | exchange |
| POST | `/api/v1/importtransit/files/{id}/shipments` | shipment |
| GET | `/api/v1/importtransit/incoterms` | incoterms |
| POST | `/api/v1/importtransit/shipments/{id}/arrival` | arrival |

## `integration`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/integration/api-clients` | API clients |
| POST | `/api/v1/integration/api-clients` | Create an API client (PENDING; the key is shown once) |
| GET | `/api/v1/integration/api-clients/{id}` | API client |
| POST | `/api/v1/integration/api-clients/{id}/approve` | Activate an API client (SoD INT_API_CLIENT) |
| GET | `/api/v1/integration/api-clients/{id}/calls` | Call log of an API client |
| POST | `/api/v1/integration/api-clients/{id}/revoke` | Revoke an API client |
| POST | `/api/v1/integration/api-clients/{id}/rotate` | New key for an API client (the previous key stops working; shown once) |
| GET | `/api/v1/integration/handlers` | Business handlers available for inbound interfaces (imports, business APIs) |
| POST | `/api/v1/integration/inbound/{code}` | Inbound message of an interface (idempotent with the Idempotency-Key header); 422 when the business processing fails (the message is kept in the replay console) |
| GET | `/api/v1/integration/incidents` | Interface incidents (failures, dead messages, blocked messages, silent interfaces) |
| GET | `/api/v1/integration/interfaces` | Interface sheets (Annexe B) |
| POST | `/api/v1/integration/interfaces` | Create an interface (PENDING until validated by another user) |
| GET | `/api/v1/integration/interfaces/{id}` | Sheet of an interface |
| PUT | `/api/v1/integration/interfaces/{id}` | Change an interface (back to PENDING until validated by another user) |
| POST | `/api/v1/integration/interfaces/{id}/deactivate` | Deactivate an interface (traffic refused / no longer produced) |
| POST | `/api/v1/integration/interfaces/{id}/validate` | Validate an interface sheet (SoD INT_INTERFACE_CHANGE) |
| GET | `/api/v1/integration/messages` | Message journal |
| POST | `/api/v1/integration/messages/replay` | Replay several messages (each result reported) |
| GET | `/api/v1/integration/messages/{id}` | Message with its content, history and incidents |
| POST | `/api/v1/integration/messages/{id}/discard` | Discard a message (motivated) |
| PUT | `/api/v1/integration/messages/{id}/payload` | Correct the content of a FAILED or DEAD message (motivated, replayed by another user) |
| POST | `/api/v1/integration/messages/{id}/replay` | Replay a FAILED or DEAD message |
| GET | `/api/v1/integration/monitoring` | Health board of the interfaces and API clients |
| GET | `/api/v1/integration/monitoring/health/{interfaceCode}` | Hourly health history of an interface |
| GET | `/api/v1/integration/monitoring/incidents` | Incident history (open and resolved) with duration |
| POST | `/api/v1/integration/monitoring/run` | Run the detection and the due deliveries now |
| GET | `/api/v1/integration/monitoring/runs` | Log of the supervision passes |

## `inventory`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/inventory/companies/{companyId}/available` | Allocatable stock of an item in FEFO order |
| GET | `/api/v1/inventory/companies/{companyId}/counts` | counts |
| POST | `/api/v1/inventory/companies/{companyId}/counts` | openCount |
| GET | `/api/v1/inventory/companies/{companyId}/expiring` | expiring |
| GET | `/api/v1/inventory/companies/{companyId}/expiry-events` | expiryEvents |
| POST | `/api/v1/inventory/companies/{companyId}/expiry-events/run` | Run the expiry job now (alerts, expiries, automatic block) |
| POST | `/api/v1/inventory/companies/{companyId}/issues` | Issue a lot to a cost centre (consumption, posted) |
| GET | `/api/v1/inventory/companies/{companyId}/items/{itemId}/cost-history` | costHistory |
| GET | `/api/v1/inventory/companies/{companyId}/locations/by-code` | Resolve a scanned or typed location code |
| GET | `/api/v1/inventory/companies/{companyId}/lots` | lots |
| GET | `/api/v1/inventory/companies/{companyId}/movements` | movements |
| POST | `/api/v1/inventory/companies/{companyId}/relocations` | relocate |
| GET | `/api/v1/inventory/companies/{companyId}/revaluations` | revaluations |
| POST | `/api/v1/inventory/companies/{companyId}/revaluations` | Request a revaluation of the average cost of an item (validated by another user) |
| GET | `/api/v1/inventory/companies/{companyId}/stock` | stock |
| GET | `/api/v1/inventory/companies/{companyId}/transfers` | transfers |
| POST | `/api/v1/inventory/companies/{companyId}/transfers` | createTransfer |
| GET | `/api/v1/inventory/companies/{companyId}/valuation` | valuation |
| GET | `/api/v1/inventory/companies/{companyId}/valuation/accounts` | Stock value per stock account compared with the ledger |
| GET | `/api/v1/inventory/companies/{companyId}/valuations` | valuations |
| POST | `/api/v1/inventory/companies/{companyId}/valuations` | Value the stock now and reconcile it with the stock accounts |
| GET | `/api/v1/inventory/counts/{id}` | count |
| POST | `/api/v1/inventory/counts/{id}/entries` | Counted quantities (idempotent on the client reference, for offline mobile sync) |
| POST | `/api/v1/inventory/counts/{id}/validate` | validateCount |
| POST | `/api/v1/inventory/expiry-changes/{id}/approve` | approveExpiryChange |
| POST | `/api/v1/inventory/expiry-changes/{id}/reject` | rejectExpiryChange |
| GET | `/api/v1/inventory/lots/{id}` | Lot traceability: origin, movements, stock, downstream documents |
| POST | `/api/v1/inventory/lots/{id}/block` | block_2 |
| POST | `/api/v1/inventory/lots/{id}/non-conforming` | nonConforming |
| POST | `/api/v1/inventory/lots/{id}/release` | Release validation (two distinct quality validators) |
| POST | `/api/v1/inventory/lots/{id}/scrap` | scrap |
| GET | `/api/v1/inventory/lots/{lotId}/expiry-changes` | expiryChanges |
| POST | `/api/v1/inventory/lots/{lotId}/expiry-changes` | Request a correction of the expiry date of a lot (validated by another quality user) |
| GET | `/api/v1/inventory/lots/{lotId}/expiry-history` | lotExpiryHistory |
| GET | `/api/v1/inventory/revaluations/{id}` | revaluation |
| POST | `/api/v1/inventory/revaluations/{id}/approve` | approveRevaluation |
| POST | `/api/v1/inventory/revaluations/{id}/reject` | rejectRevaluation |
| GET | `/api/v1/inventory/transfers/{id}` | transfer_2 |
| POST | `/api/v1/inventory/transfers/{id}/receive` | receiveTransfer |
| POST | `/api/v1/inventory/transfers/{id}/ship` | ship_1 |
| GET | `/api/v1/inventory/valuations/{id}` | valuationRun |
| GET | `/api/v1/inventory/valuations/{id}/lines` | valuationLines |
| POST | `/api/v1/inventory/valuations/{id}/validate` | Validate a reconciled valuation (another user than the one who ran it) |

## `livestock`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/livestock/animals/{id}` | animal |
| POST | `/api/v1/livestock/animals/{id}/death` | death |
| POST | `/api/v1/livestock/animals/{id}/inspections` | inspect |
| POST | `/api/v1/livestock/animals/{id}/weighings` | weigh |
| GET | `/api/v1/livestock/companies/{companyId}/animals` | animals |
| GET | `/api/v1/livestock/companies/{companyId}/pens` | pens |
| POST | `/api/v1/livestock/companies/{companyId}/pens` | addPen |
| POST | `/api/v1/livestock/companies/{companyId}/purchases` | Purchase of live animals (health certificate, tags, live weight price) |
| POST | `/api/v1/livestock/companies/{companyId}/sales` | sell_1 |
| GET | `/api/v1/livestock/companies/{companyId}/slaughters` | slaughters |
| POST | `/api/v1/livestock/companies/{companyId}/slaughters` | Slaughter batch: ante-mortem control, carcass lot in stock, carcass yield |

## `logistics`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/logistics/companies/{companyId}/drivers` | driver |
| GET | `/api/v1/logistics/companies/{companyId}/fleet` | fleet |
| GET | `/api/v1/logistics/companies/{companyId}/to-route` | toRoute |
| GET | `/api/v1/logistics/companies/{companyId}/trips` | list_2 |
| POST | `/api/v1/logistics/companies/{companyId}/trips` | plan |
| POST | `/api/v1/logistics/companies/{companyId}/vehicles` | vehicle |
| POST | `/api/v1/logistics/stops/{id}/deliver` | deliver |
| POST | `/api/v1/logistics/stops/{id}/fail` | fail |
| GET | `/api/v1/logistics/trips/{id}` | get_5 |
| POST | `/api/v1/logistics/trips/{id}/acknowledge-excursion` | acknowledge |
| POST | `/api/v1/logistics/trips/{id}/close` | close_4 |
| POST | `/api/v1/logistics/trips/{id}/depart` | depart |
| POST | `/api/v1/logistics/trips/{id}/temperatures` | temperature |

## `maintenance`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/maintenance/companies/{companyId}/contracts` | contracts_1 |
| POST | `/api/v1/maintenance/companies/{companyId}/contracts` | New contractor contract (DRAFT), validated by another user |
| GET | `/api/v1/maintenance/companies/{companyId}/costs` | costs |
| GET | `/api/v1/maintenance/companies/{companyId}/equipment` | tree |
| POST | `/api/v1/maintenance/companies/{companyId}/equipment` | createEquipment |
| GET | `/api/v1/maintenance/companies/{companyId}/kpis` | kpis_1 |
| GET | `/api/v1/maintenance/companies/{companyId}/planning` | planning |
| GET | `/api/v1/maintenance/companies/{companyId}/plans` | plans_1 |
| POST | `/api/v1/maintenance/companies/{companyId}/plans` | createPlan_1 |
| POST | `/api/v1/maintenance/companies/{companyId}/plans/generate` | Generate the calendar preventive work orders due within the horizon (idempotent) |
| GET | `/api/v1/maintenance/companies/{companyId}/reliability` | MTBF, MTTR and availability per equipment (PCI 7) |
| GET | `/api/v1/maintenance/companies/{companyId}/requests` | requests |
| POST | `/api/v1/maintenance/companies/{companyId}/requests` | Intervention request with criticality (PCI 0) |
| POST | `/api/v1/maintenance/companies/{companyId}/spare-parts` | reorderPoint |
| GET | `/api/v1/maintenance/companies/{companyId}/stop-register` | Planned and unplanned stops over a period with durations per equipment and cause |
| GET | `/api/v1/maintenance/companies/{companyId}/stops` | stops |
| POST | `/api/v1/maintenance/companies/{companyId}/stops` | Planned stop of an equipment, approved by production |
| GET | `/api/v1/maintenance/companies/{companyId}/workorders` | list_6 |
| GET | `/api/v1/maintenance/contracts/{id}` | Contract with covered equipment, consumption, remaining ceiling and services against the SLA |
| POST | `/api/v1/maintenance/contracts/{id}/terminate` | terminateContract |
| POST | `/api/v1/maintenance/contracts/{id}/validate` | validateContract_1 |
| POST | `/api/v1/maintenance/counters/{id}/readings` | Counter reading (never decreasing); counter plans at their threshold generate their OT |
| GET | `/api/v1/maintenance/equipment/{id}` | Equipment sheet with counters, plans and intervention history |
| POST | `/api/v1/maintenance/equipment/{id}/counters` | addCounter |
| POST | `/api/v1/maintenance/equipment/{id}/criticality` | criticality |
| POST | `/api/v1/maintenance/externals/{id}/report` | externalReport |
| POST | `/api/v1/maintenance/externals/{id}/validate` | Contractor report validated by maintenance management (PCI 4) |
| POST | `/api/v1/maintenance/requests/{id}/convert` | Turn a request into a work order: another user than the requester (PCI 0) |
| POST | `/api/v1/maintenance/requests/{id}/reject` | reject_2 |
| GET | `/api/v1/maintenance/stops/{id}` | stop |
| POST | `/api/v1/maintenance/stops/{id}/approve` | approveStop |
| POST | `/api/v1/maintenance/stops/{id}/cancel` | cancelStop |
| POST | `/api/v1/maintenance/stops/{id}/end` | endStop |
| POST | `/api/v1/maintenance/stops/{id}/start` | startStop |
| POST | `/api/v1/maintenance/wo-parts/{id}/issue` | Spare part issue by the store against a valid work order only (PCI 3), posted |
| GET | `/api/v1/maintenance/workorders/{id}` | get_4 |
| POST | `/api/v1/maintenance/workorders/{id}/acceptance` | Acceptance by production, not by an executor; joint lockout lifting (PCI 5) |
| POST | `/api/v1/maintenance/workorders/{id}/close` | Closing with a complete valuation, by another user than the executors (PCI 6) |
| POST | `/api/v1/maintenance/workorders/{id}/diagnosis` | diagnose |
| POST | `/api/v1/maintenance/workorders/{id}/externals` | External service; above the commitment threshold an approved purchase requisition (PCI 1), or under a validated contractor contract within its ceiling |
| POST | `/api/v1/maintenance/workorders/{id}/labour` | labour |
| POST | `/api/v1/maintenance/workorders/{id}/parts` | addPart |
| POST | `/api/v1/maintenance/workorders/{id}/permit` | HSE work permit and lockout (PCI 2) |
| POST | `/api/v1/maintenance/workorders/{id}/release` | Planning: technicians assigned and spare parts reserved |
| POST | `/api/v1/maintenance/workorders/{id}/start` | start |
| POST | `/api/v1/maintenance/workorders/{id}/submit` | Hours, report and parts complete; valuation frozen (PCI 4, 6) |

## `masterdata`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/masterdata/families` | families |
| POST | `/api/v1/masterdata/families` | createFamily |
| GET | `/api/v1/masterdata/governance/quality` | quality_1 |
| GET | `/api/v1/masterdata/items` | search_1 |
| POST | `/api/v1/masterdata/items` | Create an item (DRAFT, unusable until validated by its data owner) |
| GET | `/api/v1/masterdata/items/similar` | Possible duplicates by name similarity |
| GET | `/api/v1/masterdata/items/{id}` | get_1 |
| PUT | `/api/v1/masterdata/items/{id}` | update_1 |
| POST | `/api/v1/masterdata/items/{id}/block` | block_1 |
| GET | `/api/v1/masterdata/items/{id}/convert` | convert_2 |
| POST | `/api/v1/masterdata/items/{id}/dual-quantity-check` | Check pieces + real weight against nominal weight and tolerance |
| POST | `/api/v1/masterdata/items/{id}/reject` | reject_1 |
| POST | `/api/v1/masterdata/items/{id}/submit` | submit_3 |
| POST | `/api/v1/masterdata/items/{id}/validate` | Data owner validation (creator cannot validate) |
| GET | `/api/v1/masterdata/partners` | search |
| POST | `/api/v1/masterdata/partners` | Create a partner (RC/NIF/NIS checks, duplicate detection) |
| POST | `/api/v1/masterdata/partners/bank-accounts/{accountId}/callback` | Record the call-back verification of a RIB |
| GET | `/api/v1/masterdata/partners/{id}` | get |
| PUT | `/api/v1/masterdata/partners/{id}` | update |
| GET | `/api/v1/masterdata/partners/{id}/bank-accounts` | bankAccounts_1 |
| POST | `/api/v1/masterdata/partners/{id}/bank-accounts` | Enter a RIB (pending call-back verification by another user) |
| POST | `/api/v1/masterdata/partners/{id}/block` | block |
| POST | `/api/v1/masterdata/partners/{id}/validate` | validate_3 |
| GET | `/api/v1/masterdata/uom-conversions` | conversions |
| PUT | `/api/v1/masterdata/uom-conversions` | saveConversion |
| GET | `/api/v1/masterdata/uoms` | uoms |
| POST | `/api/v1/masterdata/uoms` | createUom |
| GET | `/api/v1/masterdata/warehouses` | warehouses |
| POST | `/api/v1/masterdata/warehouses` | createWarehouse |
| GET | `/api/v1/masterdata/warehouses/{id}/locations` | locations |
| GET | `/api/v1/masterdata/warehouses/{id}/zones` | zones |
| POST | `/api/v1/masterdata/warehouses/{id}/zones` | createZone |
| POST | `/api/v1/masterdata/zones/{zoneId}/locations` | createLocation |

## `payroll`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/payroll/companies/{companyId}/elements` | Variable element of a month (overtime capped, PCI 2) |
| GET | `/api/v1/payroll/companies/{companyId}/my-payslips` | mine_1 |
| GET | `/api/v1/payroll/companies/{companyId}/runs` | runs_2 |
| POST | `/api/v1/payroll/companies/{companyId}/runs` | Compute (or recompute until validated) the payroll of a month |
| GET | `/api/v1/payroll/payslips/{id}` | payslip |
| GET | `/api/v1/payroll/runs/{id}` | run_7 |
| GET | `/api/v1/payroll/runs/{id}/cnas-declaration` | cnas |
| POST | `/api/v1/payroll/runs/{id}/payment` | Salary transfer by treasury, never by the calculator (PCI 2) |
| GET | `/api/v1/payroll/runs/{id}/transfer-file` | transfer_1 |
| POST | `/api/v1/payroll/runs/{id}/validation` | Validation by another user, variation M/M-1 justified, posting (PCI 2) |

## `planning`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/planning/companies/{companyId}/forecasts` | forecasts |
| PUT | `/api/v1/planning/companies/{companyId}/forecasts` | saveForecasts |
| GET | `/api/v1/planning/companies/{companyId}/runs` | runs_1 |
| POST | `/api/v1/planning/companies/{companyId}/runs` | MRP run: net requirements, planned MAKE / BUY orders and load |
| GET | `/api/v1/planning/companies/{companyId}/schedule` | schedule |
| POST | `/api/v1/planning/companies/{companyId}/schedule` | applySchedule |
| GET | `/api/v1/planning/runs/{id}` | get_3 |
| POST | `/api/v1/planning/runs/{id}/validate` | Validation by the planner; overload needs a motivated override (PCI 1) |

## `platform`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/platform/access-requests` | accessRequests |
| POST | `/api/v1/platform/access-requests` | Request a dated role for a user (validated by another user) |
| GET | `/api/v1/platform/access-requests/{id}` | accessRequest |
| POST | `/api/v1/platform/access-requests/{id}/approve` | approveAccess |
| POST | `/api/v1/platform/access-requests/{id}/reject` | rejectAccess |
| DELETE | `/api/v1/platform/assignments/{id}` | revoke_4 |
| GET | `/api/v1/platform/audit` | search_4 |
| GET | `/api/v1/platform/audit/export` | Export the filtered audit log (controlled and itself audited) |
| POST | `/api/v1/platform/audit/verify` | Recompute the hash chain now |
| GET | `/api/v1/platform/companies` | companies |
| POST | `/api/v1/platform/companies` | createCompany |
| GET | `/api/v1/platform/companies/{companyId}/numbering` | list_5 |
| PUT | `/api/v1/platform/companies/{companyId}/numbering/{documentType}` | save |
| PUT | `/api/v1/platform/companies/{id}` | updateCompany |
| GET | `/api/v1/platform/companies/{id}/holidays` | holidays |
| POST | `/api/v1/platform/companies/{id}/holidays` | addHoliday |
| GET | `/api/v1/platform/companies/{id}/sites` | sites |
| POST | `/api/v1/platform/companies/{id}/sites` | createSite |
| POST | `/api/v1/platform/console/events/republish` | republish |
| GET | `/api/v1/platform/console/exports` | exports_1 |
| GET | `/api/v1/platform/console/exports/{kind}` | export_3 |
| POST | `/api/v1/platform/console/jobs/{name}/run` | run_2 |
| GET | `/api/v1/platform/console/jobs/{name}/runs` | runs_4 |
| GET | `/api/v1/platform/console/status` | status |
| GET | `/api/v1/platform/control-rules` | rules_2 |
| POST | `/api/v1/platform/control-rules/{code}/company-override` | override |
| PUT | `/api/v1/platform/control-rules/{id}` | updateRule |
| GET | `/api/v1/platform/dms/documents` | list_1 |
| POST | `/api/v1/platform/dms/documents` | attach |
| DELETE | `/api/v1/platform/dms/documents/{id}` | delete_1 |
| GET | `/api/v1/platform/dms/documents/{id}/content` | content |
| POST | `/api/v1/platform/dms/documents/{id}/versions` | addVersion |
| GET | `/api/v1/platform/dms/register` | register |
| GET | `/api/v1/platform/dms/search` | search_3 |
| GET | `/api/v1/platform/favorites` | favorites |
| POST | `/api/v1/platform/favorites` | addFavorite |
| DELETE | `/api/v1/platform/favorites/{id}` | removeFavorite |
| GET | `/api/v1/platform/helpdesk/statistics` | statistics |
| GET | `/api/v1/platform/helpdesk/tickets` | list |
| POST | `/api/v1/platform/helpdesk/tickets` | open_2 |
| POST | `/api/v1/platform/helpdesk/tickets/{id}/assign` | assign_1 |
| POST | `/api/v1/platform/helpdesk/tickets/{id}/resolve` | resolve |
| GET | `/api/v1/platform/imports/jobs` | jobs |
| GET | `/api/v1/platform/imports/jobs/{id}/rejections` | rejections |
| GET | `/api/v1/platform/imports/types` | types |
| GET | `/api/v1/platform/imports/types/{objectType}/template` | Excel template with the expected columns |
| POST | `/api/v1/platform/imports/{objectType}` | Import a CSV/XLSX file (simulation=true validates without persisting) |
| GET | `/api/v1/platform/me` | Authenticated user profile and business roles |
| GET | `/api/v1/platform/me/permissions` | Roles and permission patterns of the current user (menus, buttons) |
| GET | `/api/v1/platform/notifications` | mine |
| GET | `/api/v1/platform/notifications/unread-count` | unread |
| POST | `/api/v1/platform/notifications/{id}/read` | read |
| GET | `/api/v1/platform/operations/backups` | backups |
| POST | `/api/v1/platform/operations/backups` | Report a backup run (backup job, technical role BACKUP_AGENT) |
| GET | `/api/v1/platform/operations/backups/status` | backupStatus |
| POST | `/api/v1/platform/operations/backups/{id}/verify` | verifyBackup |
| GET | `/api/v1/platform/operations/deployments` | deployments |
| GET | `/api/v1/platform/operations/dr-exercises` | exercises |
| POST | `/api/v1/platform/operations/dr-exercises` | recordExercise |
| GET | `/api/v1/platform/operations/dr-exercises/{id}` | exercise |
| POST | `/api/v1/platform/operations/dr-exercises/{id}/reject` | rejectExercise |
| POST | `/api/v1/platform/operations/dr-exercises/{id}/validate` | validateExercise |
| GET | `/api/v1/platform/parameters` | parameters |
| PUT | `/api/v1/platform/parameters/{key}` | setParameter |
| GET | `/api/v1/platform/permissions` | permissions |
| GET | `/api/v1/platform/public/info` | Product name, version, environment and supported languages |
| GET | `/api/v1/platform/reversibility-exports` | exports |
| POST | `/api/v1/platform/reversibility-exports` | requestExport |
| GET | `/api/v1/platform/reversibility-exports/{id}` | export_2 |
| GET | `/api/v1/platform/reversibility-exports/{id}/download` | download |
| GET | `/api/v1/platform/reversibility-exports/{id}/manifest` | manifest |
| POST | `/api/v1/platform/reversibility-exports/{id}/reject` | rejectExport |
| POST | `/api/v1/platform/reversibility-exports/{id}/validate` | Validate and produce the export (another user than the requester) |
| GET | `/api/v1/platform/reversibility-exports/{id}/verify` | verifyExport |
| GET | `/api/v1/platform/roles` | roles |
| POST | `/api/v1/platform/roles` | createRole |
| PUT | `/api/v1/platform/roles/{code}` | updateRole |
| GET | `/api/v1/platform/search` | search_2 |
| GET | `/api/v1/platform/security/logins` | logins |
| GET | `/api/v1/platform/sod/execution-rules` | executionRules |
| PUT | `/api/v1/platform/sod/execution-rules/{code}` | setExecutionRule |
| GET | `/api/v1/platform/sod/overrides` | overrides |
| POST | `/api/v1/platform/sod/overrides` | requestOverride |
| POST | `/api/v1/platform/sod/overrides/{id}/decision` | decide_1 |
| GET | `/api/v1/platform/sod/reviews` | campaigns |
| POST | `/api/v1/platform/sod/reviews` | open_1 |
| POST | `/api/v1/platform/sod/reviews/items/{itemId}/decision` | decideItem |
| POST | `/api/v1/platform/sod/reviews/{id}/close` | close_2 |
| GET | `/api/v1/platform/sod/reviews/{id}/items` | items |
| GET | `/api/v1/platform/sod/rules` | rules_1 |
| PUT | `/api/v1/platform/sod/rules/{code}` | saveRule |
| POST | `/api/v1/platform/transport/diff` | Differences between a package and this environment (nothing applied) |
| GET | `/api/v1/platform/transport/export` | Signed, versioned configuration package |
| POST | `/api/v1/platform/transport/import` | apply |
| GET | `/api/v1/platform/users` | users |
| POST | `/api/v1/platform/users` | createUser |
| GET | `/api/v1/platform/users/{username}` | user |
| PUT | `/api/v1/platform/users/{username}` | updateUser |
| GET | `/api/v1/platform/users/{username}/assignments` | assignmentsOf |
| POST | `/api/v1/platform/users/{username}/assignments` | Assign a role on a perimeter (SoD checked; blocking conflicts need an approved override) |
| GET | `/api/v1/platform/users/{username}/assignments/simulate` | SoD conflicts that assigning the role would raise |
| POST | `/api/v1/platform/users/{username}/deactivate` | deactivate |
| GET | `/api/v1/platform/views` | views_1 |
| POST | `/api/v1/platform/views` | save_1 |
| DELETE | `/api/v1/platform/views/{id}` | deleteView |
| GET | `/api/v1/platform/webhooks` | webhooks |
| POST | `/api/v1/platform/webhooks` | subscribe |
| GET | `/api/v1/platform/workflow/definitions` | definitions_1 |
| PUT | `/api/v1/platform/workflow/definitions/{documentType}` | saveDefinition |
| GET | `/api/v1/platform/workflow/delegations` | delegations |
| POST | `/api/v1/platform/workflow/delegations` | delegate |
| GET | `/api/v1/platform/workflow/inbox` | Unified 'to validate' inbox of the current user |
| GET | `/api/v1/platform/workflow/instances` | instance |
| POST | `/api/v1/platform/workflow/tasks/{taskId}/approve` | approve_1 |
| POST | `/api/v1/platform/workflow/tasks/{taskId}/reject` | reject |

## `pos`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/pos/companies/{companyId}/registers` | registers |
| POST | `/api/v1/pos/companies/{companyId}/registers` | addRegister |
| GET | `/api/v1/pos/companies/{companyId}/sessions` | sessions |
| POST | `/api/v1/pos/registers/{id}/sessions` | open |
| GET | `/api/v1/pos/sessions/{id}` | session_1 |
| POST | `/api/v1/pos/sessions/{id}/close` | close_1 |
| POST | `/api/v1/pos/sessions/{id}/tickets` | Sell (idempotent on clientRef for offline terminals) |
| POST | `/api/v1/pos/sessions/{id}/validate` | Z: validation by another user, posting of sales, cost and cash variance |

## `production`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/production/boms/{id}` | bom |
| POST | `/api/v1/production/boms/{id}/validate` | Validate a BOM (another user than its author) |
| GET | `/api/v1/production/companies/{companyId}/boms` | boms |
| POST | `/api/v1/production/companies/{companyId}/boms` | createBom |
| GET | `/api/v1/production/companies/{companyId}/orders` | orders_3 |
| POST | `/api/v1/production/companies/{companyId}/orders` | create |
| GET | `/api/v1/production/companies/{companyId}/scales` | scales |
| POST | `/api/v1/production/companies/{companyId}/scales` | addScale |
| POST | `/api/v1/production/companies/{companyId}/subcontract-orders` | Subcontracting order: components issued to a validated supplier, service capitalised |
| GET | `/api/v1/production/companies/{companyId}/workcenters` | workcenters |
| POST | `/api/v1/production/companies/{companyId}/workcenters` | addWorkcenter |
| GET | `/api/v1/production/companies/{companyId}/yields` | yields |
| GET | `/api/v1/production/lots/{lotId}/genealogy` | genealogy |
| GET | `/api/v1/production/orders/{id}` | order_4 |
| POST | `/api/v1/production/orders/{id}/close` | Financial closing by management control: yield and variance (PCI 6) |
| POST | `/api/v1/production/orders/{id}/complete` | complete |
| POST | `/api/v1/production/orders/{id}/consumptions` | consume |
| POST | `/api/v1/production/orders/{id}/declarations` | declare_1 |
| POST | `/api/v1/production/orders/{id}/release` | Launch: component availability (PCI 2), FEFO reservation, another user than the creator |
| POST | `/api/v1/production/scales/{id}/calibration` | Record a calibration certificate (restarts the calibration period) |
| GET | `/api/v1/production/scales/{id}/readings` | readings |
| POST | `/api/v1/production/scales/{id}/readings` | Reading pushed by the scale gateway: stable, within capacity, calibration not overdue |

## `purchasing`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/purchasing/companies/{companyId}/alerts` | alerts |
| GET | `/api/v1/purchasing/companies/{companyId}/backorders` | backorders_1 |
| GET | `/api/v1/purchasing/companies/{companyId}/contracts` | contracts |
| POST | `/api/v1/purchasing/companies/{companyId}/contracts` | createContract |
| POST | `/api/v1/purchasing/companies/{companyId}/evaluations` | evaluate |
| GET | `/api/v1/purchasing/companies/{companyId}/invoices` | invoices_2 |
| GET | `/api/v1/purchasing/companies/{companyId}/orders` | orders_2 |
| POST | `/api/v1/purchasing/companies/{companyId}/orders` | Issue a purchase order from an approved requisition |
| GET | `/api/v1/purchasing/companies/{companyId}/price-history` | priceHistory |
| GET | `/api/v1/purchasing/companies/{companyId}/quarantine` | quarantine |
| GET | `/api/v1/purchasing/companies/{companyId}/requisitions` | requisitions |
| POST | `/api/v1/purchasing/companies/{companyId}/requisitions` | createRequisition |
| GET | `/api/v1/purchasing/companies/{companyId}/rfqs` | rfqs |
| POST | `/api/v1/purchasing/contracts/{id}/validate` | validateContract |
| GET | `/api/v1/purchasing/invoices/{id}` | invoice_1 |
| POST | `/api/v1/purchasing/invoices/{id}/accept-exception` | acceptException |
| POST | `/api/v1/purchasing/invoices/{id}/approve` | BAP (bon à payer) by another user; posts the invoice |
| POST | `/api/v1/purchasing/invoices/{id}/cancel` | cancelInvoice |
| POST | `/api/v1/purchasing/invoices/{id}/credit-notes` | creditNote_1 |
| GET | `/api/v1/purchasing/orders/{id}` | order_3 |
| POST | `/api/v1/purchasing/orders/{id}/cancel` | cancelOrder |
| POST | `/api/v1/purchasing/orders/{id}/close` | closeOrder |
| POST | `/api/v1/purchasing/orders/{id}/invoices` | Record a supplier invoice and run the three-way match |
| POST | `/api/v1/purchasing/orders/{id}/receipts` | Record a goods receipt (partial receipts allowed, quality quarantine) |
| POST | `/api/v1/purchasing/receipt-lines/{id}/quality` | quality |
| GET | `/api/v1/purchasing/receipts/{id}` | receipt_1 |
| GET | `/api/v1/purchasing/requisitions/{id}` | requisition |
| PUT | `/api/v1/purchasing/requisitions/{id}` | updateRequisition |
| POST | `/api/v1/purchasing/requisitions/{id}/cancel` | cancelRequisition |
| POST | `/api/v1/purchasing/requisitions/{id}/submit` | Submit a requisition to its approval circuit (thresholds are parameters) |
| POST | `/api/v1/purchasing/rfqs` | createRfq |
| GET | `/api/v1/purchasing/rfqs/{id}` | comparison |
| POST | `/api/v1/purchasing/rfqs/{id}/award` | Award a consultation (minimum number of quotes, motivated decision) |
| POST | `/api/v1/purchasing/rfqs/{id}/quotes` | addQuote |
| GET | `/api/v1/purchasing/suppliers/{supplierId}/evaluations` | evaluations |

## `quality`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/quality/audits/{id}` | audit |
| POST | `/api/v1/quality/audits/{id}/close` | closeAudit |
| POST | `/api/v1/quality/audits/{id}/evidence` | evidence |
| POST | `/api/v1/quality/audits/{id}/findings` | finding |
| POST | `/api/v1/quality/audits/{id}/report` | report |
| POST | `/api/v1/quality/capa-actions/{id}/complete` | completeAction |
| GET | `/api/v1/quality/capas/{id}` | capa |
| POST | `/api/v1/quality/capas/{id}/analysis` | Structured root-cause analysis and action plan (PCI 5) |
| POST | `/api/v1/quality/capas/{id}/effectiveness` | Effectiveness check after the delay, by quality, never by the owner (PCI 6) |
| POST | `/api/v1/quality/capas/{id}/validate-plan` | validateCapa |
| GET | `/api/v1/quality/ccps/{id}/records` | haccpRecords |
| POST | `/api/v1/quality/ccps/{id}/records` | Monitoring record; outside the critical limits a corrective action and an NC are required |
| POST | `/api/v1/quality/ccps/{id}/validate` | validateCcp |
| GET | `/api/v1/quality/companies/{companyId}/audits` | audits |
| POST | `/api/v1/quality/companies/{companyId}/audits` | planAudit |
| GET | `/api/v1/quality/companies/{companyId}/capas` | capaList |
| POST | `/api/v1/quality/companies/{companyId}/capas` | createCapa |
| GET | `/api/v1/quality/companies/{companyId}/ccps` | ccps |
| POST | `/api/v1/quality/companies/{companyId}/ccps` | createCcp |
| GET | `/api/v1/quality/companies/{companyId}/ccps/late` | late |
| GET | `/api/v1/quality/companies/{companyId}/documents` | documents |
| POST | `/api/v1/quality/companies/{companyId}/documents` | createDocument |
| GET | `/api/v1/quality/companies/{companyId}/inspections` | inspectionList |
| GET | `/api/v1/quality/companies/{companyId}/instruments` | instruments |
| POST | `/api/v1/quality/companies/{companyId}/instruments` | addInstrument |
| GET | `/api/v1/quality/companies/{companyId}/kpis` | kpis |
| GET | `/api/v1/quality/companies/{companyId}/nonconformities` | ncList |
| POST | `/api/v1/quality/companies/{companyId}/nonconformities` | Declare a non-conformity; the lot is blocked and isolated at once (PCI 3) |
| GET | `/api/v1/quality/companies/{companyId}/plans` | plans |
| POST | `/api/v1/quality/companies/{companyId}/plans` | createPlan |
| POST | `/api/v1/quality/documents/{id}/approve` | approveDocument |
| POST | `/api/v1/quality/haccp-records/verification` | Verification of monitoring records by quality, never by the operator |
| POST | `/api/v1/quality/inspections` | createInspection |
| GET | `/api/v1/quality/inspections/{id}` | inspection |
| POST | `/api/v1/quality/inspections/{id}/decision` | Usage decision; a rejection opens a non-conformity and isolates the lot |
| POST | `/api/v1/quality/inspections/{id}/derogation` | Derogation by another user than the analyst (PCI 1) |
| POST | `/api/v1/quality/inspections/{id}/results` | Results: calibrated instrument, reagent lot; conformity computed against tolerances (PCI 1) |
| POST | `/api/v1/quality/inspections/{id}/sample` | Sampling by quality (PCI 0) |
| POST | `/api/v1/quality/instruments/{id}/calibration` | calibrate |
| GET | `/api/v1/quality/nonconformities/{id}` | nc |
| POST | `/api/v1/quality/nonconformities/{id}/close` | closeNc |
| POST | `/api/v1/quality/nonconformities/{id}/disposition` | Fate of the lot, by another user than the declarer (PCI 3) |
| POST | `/api/v1/quality/nonconformities/{id}/executive-validation` | executive |
| POST | `/api/v1/quality/nonconformities/{id}/finance-validation` | Scrap validated by management control; Direction above the threshold (PCI 4) |
| GET | `/api/v1/quality/plans/{id}` | plan_1 |
| POST | `/api/v1/quality/plans/{id}/validate` | Activate a control plan: another user than its author |

## `sales`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/sales/analyses/{id}` | get_2 |
| POST | `/api/v1/sales/analyses/{id}/freeze` | Freeze a reconciled analysis (another user than the one who ran it) |
| GET | `/api/v1/sales/companies/{companyId}/aging` | aging |
| GET | `/api/v1/sales/companies/{companyId}/analyses` | runs |
| POST | `/api/v1/sales/companies/{companyId}/analyses` | Run an analysis, reconcile it with the posted revenue and keep it in the history |
| GET | `/api/v1/sales/companies/{companyId}/analyses/lines` | Invoice lines behind one row of an analysis |
| GET | `/api/v1/sales/companies/{companyId}/analysis-views` | views |
| POST | `/api/v1/sales/companies/{companyId}/analysis-views` | Create or update a saved analysis (dimension, N-1 comparison, low-margin threshold) |
| GET | `/api/v1/sales/companies/{companyId}/backorders` | backorders |
| GET | `/api/v1/sales/companies/{companyId}/credit-notes` | creditNotes |
| GET | `/api/v1/sales/companies/{companyId}/customers/{customerId}/history` | Customer history: orders, deliveries, invoices, credit notes, receipts, dunning, changes |
| GET | `/api/v1/sales/companies/{companyId}/deliveries` | deliveries |
| POST | `/api/v1/sales/companies/{companyId}/discount-rules` | discountRule |
| POST | `/api/v1/sales/companies/{companyId}/dunning` | dunning |
| GET | `/api/v1/sales/companies/{companyId}/grid` | grid |
| GET | `/api/v1/sales/companies/{companyId}/invoices` | invoices_1 |
| GET | `/api/v1/sales/companies/{companyId}/orders` | orders_1 |
| POST | `/api/v1/sales/companies/{companyId}/orders` | createOrder |
| GET | `/api/v1/sales/companies/{companyId}/price` | Applicable price of an item for a customer |
| GET | `/api/v1/sales/companies/{companyId}/price-lists` | priceLists |
| POST | `/api/v1/sales/companies/{companyId}/price-lists` | createPriceList |
| POST | `/api/v1/sales/companies/{companyId}/promotions` | promotion |
| GET | `/api/v1/sales/companies/{companyId}/receipts` | receipts |
| POST | `/api/v1/sales/companies/{companyId}/receipts` | receive |
| GET | `/api/v1/sales/credit-notes/{id}` | creditNoteDetail |
| POST | `/api/v1/sales/credit-notes/{id}/validate` | validateCreditNote |
| GET | `/api/v1/sales/deliveries/{id}` | delivery |
| POST | `/api/v1/sales/deliveries/{id}/pod` | Proof of delivery: signatory and scan of the signed delivery note |
| GET | `/api/v1/sales/invoices/{id}` | invoiceDetail |
| POST | `/api/v1/sales/invoices/{id}/credit-notes` | creditNote |
| GET | `/api/v1/sales/orders/{id}` | order_2 |
| POST | `/api/v1/sales/orders/{id}/allocate` | Allocate back-orders on the stock now available |
| POST | `/api/v1/sales/orders/{id}/approve-discount` | approveDiscount |
| POST | `/api/v1/sales/orders/{id}/cancel` | cancel_1 |
| POST | `/api/v1/sales/orders/{id}/invoice` | Invoice the delivered (signed) delivery notes of an order |
| POST | `/api/v1/sales/orders/{id}/release-credit` | releaseCredit |
| POST | `/api/v1/sales/orders/{id}/submit` | Discount grid and credit controls, then system allocation (FEFO) |
| GET | `/api/v1/sales/price-lists/{id}` | priceList |
| POST | `/api/v1/sales/price-lists/{id}/activate` | Activate a price list (another user than its author) |
| PUT | `/api/v1/sales/price-lists/{id}/prices` | prices |

## `supplierportal`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/supplierportal/accounts/{username}/revoke` | revoke |
| GET | `/api/v1/supplierportal/companies/{companyId}/accounts` | accounts_2 |
| PUT | `/api/v1/supplierportal/companies/{companyId}/accounts/{username}` | grant |
| GET | `/api/v1/supplierportal/companies/{companyId}/submissions` | submissions |
| GET | `/api/v1/supplierportal/me` | me |
| GET | `/api/v1/supplierportal/me/invoices` | invoices |
| GET | `/api/v1/supplierportal/me/orders` | orders_5 |
| GET | `/api/v1/supplierportal/me/orders/{id}` | order_1 |
| POST | `/api/v1/supplierportal/me/orders/{id}/confirm` | confirm_1 |
| POST | `/api/v1/supplierportal/me/orders/{id}/invoices` | Deposit an invoice (PDF) on one of the supplier's orders |
| GET | `/api/v1/supplierportal/me/submissions` | mySubmissions |
| POST | `/api/v1/supplierportal/submissions/{id}/process` | process |

## `tax`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/tax/compute` | compute_2 |
| GET | `/api/v1/tax/definitions` | definitions |
| PUT | `/api/v1/tax/definitions/{code}` | Add, change or deactivate a tax without code change |
| POST | `/api/v1/tax/definitions/{code}/rates` | addRate |
| POST | `/api/v1/tax/g50` | G50 preparatory statement of a month |
| POST | `/api/v1/tax/g50/settle` | settle |
| GET | `/api/v1/tax/vat` | vat |

## `treasury`

| Méthode | Chemin | Résumé |
|---|---|---|
| POST | `/api/v1/treasury/bank-accounts/{id}/auto-reconcile` | autoReconcile |
| POST | `/api/v1/treasury/bank-accounts/{id}/mandates` | grantMandate |
| GET | `/api/v1/treasury/bank-accounts/{id}/reconciliation` | reconciliation |
| POST | `/api/v1/treasury/bank-accounts/{id}/statements` | Import a bank statement file and run the automatic reconciliation |
| GET | `/api/v1/treasury/companies/{companyId}/bank-accounts` | bankAccounts |
| POST | `/api/v1/treasury/companies/{companyId}/bank-accounts` | createBankAccount |
| GET | `/api/v1/treasury/companies/{companyId}/forecast` | forecast_1 |
| POST | `/api/v1/treasury/companies/{companyId}/forecast-lines` | addForecast |
| POST | `/api/v1/treasury/companies/{companyId}/instruments` | registerInstrument |
| GET | `/api/v1/treasury/companies/{companyId}/payment-orders` | orders |
| POST | `/api/v1/treasury/companies/{companyId}/payment-orders` | Payment proposal: supplier items due, one line per supplier (verified RIB only) |
| POST | `/api/v1/treasury/instruments/{id}/status/{status}` | instrumentStatus |
| GET | `/api/v1/treasury/payment-orders/{id}` | order |
| POST | `/api/v1/treasury/payment-orders/{id}/execute` | Execute an approved order: postings, lettering and transfer file |
| POST | `/api/v1/treasury/payment-orders/{id}/sign` | Sign a payment order (two distinct signatories with a sufficient mandate) |
| GET | `/api/v1/treasury/statement-formats` | formats |
| POST | `/api/v1/treasury/statement-lines/{id}/book-fees` | bookFees |
| POST | `/api/v1/treasury/statement-lines/{id}/match/{ledgerLineId}` | manualMatch |

## `warehouse`

| Méthode | Chemin | Résumé |
|---|---|---|
| GET | `/api/v1/warehouse/companies/{companyId}/labels` | labels |
| POST | `/api/v1/warehouse/companies/{companyId}/labels` | createLabel |
| GET | `/api/v1/warehouse/companies/{companyId}/pick-lists` | pickLists |
| POST | `/api/v1/warehouse/companies/{companyId}/pick-lists` | Create a pick list (FEFO reservation) or a cross-docking list from a receiving location |
| GET | `/api/v1/warehouse/companies/{companyId}/putaway-rules` | rules |
| POST | `/api/v1/warehouse/companies/{companyId}/putaway-rules` | addRule |
| GET | `/api/v1/warehouse/companies/{companyId}/tasks` | tasks |
| GET | `/api/v1/warehouse/labels/{id}` | label |
| GET | `/api/v1/warehouse/labels/{id}/pdf` | pdf |
| GET | `/api/v1/warehouse/labels/{id}/zpl` | zpl |
| POST | `/api/v1/warehouse/pick-lines/{lineId}/pick` | Pick a line: scan location and lot/SSCC, quantity and real weight |
| GET | `/api/v1/warehouse/pick-lists/{id}` | pickList |
| POST | `/api/v1/warehouse/pick-lists/{id}/cancel` | cancel |
| POST | `/api/v1/warehouse/pick-lists/{id}/control` | Final control before shipping by another user (SCE-020) |
| POST | `/api/v1/warehouse/pick-lists/{id}/ship` | ship |
| DELETE | `/api/v1/warehouse/putaway-rules/{id}` | deleteRule |
| GET | `/api/v1/warehouse/tasks/{id}` | task |
| POST | `/api/v1/warehouse/tasks/{id}/confirm` | Confirm a putaway by scanning the location (idempotent on clientRef) |


## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
