# Modèle de données BI (connecteur Power BI / outils BI)

Le module `bi` expose un **modèle en étoile** en lecture seule, alimenté par l'historisation mensuelle des KPI.

## Accès
| Canal | Description | Droit |
| --- | --- | --- |
| `GET /api/v1/bi/feed/companies/{companyId}/kpis` | Dimension KPI (paramétrage courant) | `bi:feed:read` |
| `GET /api/v1/bi/feed/companies/{companyId}/snapshots?since=YYYY-MM-DD&page=&size=` | Faits mensuels, paginés (≤ 5000 lignes / page), rafraîchissement incrémental par `since` | `bi:feed:read` |
| Vues SQL `bi.fact_kpi_snapshot`, `bi.dim_kpi`, `bi.dim_period` | Accès direct en lecture (compte PostgreSQL dédié en lecture seule) | rôle base de données |

Les KPI confidentiels sont exclus du flux sans `bi:confidential:admin`. Authentification : jeton OAuth2 (client
credentials Keycloak) d'un compte technique portant le rôle qui a `bi:feed:read`.

## Faits — `fact_kpi_snapshot`
| Colonne | Type | Description |
| --- | --- | --- |
| `company_id` | UUID | Société |
| `kpi_code` | texte | Clé vers `dim_kpi` |
| `period` | date | Premier jour du mois (clé vers `dim_period`) |
| `value` | numérique (24,4) | Valeur du mois (vide si non calculable) |
| `level` | texte | OK / WARN / ALERT / NONE au regard des seuils du moment |
| `frozen` | booléen | Mois figé par le contrôle de gestion |
| `computed_at` | horodatage | Date du calcul |
| `hash` | texte | Empreinte SHA-256 (société, KPI, période, valeur) |

## Dimension KPI — `dim_kpi`
`company_id`, `kpi_code`, `domain` (SALES, FINANCE, PURCHASING, WMS, PRODUCTION, QUALITY, MAINTENANCE, HR, DSI),
`unit` (AMOUNT, PERCENT, DAYS, HOURS, COUNT, KG, RATIO), `higher_is_better`, `warn_threshold`, `alert_threshold`,
`target`, `confidential`, `label_fr`, `label_en`, `label_ar`.

## Dimension période — `dim_period`
`period`, `period_end`, `year`, `month`, `quarter`.

## Catalogue des KPI
| Domaine | Code | Axes |
| --- | --- | --- |
| Commercial | `SAL_REVENUE`, `SAL_MARGIN`, `SAL_MARGIN_PCT`, `SAL_SERVICE_RATE`, `SAL_LEAD_TIME`, `SAL_DSO`, `SAL_OVERDUE` | CUSTOMER, CHANNEL, ITEM, SALESPERSON, AGING |
| Finance | `FIN_CASH`, `FIN_CLOSING_DAYS` | ACCOUNT |
| Achats | `PUR_LEAD_TIME`, `PUR_SUPPLIER_ON_TIME`, `PUR_SPEND` | SUPPLIER |
| Stocks / entrepôt | `INV_STOCK_VALUE`, `INV_COVERAGE_DAYS`, `INV_NEAR_EXPIRY`, `INV_COUNT_ACCURACY`, `INV_COUNT_VARIANCE`, `WMS_LINES_PER_HOUR`, `WMS_ON_TIME_PICK` | ITEM, SESSION, PICKER |
| Production | `PRD_VOLUME`, `PRD_YIELD`, `PRD_YIELD_GAP`, `PRD_SCRAP_RATE`, `PRD_SCRAP_VALUE`, `PRD_DOWNTIME` | ITEM, ORDER, REASON |
| Qualité | `QUA_NC_COUNT`, `QUA_NC_COST`, `QUA_RELEASE_DAYS` | SEVERITY, SOURCE, ORIGIN |
| Maintenance | `MNT_PREVENTIVE_ON_TIME`, `MNT_MTTR`, `MNT_MTBF`, `MNT_AVAILABILITY`, `MNT_COST` | EQUIPMENT |
| RH / paie | `HR_HEADCOUNT`, `HR_ABSENTEEISM`, `HR_TURNOVER`, `HR_TRAINING_RATE`, `HR_SKILL_GAPS`, `PAY_MASS` (confidentiel) | UNIT, POSITION, COST_CENTER |
| DSI | `DSI_OPEN_INCIDENTS`, `DSI_RESOLUTION_HOURS` | PRIORITY |

Les définitions (sens, seuils par défaut, libellés) sont publiées par chaque module via le SPI `KpiProvider` et
paramétrées par société dans l'écran *BI → Paramétrage des KPI* (modifications validées par un tiers).

## Exemple Power BI (Power Query M)
```
let
  Source = Json.Document(Web.Contents("https://erp.example/api/v1/bi/feed/companies/<id>/snapshots",
    [Query = [since = "2026-01-01", size = "5000"], Headers = [Authorization = "Bearer " & Token]])),
  Rows = Table.FromRecords(Source[content])
in
  Rows
```
