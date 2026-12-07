---
title: Annexe A2 — Permissions par module
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A2 — Permissions par module

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Permissions au format `module:ressource:action`, déclarées par chaque module (`PermissionCatalog`) et accordées aux rôles par défaut. 978 permissions au total ; les affectations se modifient dans **Administration → Rôles** (l'ERP est maître des autorisations, ADR 0007).

| Module | Permissions |
|---|---|
| `ai` | 5 |
| `assets` | 25 |
| `bi` | 37 |
| `budget` | 20 |
| `coldchain` | 20 |
| `consolidation` | 10 |
| `crm` | 15 |
| `customerportal` | 10 |
| `expenses` | 20 |
| `finance` | 35 |
| `hr` | 60 |
| `importtransit` | 20 |
| `integration` | 16 |
| `inventory` | 45 |
| `livestock` | 30 |
| `logistics` | 15 |
| `maintenance` | 80 |
| `masterdata` | 40 |
| `payroll` | 35 |
| `planning` | 15 |
| `platform` | 90 |
| `pos` | 20 |
| `production` | 45 |
| `purchasing` | 45 |
| `quality` | 60 |
| `sales` | 55 |
| `supplierportal` | 15 |
| `tax` | 10 |
| `treasury` | 55 |
| `warehouse` | 30 |

## Module `ai`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `ai:suggestion:admin` | Propositions de l'assistant IA — administration |  |
| `ai:suggestion:create` | Propositions de l'assistant IA — création | ACCOUNTANT, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `ai:suggestion:read` | Propositions de l'assistant IA — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `ai:suggestion:update` | Propositions de l'assistant IA — modification |  |
| `ai:suggestion:validate` | Propositions de l'assistant IA — validation | ACCOUNTANT, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |

## Module `assets`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `assets:asset:admin` | Fiches immobilisations — administration | ACCOUNTANT |
| `assets:asset:create` | Fiches immobilisations — création | ACCOUNTANT |
| `assets:asset:read` | Fiches immobilisations — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `assets:asset:update` | Fiches immobilisations — modification | ACCOUNTANT |
| `assets:asset:validate` | Fiches immobilisations — validation | ACCOUNTANT |
| `assets:config:admin` | Paramétrage immobilisations — administration | ACCOUNTANT, KEY_USER_FINANCE |
| `assets:config:create` | Paramétrage immobilisations — création | ACCOUNTANT |
| `assets:config:read` | Paramétrage immobilisations — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `assets:config:update` | Paramétrage immobilisations — modification | ACCOUNTANT |
| `assets:config:validate` | Paramétrage immobilisations — validation | ACCOUNTANT |
| `assets:depreciation:admin` | Dotations aux amortissements — administration | ACCOUNTANT |
| `assets:depreciation:create` | Dotations aux amortissements — création | ACCOUNTANT |
| `assets:depreciation:read` | Dotations aux amortissements — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `assets:depreciation:update` | Dotations aux amortissements — modification | ACCOUNTANT |
| `assets:depreciation:validate` | Dotations aux amortissements — validation | ACCOUNTANT |
| `assets:disposal:admin` | Sorties d’immobilisations — administration | ACCOUNTANT |
| `assets:disposal:create` | Sorties d’immobilisations — création | ACCOUNTANT |
| `assets:disposal:read` | Sorties d’immobilisations — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `assets:disposal:update` | Sorties d’immobilisations — modification | ACCOUNTANT |
| `assets:disposal:validate` | Sorties d’immobilisations — validation | ACCOUNTANT, EXECUTIVE |
| `assets:inventory:admin` | Inventaire physique des immobilisations — administration | ACCOUNTANT |
| `assets:inventory:create` | Inventaire physique des immobilisations — création | ACCOUNTANT |
| `assets:inventory:read` | Inventaire physique des immobilisations — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `assets:inventory:update` | Inventaire physique des immobilisations — modification | ACCOUNTANT |
| `assets:inventory:validate` | Inventaire physique des immobilisations — validation | ACCOUNTANT |

## Module `bi`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `bi:alert:admin` | Alertes sur indicateurs — administration | ERP_ADMIN, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, QUALITY_MANAGER |
| `bi:alert:create` | Alertes sur indicateurs — création | ERP_ADMIN, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, QUALITY_MANAGER |
| `bi:alert:read` | Alertes sur indicateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `bi:alert:update` | Alertes sur indicateurs — modification | ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `bi:alert:validate` | Alertes sur indicateurs — validation | ERP_ADMIN, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, QUALITY_MANAGER |
| `bi:confidential:admin` | Indicateurs confidentiels (paie…) | EXECUTIVE, HR_MANAGER, MANAGEMENT_CONTROLLER |
| `bi:dashboard:admin` | Tableaux de bord (administration) — administration | MANAGEMENT_CONTROLLER |
| `bi:dashboard:create` | Tableaux de bord (administration) — création | MANAGEMENT_CONTROLLER |
| `bi:dashboard:read` | Tableaux de bord (administration) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `bi:dashboard:update` | Tableaux de bord (administration) — modification | MANAGEMENT_CONTROLLER |
| `bi:dashboard:validate` | Tableaux de bord (administration) — validation | MANAGEMENT_CONTROLLER |
| `bi:dg:read` | Tableau de bord direction générale | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `bi:dsi:read` | Tableau de bord DSI | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `bi:export:admin` | Exports contrôlés des indicateurs — administration | KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE |
| `bi:export:create` | Exports contrôlés des indicateurs — création | EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `bi:export:read` | Exports contrôlés des indicateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `bi:export:update` | Exports contrôlés des indicateurs — modification | KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE |
| `bi:export:validate` | Exports contrôlés des indicateurs — validation | KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE |
| `bi:feed:read` | Connecteur BI (Power BI…) | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `bi:finance:read` | Tableau de bord finance | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `bi:hr:read` | Tableau de bord RH | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `bi:kpi:admin` | Paramétrage des indicateurs — administration |  |
| `bi:kpi:create` | Paramétrage des indicateurs — création |  |
| `bi:kpi:read` | Paramétrage des indicateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `bi:kpi:update` | Paramétrage des indicateurs — modification | MANAGEMENT_CONTROLLER |
| `bi:kpi:validate` | Validation du paramétrage des indicateurs | EXECUTIVE, KEY_USER_FINANCE |
| `bi:maintenance:read` | Tableau de bord maintenance | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MANAGEMENT_CONTROLLER |
| `bi:production:read` | Tableau de bord production | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER |
| `bi:purchasing:read` | Tableau de bord achats | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `bi:quality:read` | Tableau de bord qualité | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `bi:sales:read` | Tableau de bord commercial | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `bi:snapshot:admin` | Historisation des indicateurs — administration |  |
| `bi:snapshot:create` | Historisation des indicateurs — création | MANAGEMENT_CONTROLLER |
| `bi:snapshot:read` | Historisation des indicateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `bi:snapshot:update` | Historisation des indicateurs — modification |  |
| `bi:snapshot:validate` | Gel de l'historique mensuel des indicateurs | MANAGEMENT_CONTROLLER |
| `bi:wms:read` | Tableau de bord stocks et entrepôt | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, WAREHOUSE_TEAM_LEAD |

## Module `budget`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `budget:config:admin` | Paramétrage budgétaire — administration | KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `budget:config:create` | Paramétrage budgétaire — création | MANAGEMENT_CONTROLLER |
| `budget:config:read` | Paramétrage budgétaire — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `budget:config:update` | Paramétrage budgétaire — modification | MANAGEMENT_CONTROLLER |
| `budget:config:validate` | Paramétrage budgétaire — validation | MANAGEMENT_CONTROLLER |
| `budget:override:admin` | Dépassements budgétaires — administration | MANAGEMENT_CONTROLLER |
| `budget:override:create` | Dépassements budgétaires — création | MANAGEMENT_CONTROLLER |
| `budget:override:read` | Dépassements budgétaires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `budget:override:update` | Dépassements budgétaires — modification | MANAGEMENT_CONTROLLER |
| `budget:override:validate` | Dépassements budgétaires — validation | EXECUTIVE, MANAGEMENT_CONTROLLER |
| `budget:report:admin` | Suivi budgétaire — administration | MANAGEMENT_CONTROLLER |
| `budget:report:create` | Suivi budgétaire — création | MANAGEMENT_CONTROLLER |
| `budget:report:read` | Suivi budgétaire — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `budget:report:update` | Suivi budgétaire — modification | MANAGEMENT_CONTROLLER |
| `budget:report:validate` | Suivi budgétaire — validation | MANAGEMENT_CONTROLLER |
| `budget:version:admin` | Versions budgétaires — administration | MANAGEMENT_CONTROLLER |
| `budget:version:create` | Versions budgétaires — création | MANAGEMENT_CONTROLLER |
| `budget:version:read` | Versions budgétaires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `budget:version:update` | Versions budgétaires — modification | MANAGEMENT_CONTROLLER |
| `budget:version:validate` | Versions budgétaires — validation | MANAGEMENT_CONTROLLER |

## Module `coldchain`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `coldchain:config:admin` | Paramétrage chaîne du froid — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `coldchain:config:create` | Paramétrage chaîne du froid — création | QUALITY_MANAGER |
| `coldchain:config:read` | Paramétrage chaîne du froid — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN, WAREHOUSE_TEAM_LEAD |
| `coldchain:config:update` | Paramétrage chaîne du froid — modification | QUALITY_MANAGER |
| `coldchain:config:validate` | Paramétrage chaîne du froid — validation | QUALITY_MANAGER |
| `coldchain:excursion:admin` | Excursions de température — administration | QUALITY_MANAGER |
| `coldchain:excursion:create` | Excursions de température — création | QUALITY_MANAGER |
| `coldchain:excursion:read` | Excursions de température — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN, WAREHOUSE_TEAM_LEAD |
| `coldchain:excursion:update` | Excursions de température — modification | QUALITY_MANAGER |
| `coldchain:excursion:validate` | Excursions de température — validation | QUALITY_MANAGER |
| `coldchain:reading:admin` | Relevés de température — administration | QUALITY_MANAGER |
| `coldchain:reading:create` | Relevés de température — création | QUALITY_MANAGER, STOREKEEPER |
| `coldchain:reading:read` | Relevés de température — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN, WAREHOUSE_TEAM_LEAD |
| `coldchain:reading:update` | Relevés de température — modification | QUALITY_MANAGER |
| `coldchain:reading:validate` | Relevés de température — validation | QUALITY_MANAGER |
| `coldchain:sensor:admin` | Capteurs de température — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `coldchain:sensor:create` | Capteurs de température — création | KEY_USER_QUALITY, QUALITY_MANAGER |
| `coldchain:sensor:read` | Capteurs de température — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN, WAREHOUSE_TEAM_LEAD |
| `coldchain:sensor:update` | Capteurs de température — modification | KEY_USER_QUALITY, QUALITY_MANAGER |
| `coldchain:sensor:validate` | Capteurs de température — validation | KEY_USER_QUALITY, QUALITY_MANAGER |

## Module `consolidation`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `consolidation:perimeter:admin` | Périmètre de consolidation — administration | MANAGEMENT_CONTROLLER |
| `consolidation:perimeter:create` | Périmètre de consolidation — création | MANAGEMENT_CONTROLLER |
| `consolidation:perimeter:read` | Périmètre de consolidation — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `consolidation:perimeter:update` | Périmètre de consolidation — modification | MANAGEMENT_CONTROLLER |
| `consolidation:perimeter:validate` | Périmètre de consolidation — validation | MANAGEMENT_CONTROLLER |
| `consolidation:run:admin` | Liasses consolidées — administration | MANAGEMENT_CONTROLLER |
| `consolidation:run:create` | Liasses consolidées — création | MANAGEMENT_CONTROLLER |
| `consolidation:run:read` | Liasses consolidées — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `consolidation:run:update` | Liasses consolidées — modification | MANAGEMENT_CONTROLLER |
| `consolidation:run:validate` | Liasses consolidées — validation | MANAGEMENT_CONTROLLER |

## Module `crm`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `crm:activity:admin` | Activités commerciales — administration | SALES_REP |
| `crm:activity:create` | Activités commerciales — création | SALES_REP |
| `crm:activity:read` | Activités commerciales — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `crm:activity:update` | Activités commerciales — modification | SALES_REP |
| `crm:activity:validate` | Activités commerciales — validation | SALES_REP |
| `crm:config:admin` | Paramétrage CRM — administration | KEY_USER_SALES, SALES_REP |
| `crm:config:create` | Paramétrage CRM — création | SALES_REP |
| `crm:config:read` | Paramétrage CRM — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `crm:config:update` | Paramétrage CRM — modification | SALES_REP |
| `crm:config:validate` | Paramétrage CRM — validation | SALES_REP |
| `crm:opportunity:admin` | Opportunités — administration | SALES_REP |
| `crm:opportunity:create` | Opportunités — création | SALES_REP |
| `crm:opportunity:read` | Opportunités — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `crm:opportunity:update` | Opportunités — modification | SALES_REP |
| `crm:opportunity:validate` | Opportunités — validation | SALES_REP |

## Module `customerportal`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `customerportal:account:admin` | Comptes du portail client — administration | KEY_USER_SALES |
| `customerportal:account:create` | Comptes du portail client — création | KEY_USER_SALES |
| `customerportal:account:read` | Comptes du portail client — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER |
| `customerportal:account:update` | Comptes du portail client — modification | KEY_USER_SALES |
| `customerportal:account:validate` | Comptes du portail client — validation | KEY_USER_SALES |
| `customerportal:portal:admin` | Portail client (accès externe) — administration | CUSTOMER_PORTAL |
| `customerportal:portal:create` | Portail client (accès externe) — création | CUSTOMER_PORTAL |
| `customerportal:portal:read` | Portail client (accès externe) — lecture | AUDITOR, CUSTOMER_PORTAL, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER |
| `customerportal:portal:update` | Portail client (accès externe) — modification | CUSTOMER_PORTAL |
| `customerportal:portal:validate` | Portail client (accès externe) — validation | CUSTOMER_PORTAL |

## Module `expenses`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `expenses:config:admin` | Paramétrage des notes de frais — administration | KEY_USER_HR |
| `expenses:config:create` | Paramétrage des notes de frais — création |  |
| `expenses:config:read` | Paramétrage des notes de frais — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `expenses:config:update` | Paramétrage des notes de frais — modification |  |
| `expenses:config:validate` | Paramétrage des notes de frais — validation | HR_MANAGER |
| `expenses:control:admin` | Contrôle comptable des notes de frais — administration |  |
| `expenses:control:create` | Contrôle comptable des notes de frais — création |  |
| `expenses:control:read` | Contrôle comptable des notes de frais — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `expenses:control:update` | Contrôle comptable des notes de frais — modification |  |
| `expenses:control:validate` | Contrôle comptable des notes de frais — validation | ACCOUNTANT, HR_MANAGER |
| `expenses:payment:admin` | Remboursement des notes de frais — administration |  |
| `expenses:payment:create` | Remboursement des notes de frais — création | TREASURER |
| `expenses:payment:read` | Remboursement des notes de frais — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `expenses:payment:update` | Remboursement des notes de frais — modification |  |
| `expenses:payment:validate` | Remboursement des notes de frais — validation | HR_MANAGER |
| `expenses:report:admin` | Notes de frais — administration |  |
| `expenses:report:create` | Notes de frais — création | EMPLOYEE |
| `expenses:report:read` | Notes de frais — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, TREASURER |
| `expenses:report:update` | Notes de frais — modification |  |
| `expenses:report:validate` | Notes de frais — validation | HR_MANAGER |

## Module `finance`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `finance:account:admin` | Plan comptable — administration | ACCOUNTANT |
| `finance:account:create` | Plan comptable — création | ACCOUNTANT |
| `finance:account:read` | Plan comptable — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:account:update` | Plan comptable — modification | ACCOUNTANT |
| `finance:account:validate` | Plan comptable — validation | ACCOUNTANT |
| `finance:analytic:admin` | Analytique — administration | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:analytic:create` | Analytique — création | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:analytic:read` | Analytique — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:analytic:update` | Analytique — modification | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:analytic:validate` | Analytique — validation | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:closing:admin` | Périodes et clôtures — administration | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:closing:create` | Périodes et clôtures — création | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:closing:read` | Périodes et clôtures — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:closing:update` | Périodes et clôtures — modification | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:closing:validate` | Périodes et clôtures — validation | ACCOUNTANT, MANAGEMENT_CONTROLLER |
| `finance:config:admin` | Paramétrage comptable — administration | ACCOUNTANT, KEY_USER_FINANCE |
| `finance:config:create` | Paramétrage comptable — création | ACCOUNTANT |
| `finance:config:read` | Paramétrage comptable — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:config:update` | Paramétrage comptable — modification | ACCOUNTANT |
| `finance:config:validate` | Paramétrage comptable — validation | ACCOUNTANT |
| `finance:journal:admin` | Écritures — administration | ACCOUNTANT |
| `finance:journal:create` | Écritures — création | ACCOUNTANT |
| `finance:journal:read` | Écritures — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:journal:update` | Écritures — modification | ACCOUNTANT |
| `finance:journal:validate` | Écritures — validation | ACCOUNTANT |
| `finance:lettering:admin` | Lettrage — administration | ACCOUNTANT |
| `finance:lettering:create` | Lettrage — création | ACCOUNTANT |
| `finance:lettering:read` | Lettrage — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:lettering:update` | Lettrage — modification | ACCOUNTANT |
| `finance:lettering:validate` | Lettrage — validation | ACCOUNTANT |
| `finance:report:admin` | États financiers — administration | ACCOUNTANT |
| `finance:report:create` | États financiers — création | ACCOUNTANT |
| `finance:report:read` | États financiers — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `finance:report:update` | États financiers — modification | ACCOUNTANT |
| `finance:report:validate` | États financiers — validation | ACCOUNTANT |

## Module `hr`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `hr:absence:admin` | Absences — administration | HR_MANAGER |
| `hr:absence:create` | Absences — création | HR_MANAGER, KEY_USER_HR, PAYROLL_OFFICER |
| `hr:absence:read` | Absences — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:absence:update` | Absences — modification | HR_MANAGER |
| `hr:absence:validate` | Absences — validation | HR_MANAGER |
| `hr:config:admin` | Paramétrage RH — administration | HR_MANAGER, KEY_USER_HR |
| `hr:config:create` | Paramétrage RH — création | HR_MANAGER |
| `hr:config:read` | Paramétrage RH — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:config:update` | Paramétrage RH — modification | HR_MANAGER |
| `hr:config:validate` | Paramétrage RH — validation | HR_MANAGER |
| `hr:document:admin` | Documents RH — administration | HR_MANAGER |
| `hr:document:create` | Documents RH — création | HR_MANAGER, KEY_USER_HR |
| `hr:document:read` | Documents RH — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:document:update` | Documents RH — modification | HR_MANAGER |
| `hr:document:validate` | Documents RH — validation | HR_MANAGER |
| `hr:employee:admin` | Dossiers salariés — administration | HR_MANAGER |
| `hr:employee:create` | Dossiers salariés — création | HR_MANAGER, KEY_USER_HR |
| `hr:employee:read` | Dossiers salariés — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER, SECURITY_ADMIN |
| `hr:employee:update` | Dossiers salariés — modification | HR_MANAGER, KEY_USER_HR |
| `hr:employee:validate` | Dossiers salariés — validation | HR_MANAGER |
| `hr:evaluation:admin` | Évaluations annuelles — administration | EXECUTIVE, HR_MANAGER |
| `hr:evaluation:create` | Évaluations annuelles — création | HR_MANAGER |
| `hr:evaluation:read` | Évaluations annuelles — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:evaluation:update` | Évaluations annuelles — modification | HR_MANAGER |
| `hr:evaluation:validate` | Évaluations annuelles — validation | HR_MANAGER |
| `hr:exit:admin` | Sorties et soldes de tout compte — administration | HR_MANAGER |
| `hr:exit:create` | Sorties et soldes de tout compte — création | HR_MANAGER, KEY_USER_HR |
| `hr:exit:read` | Sorties et soldes de tout compte — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:exit:update` | Sorties et soldes de tout compte — modification | HR_MANAGER, KEY_USER_HR |
| `hr:exit:validate` | Sorties et soldes de tout compte — validation | HR_MANAGER |
| `hr:leave:admin` | Congés — administration | HR_MANAGER, KEY_USER_HR |
| `hr:leave:create` | Congés — création | EMPLOYEE, HR_MANAGER, KEY_USER_HR |
| `hr:leave:read` | Congés — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:leave:update` | Congés — modification | HR_MANAGER, KEY_USER_HR |
| `hr:leave:validate` | Congés — validation | HR_MANAGER |
| `hr:offer:admin` | Demandes d’embauche et promesses — administration | HR_MANAGER |
| `hr:offer:create` | Demandes d’embauche et promesses — création | HR_MANAGER, KEY_USER_HR, MAINTENANCE_MANAGER, PRODUCTION_LEAD |
| `hr:offer:read` | Demandes d’embauche et promesses — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:offer:update` | Demandes d’embauche et promesses — modification | HR_MANAGER |
| `hr:offer:validate` | Demandes d’embauche et promesses — validation | HR_MANAGER |
| `hr:organisation:admin` | Organisation, postes et grilles — administration | HR_MANAGER, KEY_USER_HR |
| `hr:organisation:create` | Organisation, postes et grilles — création | HR_MANAGER, KEY_USER_HR |
| `hr:organisation:read` | Organisation, postes et grilles — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:organisation:update` | Organisation, postes et grilles — modification | HR_MANAGER, KEY_USER_HR |
| `hr:organisation:validate` | Organisation, postes et grilles — validation | HR_MANAGER, KEY_USER_HR |
| `hr:report:admin` | Reporting RH — administration | HR_MANAGER |
| `hr:report:create` | Reporting RH — création | HR_MANAGER |
| `hr:report:read` | Reporting RH — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER |
| `hr:report:update` | Reporting RH — modification | HR_MANAGER |
| `hr:report:validate` | Reporting RH — validation | HR_MANAGER |
| `hr:skill:admin` | Compétences et habilitations — administration | HR_MANAGER, KEY_USER_HR |
| `hr:skill:create` | Compétences et habilitations — création | HR_MANAGER, KEY_USER_HR |
| `hr:skill:read` | Compétences et habilitations — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:skill:update` | Compétences et habilitations — modification | HR_MANAGER, KEY_USER_HR |
| `hr:skill:validate` | Compétences et habilitations — validation | HR_MANAGER, KEY_USER_HR |
| `hr:training:admin` | Formations — administration | HR_MANAGER |
| `hr:training:create` | Formations — création | HR_MANAGER, KEY_USER_HR |
| `hr:training:read` | Formations — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `hr:training:update` | Formations — modification | HR_MANAGER, KEY_USER_HR |
| `hr:training:validate` | Formations — validation | HR_MANAGER |

## Module `importtransit`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `importtransit:config:admin` | Paramétrage import — administration | BUYER, KEY_USER_PURCHASING |
| `importtransit:config:create` | Paramétrage import — création | BUYER |
| `importtransit:config:read` | Paramétrage import — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `importtransit:config:update` | Paramétrage import — modification | BUYER |
| `importtransit:config:validate` | Paramétrage import — validation | BUYER |
| `importtransit:cost:admin` | Frais d’approche — administration | BUYER |
| `importtransit:cost:create` | Frais d’approche — création | BUYER |
| `importtransit:cost:read` | Frais d’approche — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `importtransit:cost:update` | Frais d’approche — modification | BUYER |
| `importtransit:cost:validate` | Frais d’approche — validation | BUYER |
| `importtransit:customs:admin` | Dédouanement — administration | BUYER |
| `importtransit:customs:create` | Dédouanement — création | BUYER |
| `importtransit:customs:read` | Dédouanement — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `importtransit:customs:update` | Dédouanement — modification | BUYER |
| `importtransit:customs:validate` | Dédouanement — validation | BUYER |
| `importtransit:file:admin` | Dossiers d’importation — administration | BUYER |
| `importtransit:file:create` | Dossiers d’importation — création | BUYER |
| `importtransit:file:read` | Dossiers d’importation — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `importtransit:file:update` | Dossiers d’importation — modification | BUYER |
| `importtransit:file:validate` | Dossiers d’importation — validation | BUYER |

## Module `integration`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `integration:apiclient:admin` | Clients API — administration | ERP_ADMIN |
| `integration:apiclient:create` | Clients API — création | ERP_ADMIN |
| `integration:apiclient:read` | Clients API — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `integration:apiclient:update` | Clients API — modification | ERP_ADMIN |
| `integration:apiclient:validate` | Clients API — validation | ERP_ADMIN, SECURITY_ADMIN |
| `integration:interface:admin` | Fiches interface — administration | ERP_ADMIN |
| `integration:interface:create` | Fiches interface — création | ERP_ADMIN |
| `integration:interface:read` | Fiches interface — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `integration:interface:update` | Fiches interface — modification | ERP_ADMIN |
| `integration:interface:validate` | Fiches interface — validation | ERP_ADMIN, SECURITY_ADMIN |
| `integration:message:admin` | Journal des messages d'interface — administration | ERP_ADMIN |
| `integration:message:create` | Journal des messages d'interface — création | ERP_ADMIN |
| `integration:message:read` | Journal des messages d'interface — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_PURCHASING, KEY_USER_SALES, MANAGEMENT_CONTROLLER |
| `integration:message:update` | Journal des messages d'interface — modification | ERP_ADMIN |
| `integration:message:validate` | Journal des messages d'interface — validation | ERP_ADMIN, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_PURCHASING, KEY_USER_SALES |
| `integration:monitoring:read` | Supervision technique | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |

## Module `inventory`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `inventory:adjustment:admin` | Ajustements d’inventaire — administration | EXECUTIVE |
| `inventory:adjustment:create` | Ajustements d’inventaire — création | EXECUTIVE |
| `inventory:adjustment:read` | Ajustements d’inventaire — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:adjustment:update` | Ajustements d’inventaire — modification | EXECUTIVE |
| `inventory:adjustment:validate` | Ajustements d’inventaire — validation | EXECUTIVE, MANAGEMENT_CONTROLLER |
| `inventory:config:admin` | Paramétrage stocks — administration | KEY_USER_INVENTORY |
| `inventory:config:create` | Paramétrage stocks — création |  |
| `inventory:config:read` | Paramétrage stocks — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:config:update` | Paramétrage stocks — modification |  |
| `inventory:config:validate` | Paramétrage stocks — validation |  |
| `inventory:count:admin` | Inventaires — administration | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:count:create` | Inventaires — création | KEY_USER_INVENTORY, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:count:read` | Inventaires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:count:update` | Inventaires — modification | KEY_USER_INVENTORY, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:count:validate` | Inventaires — validation | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:lot:admin` | Lots et statut qualité — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `inventory:lot:create` | Lots et statut qualité — création | KEY_USER_QUALITY, QUALITY_MANAGER |
| `inventory:lot:read` | Lots et statut qualité — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:lot:update` | Lots et statut qualité — modification | KEY_USER_QUALITY, QUALITY_MANAGER |
| `inventory:lot:validate` | Lots et statut qualité — validation | KEY_USER_QUALITY, QUALITY_MANAGER |
| `inventory:movement:admin` | Mouvements de stock — administration | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:movement:create` | Mouvements de stock — création | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:movement:read` | Mouvements de stock — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:movement:update` | Mouvements de stock — modification | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:movement:validate` | Mouvements de stock — validation | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:reservation:admin` | Réservations de stock — administration | KEY_USER_INVENTORY |
| `inventory:reservation:create` | Réservations de stock — création | KEY_USER_INVENTORY |
| `inventory:reservation:read` | Réservations de stock — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:reservation:update` | Réservations de stock — modification | KEY_USER_INVENTORY |
| `inventory:reservation:validate` | Réservations de stock — validation | KEY_USER_INVENTORY |
| `inventory:scrap:admin` | Rebuts au-delà du seuil — administration | EXECUTIVE |
| `inventory:scrap:create` | Rebuts au-delà du seuil — création | EXECUTIVE, QUALITY_MANAGER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:scrap:read` | Rebuts au-delà du seuil — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:scrap:update` | Rebuts au-delà du seuil — modification | EXECUTIVE |
| `inventory:scrap:validate` | Rebuts au-delà du seuil — validation | EXECUTIVE |
| `inventory:transfer:admin` | Transferts inter-sites — administration | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:transfer:create` | Transferts inter-sites — création | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:transfer:read` | Transferts inter-sites — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:transfer:update` | Transferts inter-sites — modification | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:transfer:validate` | Transferts inter-sites — validation | KEY_USER_INVENTORY, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:valuation:admin` | Valorisation des stocks — administration | EXECUTIVE |
| `inventory:valuation:create` | Valorisation des stocks — création | MANAGEMENT_CONTROLLER |
| `inventory:valuation:read` | Valorisation des stocks — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_INVENTORY, KEY_USER_QUALITY, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `inventory:valuation:update` | Valorisation des stocks — modification | MANAGEMENT_CONTROLLER |
| `inventory:valuation:validate` | Valorisation des stocks — validation | KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |

## Module `livestock`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `livestock:animal:admin` | Animaux — administration | PRODUCTION_LEAD |
| `livestock:animal:create` | Animaux — création | PRODUCTION_LEAD |
| `livestock:animal:read` | Animaux — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, KEY_USER_SALES, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, QUALITY_MANAGER |
| `livestock:animal:update` | Animaux — modification | PRODUCTION_LEAD |
| `livestock:animal:validate` | Animaux — validation | PRODUCTION_LEAD |
| `livestock:config:admin` | Paramétrage bétail (parcs) — administration | KEY_USER_PRODUCTION |
| `livestock:config:create` | Paramétrage bétail (parcs) — création |  |
| `livestock:config:read` | Paramétrage bétail (parcs) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER |
| `livestock:config:update` | Paramétrage bétail (parcs) — modification |  |
| `livestock:config:validate` | Paramétrage bétail (parcs) — validation |  |
| `livestock:inspection:admin` | Inspections vétérinaires — administration | QUALITY_MANAGER |
| `livestock:inspection:create` | Inspections vétérinaires — création | QUALITY_MANAGER |
| `livestock:inspection:read` | Inspections vétérinaires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `livestock:inspection:update` | Inspections vétérinaires — modification | QUALITY_MANAGER |
| `livestock:inspection:validate` | Inspections vétérinaires — validation | QUALITY_MANAGER |
| `livestock:purchase:admin` | Achats de vif — administration | BUYER |
| `livestock:purchase:create` | Achats de vif — création | BUYER |
| `livestock:purchase:read` | Achats de vif — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER |
| `livestock:purchase:update` | Achats de vif — modification | BUYER |
| `livestock:purchase:validate` | Achats de vif — validation | BUYER |
| `livestock:sale:admin` | Ventes de vif — administration | KEY_USER_SALES |
| `livestock:sale:create` | Ventes de vif — création | KEY_USER_SALES |
| `livestock:sale:read` | Ventes de vif — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, KEY_USER_SALES, MANAGEMENT_CONTROLLER |
| `livestock:sale:update` | Ventes de vif — modification | KEY_USER_SALES |
| `livestock:sale:validate` | Ventes de vif — validation | KEY_USER_SALES |
| `livestock:slaughter:admin` | Abattage — administration | PRODUCTION_LEAD |
| `livestock:slaughter:create` | Abattage — création | PRODUCTION_LEAD |
| `livestock:slaughter:read` | Abattage — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD |
| `livestock:slaughter:update` | Abattage — modification | PRODUCTION_LEAD |
| `livestock:slaughter:validate` | Abattage — validation | PRODUCTION_LEAD |

## Module `logistics`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `logistics:config:admin` | Paramétrage transport (flotte, chauffeurs) — administration | KEY_USER_SALES, KEY_USER_WAREHOUSE |
| `logistics:config:create` | Paramétrage transport (flotte, chauffeurs) — création | KEY_USER_WAREHOUSE |
| `logistics:config:read` | Paramétrage transport (flotte, chauffeurs) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER |
| `logistics:config:update` | Paramétrage transport (flotte, chauffeurs) — modification | KEY_USER_WAREHOUSE |
| `logistics:config:validate` | Paramétrage transport (flotte, chauffeurs) — validation | KEY_USER_WAREHOUSE |
| `logistics:delivery:admin` | Livraisons et émargements — administration | STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:delivery:create` | Livraisons et émargements — création | STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:delivery:read` | Livraisons et émargements — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:delivery:update` | Livraisons et émargements — modification | STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:delivery:validate` | Livraisons et émargements — validation | STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:trip:admin` | Tournées de livraison — administration |  |
| `logistics:trip:create` | Tournées de livraison — création | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `logistics:trip:read` | Tournées de livraison — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `logistics:trip:update` | Tournées de livraison — modification | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `logistics:trip:validate` | Tournées de livraison — validation | QUALITY_MANAGER |

## Module `maintenance`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `maintenance:acceptance:admin` | Recette et remise en service — administration |  |
| `maintenance:acceptance:create` | Recette et remise en service — création |  |
| `maintenance:acceptance:read` | Recette et remise en service — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:acceptance:update` | Recette et remise en service — modification |  |
| `maintenance:acceptance:validate` | Recette et remise en service — validation | PRODUCTION_LEAD |
| `maintenance:closing:admin` | Clôture et valorisation des OT — administration |  |
| `maintenance:closing:create` | Clôture et valorisation des OT — création |  |
| `maintenance:closing:read` | Clôture et valorisation des OT — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:closing:update` | Clôture et valorisation des OT — modification |  |
| `maintenance:closing:validate` | Clôture et valorisation des OT — validation | KEY_USER_MAINTENANCE |
| `maintenance:config:admin` | Paramétrage maintenance — administration | KEY_USER_MAINTENANCE |
| `maintenance:config:create` | Paramétrage maintenance — création |  |
| `maintenance:config:read` | Paramétrage maintenance — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:config:update` | Paramétrage maintenance — modification |  |
| `maintenance:config:validate` | Paramétrage maintenance — validation |  |
| `maintenance:contract:admin` | Contrats prestataires — administration |  |
| `maintenance:contract:create` | Contrats prestataires — création | MAINTENANCE_MANAGER |
| `maintenance:contract:read` | Contrats prestataires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:contract:update` | Contrats prestataires — modification | MAINTENANCE_MANAGER |
| `maintenance:contract:validate` | Contrats prestataires — validation | KEY_USER_MAINTENANCE |
| `maintenance:contractorreport:admin` | Bons d’intervention des prestataires — administration |  |
| `maintenance:contractorreport:create` | Bons d’intervention des prestataires — création | MAINTENANCE_TECHNICIAN |
| `maintenance:contractorreport:read` | Bons d’intervention des prestataires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:contractorreport:update` | Bons d’intervention des prestataires — modification |  |
| `maintenance:contractorreport:validate` | Bons d’intervention des prestataires — validation | MAINTENANCE_MANAGER |
| `maintenance:costing:admin` | Analyse des coûts et indicateurs — administration | MANAGEMENT_CONTROLLER |
| `maintenance:costing:create` | Analyse des coûts et indicateurs — création | MANAGEMENT_CONTROLLER |
| `maintenance:costing:read` | Analyse des coûts et indicateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:costing:update` | Analyse des coûts et indicateurs — modification | MANAGEMENT_CONTROLLER |
| `maintenance:costing:validate` | Analyse des coûts et indicateurs — validation | MANAGEMENT_CONTROLLER |
| `maintenance:counter:admin` | Compteurs et relevés — administration | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:counter:create` | Compteurs et relevés — création | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN |
| `maintenance:counter:read` | Compteurs et relevés — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:counter:update` | Compteurs et relevés — modification | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:counter:validate` | Compteurs et relevés — validation | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:diagnosis:admin` | Diagnostics — administration | MAINTENANCE_MANAGER |
| `maintenance:diagnosis:create` | Diagnostics — création | MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN |
| `maintenance:diagnosis:read` | Diagnostics — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:diagnosis:update` | Diagnostics — modification | MAINTENANCE_MANAGER |
| `maintenance:diagnosis:validate` | Diagnostics — validation | MAINTENANCE_MANAGER |
| `maintenance:equipment:admin` | Équipements et arborescence — administration | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:equipment:create` | Équipements et arborescence — création | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:equipment:read` | Équipements et arborescence — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD |
| `maintenance:equipment:update` | Équipements et arborescence — modification | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:equipment:validate` | Équipements et arborescence — validation | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:issue:admin` | Sorties de pièces de rechange — administration |  |
| `maintenance:issue:create` | Sorties de pièces de rechange — création | STOREKEEPER |
| `maintenance:issue:read` | Sorties de pièces de rechange — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:issue:update` | Sorties de pièces de rechange — modification |  |
| `maintenance:issue:validate` | Sorties de pièces de rechange — validation |  |
| `maintenance:permit:admin` | Permis de travail et consignation — administration | MAINTENANCE_MANAGER |
| `maintenance:permit:create` | Permis de travail et consignation — création | MAINTENANCE_MANAGER |
| `maintenance:permit:read` | Permis de travail et consignation — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:permit:update` | Permis de travail et consignation — modification | MAINTENANCE_MANAGER |
| `maintenance:permit:validate` | Permis de travail et consignation — validation | MAINTENANCE_MANAGER |
| `maintenance:plan:admin` | Plans de maintenance préventive — administration | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:plan:create` | Plans de maintenance préventive — création | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:plan:read` | Plans de maintenance préventive — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:plan:update` | Plans de maintenance préventive — modification | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:plan:validate` | Plans de maintenance préventive — validation | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:request:admin` | Demandes d’intervention — administration | MAINTENANCE_MANAGER |
| `maintenance:request:create` | Demandes d’intervention — création | MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, PRODUCTION_LEAD, QUALITY_MANAGER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `maintenance:request:read` | Demandes d’intervention — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD |
| `maintenance:request:update` | Demandes d’intervention — modification | MAINTENANCE_MANAGER |
| `maintenance:request:validate` | Demandes d’intervention — validation | MAINTENANCE_MANAGER |
| `maintenance:sparepart:admin` | Pièces de rechange (points de commande) — administration | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:sparepart:create` | Pièces de rechange (points de commande) — création | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:sparepart:read` | Pièces de rechange (points de commande) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER |
| `maintenance:sparepart:update` | Pièces de rechange (points de commande) — modification | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:sparepart:validate` | Pièces de rechange (points de commande) — validation | KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER |
| `maintenance:stop:admin` | Arrêts programmés des équipements — administration |  |
| `maintenance:stop:create` | Arrêts programmés des équipements — création | MAINTENANCE_MANAGER |
| `maintenance:stop:read` | Arrêts programmés des équipements — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER |
| `maintenance:stop:update` | Arrêts programmés des équipements — modification | MAINTENANCE_MANAGER |
| `maintenance:stop:validate` | Arrêts programmés des équipements — validation | PRODUCTION_LEAD |
| `maintenance:workorder:admin` | Ordres de travail — administration | MAINTENANCE_MANAGER |
| `maintenance:workorder:create` | Ordres de travail — création | MAINTENANCE_MANAGER |
| `maintenance:workorder:read` | Ordres de travail — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_MAINTENANCE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, STOREKEEPER |
| `maintenance:workorder:update` | Ordres de travail — modification | MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN |
| `maintenance:workorder:validate` | Ordres de travail — validation | MAINTENANCE_MANAGER |

## Module `masterdata`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `masterdata:bankaccount:admin` | RIB des tiers — administration | ERP_ADMIN |
| `masterdata:bankaccount:create` | RIB des tiers — création |  |
| `masterdata:bankaccount:read` | RIB des tiers — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, TREASURER, WAREHOUSE_TEAM_LEAD |
| `masterdata:bankaccount:update` | RIB des tiers — modification | ACCOUNTANT |
| `masterdata:bankaccount:validate` | RIB des tiers — validation | KEY_USER_FINANCE |
| `masterdata:family:admin` | Familles d'articles — administration | ERP_ADMIN, KEY_USER_INVENTORY |
| `masterdata:family:create` | Familles d'articles — création | KEY_USER_INVENTORY |
| `masterdata:family:read` | Familles d'articles — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:family:update` | Familles d'articles — modification | KEY_USER_INVENTORY |
| `masterdata:family:validate` | Familles d'articles — validation | KEY_USER_INVENTORY |
| `masterdata:governance:admin` | Gouvernance des données — administration | ERP_ADMIN |
| `masterdata:governance:create` | Gouvernance des données — création |  |
| `masterdata:governance:read` | Gouvernance des données — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:governance:update` | Gouvernance des données — modification |  |
| `masterdata:governance:validate` | Gouvernance des données — validation |  |
| `masterdata:item:admin` | Articles — administration | ERP_ADMIN, KEY_USER_INVENTORY |
| `masterdata:item:create` | Articles — création | BUYER, KEY_USER_INVENTORY |
| `masterdata:item:read` | Articles — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:item:update` | Articles — modification | KEY_USER_INVENTORY |
| `masterdata:item:validate` | Articles — validation | KEY_USER_INVENTORY |
| `masterdata:location:admin` | Zones et emplacements — administration | ERP_ADMIN, KEY_USER_WAREHOUSE |
| `masterdata:location:create` | Zones et emplacements — création | KEY_USER_WAREHOUSE |
| `masterdata:location:read` | Zones et emplacements — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:location:update` | Zones et emplacements — modification | KEY_USER_WAREHOUSE |
| `masterdata:location:validate` | Zones et emplacements — validation | KEY_USER_WAREHOUSE |
| `masterdata:partner:admin` | Tiers — administration | ERP_ADMIN, KEY_USER_FINANCE |
| `masterdata:partner:create` | Tiers — création | BUYER, KEY_USER_FINANCE, SALES_REP |
| `masterdata:partner:read` | Tiers — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, TREASURER, WAREHOUSE_TEAM_LEAD |
| `masterdata:partner:update` | Tiers — modification | ACCOUNTANT, KEY_USER_FINANCE |
| `masterdata:partner:validate` | Tiers — validation | KEY_USER_FINANCE |
| `masterdata:uom:admin` | Unités — administration | ERP_ADMIN, KEY_USER_INVENTORY |
| `masterdata:uom:create` | Unités — création | KEY_USER_INVENTORY |
| `masterdata:uom:read` | Unités — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:uom:update` | Unités — modification | KEY_USER_INVENTORY |
| `masterdata:uom:validate` | Unités — validation | KEY_USER_INVENTORY |
| `masterdata:warehouse:admin` | Entrepôts — administration | ERP_ADMIN, KEY_USER_WAREHOUSE |
| `masterdata:warehouse:create` | Entrepôts — création | KEY_USER_WAREHOUSE |
| `masterdata:warehouse:read` | Entrepôts — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, SALES_REP, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `masterdata:warehouse:update` | Entrepôts — modification | KEY_USER_WAREHOUSE |
| `masterdata:warehouse:validate` | Entrepôts — validation | KEY_USER_WAREHOUSE |

## Module `payroll`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `payroll:config:admin` | Paramétrage paie (rubriques, barème IRG) — administration | KEY_USER_HR, PAYROLL_OFFICER |
| `payroll:config:create` | Paramétrage paie (rubriques, barème IRG) — création | PAYROLL_OFFICER |
| `payroll:config:read` | Paramétrage paie (rubriques, barème IRG) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER |
| `payroll:config:update` | Paramétrage paie (rubriques, barème IRG) — modification | PAYROLL_OFFICER |
| `payroll:config:validate` | Paramétrage paie (rubriques, barème IRG) — validation | PAYROLL_OFFICER |
| `payroll:element:admin` | Éléments variables de paie — administration | PAYROLL_OFFICER |
| `payroll:element:create` | Éléments variables de paie — création | PAYROLL_OFFICER |
| `payroll:element:read` | Éléments variables de paie — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER |
| `payroll:element:update` | Éléments variables de paie — modification | PAYROLL_OFFICER |
| `payroll:element:validate` | Éléments variables de paie — validation | PAYROLL_OFFICER |
| `payroll:enrolment:admin` | Entrée en paie — administration |  |
| `payroll:enrolment:create` | Entrée en paie — création |  |
| `payroll:enrolment:read` | Entrée en paie — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `payroll:enrolment:update` | Entrée en paie — modification |  |
| `payroll:enrolment:validate` | Entrée en paie — validation | HR_MANAGER |
| `payroll:payment:admin` | Virement des salaires — administration |  |
| `payroll:payment:create` | Virement des salaires — création | TREASURER |
| `payroll:payment:read` | Virement des salaires — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER, TREASURER |
| `payroll:payment:update` | Virement des salaires — modification |  |
| `payroll:payment:validate` | Virement des salaires — validation |  |
| `payroll:payslip:admin` | Bulletins de paie — administration |  |
| `payroll:payslip:create` | Bulletins de paie — création |  |
| `payroll:payslip:read` | Bulletins de paie — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER |
| `payroll:payslip:update` | Bulletins de paie — modification |  |
| `payroll:payslip:validate` | Bulletins de paie — validation |  |
| `payroll:run:admin` | Calcul et validation de la paie — administration |  |
| `payroll:run:create` | Calcul et validation de la paie — création | PAYROLL_OFFICER |
| `payroll:run:read` | Calcul et validation de la paie — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER, PAYROLL_OFFICER, TREASURER |
| `payroll:run:update` | Calcul et validation de la paie — modification | PAYROLL_OFFICER |
| `payroll:run:validate` | Calcul et validation de la paie — validation | HR_MANAGER |
| `payroll:self:admin` | Mes bulletins (libre-service) — administration |  |
| `payroll:self:create` | Mes bulletins (libre-service) — création |  |
| `payroll:self:read` | Mes bulletins (libre-service) — lecture | AUDITOR, EMPLOYEE, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_HR, MANAGEMENT_CONTROLLER |
| `payroll:self:update` | Mes bulletins (libre-service) — modification |  |
| `payroll:self:validate` | Mes bulletins (libre-service) — validation |  |

## Module `planning`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `planning:forecast:admin` | Prévisions de ventes — administration | PRODUCTION_PLANNER |
| `planning:forecast:create` | Prévisions de ventes — création | PRODUCTION_PLANNER, SALES_REP |
| `planning:forecast:read` | Prévisions de ventes — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, SALES_REP |
| `planning:forecast:update` | Prévisions de ventes — modification | PRODUCTION_PLANNER, SALES_REP |
| `planning:forecast:validate` | Prévisions de ventes — validation | PRODUCTION_PLANNER |
| `planning:mrp:admin` | Calcul des besoins (CBN) — administration | PRODUCTION_PLANNER |
| `planning:mrp:create` | Calcul des besoins (CBN) — création | PRODUCTION_PLANNER |
| `planning:mrp:read` | Calcul des besoins (CBN) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER |
| `planning:mrp:update` | Calcul des besoins (CBN) — modification | PRODUCTION_PLANNER |
| `planning:mrp:validate` | Calcul des besoins (CBN) — validation | PRODUCTION_PLANNER |
| `planning:schedule:admin` | Ordonnancement — administration | PRODUCTION_PLANNER |
| `planning:schedule:create` | Ordonnancement — création | PRODUCTION_PLANNER |
| `planning:schedule:read` | Ordonnancement — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER |
| `planning:schedule:update` | Ordonnancement — modification | PRODUCTION_PLANNER |
| `planning:schedule:validate` | Ordonnancement — validation | PRODUCTION_PLANNER |

## Module `platform`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `platform:accessreview:admin` | Revue des droits — administration | SECURITY_ADMIN |
| `platform:accessreview:create` | Revue des droits — création | SECURITY_ADMIN |
| `platform:accessreview:read` | Revue des droits — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:accessreview:update` | Revue des droits — modification | SECURITY_ADMIN |
| `platform:accessreview:validate` | Revue des droits — validation | SECURITY_ADMIN |
| `platform:assignment:admin` | Affectations de rôles — administration | SECURITY_ADMIN |
| `platform:assignment:create` | Affectations de rôles — création | SECURITY_ADMIN |
| `platform:assignment:read` | Affectations de rôles — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:assignment:update` | Affectations de rôles — modification | SECURITY_ADMIN |
| `platform:assignment:validate` | Affectations de rôles — validation | SECURITY_ADMIN |
| `platform:audit:admin` | Journal d'audit — administration | SECURITY_ADMIN |
| `platform:audit:create` | Journal d'audit — création | SECURITY_ADMIN |
| `platform:audit:read` | Journal d'audit — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:audit:update` | Journal d'audit — modification | SECURITY_ADMIN |
| `platform:audit:validate` | Journal d'audit — validation | SECURITY_ADMIN |
| `platform:config:admin` | Paramétrage général — administration | ERP_ADMIN |
| `platform:config:create` | Paramétrage général — création | ERP_ADMIN |
| `platform:config:read` | Paramétrage général — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:config:update` | Paramétrage général — modification | ERP_ADMIN |
| `platform:config:validate` | Paramétrage général — validation | ERP_ADMIN |
| `platform:console:admin` | Console technique — administration | ERP_ADMIN |
| `platform:console:create` | Console technique — création | ERP_ADMIN |
| `platform:console:read` | Console technique — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:console:update` | Console technique — modification | ERP_ADMIN |
| `platform:console:validate` | Console technique — validation | ERP_ADMIN |
| `platform:dms:admin` | GED — administration |  |
| `platform:dms:create` | GED — création | ACCOUNTANT, EMPLOYEE, HR_MANAGER, KEY_USER_HR, KEY_USER_QUALITY, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER, SUPPLIER_PORTAL, WAREHOUSE_TEAM_LEAD |
| `platform:dms:read` | GED — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, HR_MANAGER, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `platform:dms:update` | GED — modification | ACCOUNTANT |
| `platform:dms:validate` | GED — validation |  |
| `platform:export:admin` | Exports — administration |  |
| `platform:export:create` | Exports — création |  |
| `platform:export:read` | Exports — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:export:update` | Exports — modification |  |
| `platform:export:validate` | Exports — validation |  |
| `platform:helpdesk:admin` | Support ERP — administration | ERP_ADMIN |
| `platform:helpdesk:create` | Support ERP — création | ERP_ADMIN |
| `platform:helpdesk:read` | Support ERP — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:helpdesk:update` | Support ERP — modification | ERP_ADMIN |
| `platform:helpdesk:validate` | Support ERP — validation | ERP_ADMIN |
| `platform:import:admin` | Imports — administration | ERP_ADMIN |
| `platform:import:create` | Imports — création | ERP_ADMIN, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE |
| `platform:import:read` | Imports — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_HR, KEY_USER_INVENTORY, KEY_USER_MAINTENANCE, KEY_USER_PRODUCTION, KEY_USER_PURCHASING, KEY_USER_QUALITY, KEY_USER_SALES, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER |
| `platform:import:update` | Imports — modification | ERP_ADMIN |
| `platform:import:validate` | Imports — validation | ERP_ADMIN |
| `platform:notification:admin` | Notifications — administration | ERP_ADMIN |
| `platform:notification:create` | Notifications — création | ERP_ADMIN |
| `platform:notification:read` | Notifications — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:notification:update` | Notifications — modification | ERP_ADMIN |
| `platform:notification:validate` | Notifications — validation | ERP_ADMIN |
| `platform:numbering:admin` | Numérotation — administration | ERP_ADMIN |
| `platform:numbering:create` | Numérotation — création | ERP_ADMIN |
| `platform:numbering:read` | Numérotation — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:numbering:update` | Numérotation — modification | ERP_ADMIN |
| `platform:numbering:validate` | Numérotation — validation | ERP_ADMIN |
| `platform:organization:admin` | Sociétés, sites, calendriers — administration | ERP_ADMIN |
| `platform:organization:create` | Sociétés, sites, calendriers — création | ERP_ADMIN |
| `platform:organization:read` | Sociétés, sites, calendriers — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:organization:update` | Sociétés, sites, calendriers — modification | ERP_ADMIN |
| `platform:organization:validate` | Sociétés, sites, calendriers — validation | ERP_ADMIN |
| `platform:parameter:admin` | Paramètres et règles de contrôle — administration | ERP_ADMIN |
| `platform:parameter:create` | Paramètres et règles de contrôle — création | ERP_ADMIN |
| `platform:parameter:read` | Paramètres et règles de contrôle — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:parameter:update` | Paramètres et règles de contrôle — modification | ERP_ADMIN |
| `platform:parameter:validate` | Paramètres et règles de contrôle — validation | ERP_ADMIN |
| `platform:role:admin` | Rôles — administration | SECURITY_ADMIN |
| `platform:role:create` | Rôles — création | SECURITY_ADMIN |
| `platform:role:read` | Rôles — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:role:update` | Rôles — modification | SECURITY_ADMIN |
| `platform:role:validate` | Rôles — validation | SECURITY_ADMIN |
| `platform:sod:admin` | Séparation des tâches — administration | SECURITY_ADMIN |
| `platform:sod:create` | Séparation des tâches — création | SECURITY_ADMIN |
| `platform:sod:read` | Séparation des tâches — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:sod:update` | Séparation des tâches — modification | SECURITY_ADMIN |
| `platform:sod:validate` | Séparation des tâches — validation | SECURITY_ADMIN |
| `platform:transport:admin` | Transport de paramétrage — administration | ERP_ADMIN |
| `platform:transport:create` | Transport de paramétrage — création | ERP_ADMIN |
| `platform:transport:read` | Transport de paramétrage — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:transport:update` | Transport de paramétrage — modification | ERP_ADMIN |
| `platform:transport:validate` | Transport de paramétrage — validation | ERP_ADMIN |
| `platform:user:admin` | Utilisateurs — administration | SECURITY_ADMIN |
| `platform:user:create` | Utilisateurs — création | SECURITY_ADMIN |
| `platform:user:read` | Utilisateurs — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER, SECURITY_ADMIN |
| `platform:user:update` | Utilisateurs — modification | SECURITY_ADMIN |
| `platform:user:validate` | Utilisateurs — validation | SECURITY_ADMIN |
| `platform:workflow:admin` | Circuits de validation — administration | ERP_ADMIN |
| `platform:workflow:create` | Circuits de validation — création | ERP_ADMIN |
| `platform:workflow:read` | Circuits de validation — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, MANAGEMENT_CONTROLLER |
| `platform:workflow:update` | Circuits de validation — modification | ERP_ADMIN |
| `platform:workflow:validate` | Circuits de validation — validation | ERP_ADMIN |

## Module `pos`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `pos:config:admin` | Paramétrage des caisses — administration | KEY_USER_SALES |
| `pos:config:create` | Paramétrage des caisses — création |  |
| `pos:config:read` | Paramétrage des caisses — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `pos:config:update` | Paramétrage des caisses — modification |  |
| `pos:config:validate` | Paramétrage des caisses — validation |  |
| `pos:register:admin` | Caisses des magasins — administration | KEY_USER_SALES |
| `pos:register:create` | Caisses des magasins — création | KEY_USER_SALES |
| `pos:register:read` | Caisses des magasins — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `pos:register:update` | Caisses des magasins — modification | KEY_USER_SALES |
| `pos:register:validate` | Caisses des magasins — validation | KEY_USER_SALES |
| `pos:session:admin` | Sessions de caisse — administration |  |
| `pos:session:create` | Sessions de caisse — création | SALES_REP |
| `pos:session:read` | Sessions de caisse — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `pos:session:update` | Sessions de caisse — modification | SALES_REP |
| `pos:session:validate` | Sessions de caisse — validation | KEY_USER_SALES |
| `pos:ticket:admin` | Tickets de caisse — administration | SALES_REP |
| `pos:ticket:create` | Tickets de caisse — création | SALES_REP |
| `pos:ticket:read` | Tickets de caisse — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP |
| `pos:ticket:update` | Tickets de caisse — modification | SALES_REP |
| `pos:ticket:validate` | Tickets de caisse — validation | SALES_REP |

## Module `production`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `production:bom:admin` | Nomenclatures — administration | KEY_USER_PRODUCTION |
| `production:bom:create` | Nomenclatures — création | KEY_USER_PRODUCTION |
| `production:bom:read` | Nomenclatures — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:bom:update` | Nomenclatures — modification | KEY_USER_PRODUCTION |
| `production:bom:validate` | Nomenclatures — validation | KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER |
| `production:config:admin` | Paramétrage production — administration | KEY_USER_PRODUCTION |
| `production:config:create` | Paramétrage production — création |  |
| `production:config:read` | Paramétrage production — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:config:update` | Paramétrage production — modification |  |
| `production:config:validate` | Paramétrage production — validation |  |
| `production:consumption:admin` | Consommations — administration |  |
| `production:consumption:create` | Consommations — création | STOREKEEPER |
| `production:consumption:read` | Consommations — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:consumption:update` | Consommations — modification |  |
| `production:consumption:validate` | Consommations — validation |  |
| `production:costing:admin` | Clôture et coûts de production — administration | MANAGEMENT_CONTROLLER |
| `production:costing:create` | Clôture et coûts de production — création | MANAGEMENT_CONTROLLER |
| `production:costing:read` | Clôture et coûts de production — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:costing:update` | Clôture et coûts de production — modification | MANAGEMENT_CONTROLLER |
| `production:costing:validate` | Clôture et coûts de production — validation | MANAGEMENT_CONTROLLER |
| `production:declaration:admin` | Déclarations de production — administration | PRODUCTION_LEAD |
| `production:declaration:create` | Déclarations de production — création | PRODUCTION_LEAD |
| `production:declaration:read` | Déclarations de production — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:declaration:update` | Déclarations de production — modification | PRODUCTION_LEAD |
| `production:declaration:validate` | Déclarations de production — validation | PRODUCTION_LEAD |
| `production:order:admin` | Ordres de fabrication — administration | PRODUCTION_PLANNER |
| `production:order:create` | Ordres de fabrication — création | PRODUCTION_PLANNER |
| `production:order:read` | Ordres de fabrication — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, STOREKEEPER |
| `production:order:update` | Ordres de fabrication — modification | PRODUCTION_LEAD, PRODUCTION_PLANNER |
| `production:order:validate` | Ordres de fabrication — validation | PRODUCTION_PLANNER |
| `production:routing:admin` | Gammes et postes — administration | KEY_USER_PRODUCTION |
| `production:routing:create` | Gammes et postes — création | KEY_USER_PRODUCTION |
| `production:routing:read` | Gammes et postes — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:routing:update` | Gammes et postes — modification | KEY_USER_PRODUCTION |
| `production:routing:validate` | Gammes et postes — validation | KEY_USER_PRODUCTION |
| `production:scale:admin` | Balances connectées et pesées — administration | KEY_USER_PRODUCTION |
| `production:scale:create` | Balances connectées et pesées — création | PRODUCTION_LEAD, STOREKEEPER |
| `production:scale:read` | Balances connectées et pesées — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, PRODUCTION_PLANNER, QUALITY_MANAGER, QUALITY_TECHNICIAN, STOREKEEPER |
| `production:scale:update` | Balances connectées et pesées — modification |  |
| `production:scale:validate` | Balances connectées et pesées — validation | KEY_USER_QUALITY, QUALITY_MANAGER |
| `production:subcontract:admin` | Ordres de sous-traitance — administration |  |
| `production:subcontract:create` | Ordres de sous-traitance — création | PRODUCTION_PLANNER |
| `production:subcontract:read` | Ordres de sous-traitance — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_PRODUCTION, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, QUALITY_MANAGER |
| `production:subcontract:update` | Ordres de sous-traitance — modification |  |
| `production:subcontract:validate` | Ordres de sous-traitance — validation |  |

## Module `purchasing`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `purchasing:budget:admin` | Visa budgétaire achats — administration |  |
| `purchasing:budget:create` | Visa budgétaire achats — création |  |
| `purchasing:budget:read` | Visa budgétaire achats — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:budget:update` | Visa budgétaire achats — modification |  |
| `purchasing:budget:validate` | Visa budgétaire achats — validation |  |
| `purchasing:config:admin` | Paramétrage achats — administration | KEY_USER_PURCHASING |
| `purchasing:config:create` | Paramétrage achats — création |  |
| `purchasing:config:read` | Paramétrage achats — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:config:update` | Paramétrage achats — modification |  |
| `purchasing:config:validate` | Paramétrage achats — validation |  |
| `purchasing:contract:admin` | Contrats fournisseurs — administration | BUYER |
| `purchasing:contract:create` | Contrats fournisseurs — création | BUYER |
| `purchasing:contract:read` | Contrats fournisseurs — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:contract:update` | Contrats fournisseurs — modification | BUYER |
| `purchasing:contract:validate` | Contrats fournisseurs — validation | BUYER, KEY_USER_PURCHASING |
| `purchasing:evaluation:admin` | Évaluation fournisseurs — administration | KEY_USER_PURCHASING |
| `purchasing:evaluation:create` | Évaluation fournisseurs — création | KEY_USER_PURCHASING |
| `purchasing:evaluation:read` | Évaluation fournisseurs — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:evaluation:update` | Évaluation fournisseurs — modification | KEY_USER_PURCHASING |
| `purchasing:evaluation:validate` | Évaluation fournisseurs — validation | KEY_USER_PURCHASING |
| `purchasing:invoice:admin` | Factures fournisseurs — administration | KEY_USER_FINANCE |
| `purchasing:invoice:create` | Factures fournisseurs — création | ACCOUNTANT |
| `purchasing:invoice:read` | Factures fournisseurs — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:invoice:update` | Factures fournisseurs — modification | ACCOUNTANT |
| `purchasing:invoice:validate` | Factures fournisseurs — validation | KEY_USER_FINANCE |
| `purchasing:order:admin` | Bons de commande — administration | BUYER |
| `purchasing:order:create` | Bons de commande — création | BUYER |
| `purchasing:order:read` | Bons de commande — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, STOREKEEPER |
| `purchasing:order:update` | Bons de commande — modification | BUYER |
| `purchasing:order:validate` | Bons de commande — validation | BUYER |
| `purchasing:receipt:admin` | Réceptions — administration |  |
| `purchasing:receipt:create` | Réceptions — création | STOREKEEPER |
| `purchasing:receipt:read` | Réceptions — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, STOREKEEPER |
| `purchasing:receipt:update` | Réceptions — modification | STOREKEEPER |
| `purchasing:receipt:validate` | Réceptions — validation | QUALITY_MANAGER |
| `purchasing:requisition:admin` | Demandes d’achat — administration | BUYER |
| `purchasing:requisition:create` | Demandes d’achat — création | BUYER, MAINTENANCE_TECHNICIAN, PRODUCTION_PLANNER, QUALITY_MANAGER, WAREHOUSE_TEAM_LEAD |
| `purchasing:requisition:read` | Demandes d’achat — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MAINTENANCE_MANAGER, MAINTENANCE_TECHNICIAN, MANAGEMENT_CONTROLLER, PRODUCTION_PLANNER, QUALITY_MANAGER, WAREHOUSE_TEAM_LEAD |
| `purchasing:requisition:update` | Demandes d’achat — modification | BUYER, MAINTENANCE_TECHNICIAN, PRODUCTION_PLANNER, WAREHOUSE_TEAM_LEAD |
| `purchasing:requisition:validate` | Demandes d’achat — validation | BUYER |
| `purchasing:rfq:admin` | Consultations — administration | BUYER |
| `purchasing:rfq:create` | Consultations — création | BUYER |
| `purchasing:rfq:read` | Consultations — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `purchasing:rfq:update` | Consultations — modification | BUYER |
| `purchasing:rfq:validate` | Consultations — validation | BUYER |

## Module `quality`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `quality:audit:admin` | Audits — administration | QUALITY_MANAGER |
| `quality:audit:create` | Audits — création | QUALITY_MANAGER |
| `quality:audit:read` | Audits — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:audit:update` | Audits — modification | QUALITY_MANAGER |
| `quality:audit:validate` | Audits — validation | QUALITY_MANAGER |
| `quality:capa:admin` | Actions correctives et préventives — administration | QUALITY_MANAGER |
| `quality:capa:create` | Actions correctives et préventives — création | QUALITY_MANAGER |
| `quality:capa:read` | Actions correctives et préventives — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:capa:update` | Actions correctives et préventives — modification | QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:capa:validate` | Actions correctives et préventives — validation | QUALITY_MANAGER |
| `quality:config:admin` | Paramétrage qualité — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:config:create` | Paramétrage qualité — création |  |
| `quality:config:read` | Paramétrage qualité — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:config:update` | Paramétrage qualité — modification |  |
| `quality:config:validate` | Paramétrage qualité — validation | QUALITY_MANAGER |
| `quality:derogation:admin` | Dérogations — administration |  |
| `quality:derogation:create` | Dérogations — création |  |
| `quality:derogation:read` | Dérogations — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:derogation:update` | Dérogations — modification |  |
| `quality:derogation:validate` | Dérogations — validation | QUALITY_MANAGER |
| `quality:document:admin` | Documents qualité — administration | QUALITY_MANAGER |
| `quality:document:create` | Documents qualité — création | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:document:read` | Documents qualité — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:document:update` | Documents qualité — modification | QUALITY_MANAGER |
| `quality:document:validate` | Documents qualité — validation | QUALITY_MANAGER |
| `quality:haccp:admin` | HACCP (CCP et surveillance) — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:haccp:create` | HACCP (CCP et surveillance) — création | PRODUCTION_LEAD, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:haccp:read` | HACCP (CCP et surveillance) — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, PRODUCTION_LEAD, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:haccp:update` | HACCP (CCP et surveillance) — modification | QUALITY_MANAGER |
| `quality:haccp:validate` | HACCP (CCP et surveillance) — validation | QUALITY_MANAGER |
| `quality:inspection:admin` | Lots d’inspection et décisions d’usage — administration | QUALITY_MANAGER |
| `quality:inspection:create` | Lots d’inspection et décisions d’usage — création | QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:inspection:read` | Lots d’inspection et décisions d’usage — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:inspection:update` | Lots d’inspection et décisions d’usage — modification | QUALITY_MANAGER |
| `quality:inspection:validate` | Lots d’inspection et décisions d’usage — validation | QUALITY_MANAGER |
| `quality:instrument:admin` | Instruments de mesure et étalonnage — administration | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:instrument:create` | Instruments de mesure et étalonnage — création | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:instrument:read` | Instruments de mesure et étalonnage — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:instrument:update` | Instruments de mesure et étalonnage — modification | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:instrument:validate` | Instruments de mesure et étalonnage — validation | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:nonconformity:admin` | Non-conformités — administration | QUALITY_MANAGER |
| `quality:nonconformity:create` | Non-conformités — création | QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:nonconformity:read` | Non-conformités — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:nonconformity:update` | Non-conformités — modification | QUALITY_MANAGER |
| `quality:nonconformity:validate` | Non-conformités — validation | MANAGEMENT_CONTROLLER, QUALITY_MANAGER |
| `quality:plan:admin` | Plans de contrôle — administration | KEY_USER_QUALITY |
| `quality:plan:create` | Plans de contrôle — création | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:plan:read` | Plans de contrôle — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:plan:update` | Plans de contrôle — modification | KEY_USER_QUALITY |
| `quality:plan:validate` | Plans de contrôle — validation | KEY_USER_QUALITY, QUALITY_MANAGER |
| `quality:result:admin` | Résultats d’analyse — administration |  |
| `quality:result:create` | Résultats d’analyse — création | QUALITY_TECHNICIAN |
| `quality:result:read` | Résultats d’analyse — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:result:update` | Résultats d’analyse — modification |  |
| `quality:result:validate` | Résultats d’analyse — validation | QUALITY_MANAGER |
| `quality:sample:admin` | Prélèvements — administration | QUALITY_MANAGER |
| `quality:sample:create` | Prélèvements — création | QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:sample:read` | Prélèvements — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_QUALITY, MANAGEMENT_CONTROLLER, QUALITY_MANAGER, QUALITY_TECHNICIAN |
| `quality:sample:update` | Prélèvements — modification | QUALITY_MANAGER |
| `quality:sample:validate` | Prélèvements — validation | QUALITY_MANAGER |

## Module `sales`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `sales:analysis:admin` | Analyses des ventes — administration |  |
| `sales:analysis:create` | Analyses des ventes — création | KEY_USER_SALES |
| `sales:analysis:read` | Analyses des ventes — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:analysis:update` | Analyses des ventes — modification |  |
| `sales:analysis:validate` | Analyses des ventes — validation | KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER |
| `sales:collection:admin` | Recouvrement et relances — administration |  |
| `sales:collection:create` | Recouvrement et relances — création |  |
| `sales:collection:read` | Recouvrement et relances — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:collection:update` | Recouvrement et relances — modification | ACCOUNTANT |
| `sales:collection:validate` | Recouvrement et relances — validation |  |
| `sales:config:admin` | Paramétrage commercial — administration | KEY_USER_SALES |
| `sales:config:create` | Paramétrage commercial — création |  |
| `sales:config:read` | Paramétrage commercial — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:config:update` | Paramétrage commercial — modification |  |
| `sales:config:validate` | Paramétrage commercial — validation |  |
| `sales:credit:admin` | Encours et déblocage crédit — administration |  |
| `sales:credit:create` | Encours et déblocage crédit — création |  |
| `sales:credit:read` | Encours et déblocage crédit — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:credit:update` | Encours et déblocage crédit — modification |  |
| `sales:credit:validate` | Encours et déblocage crédit — validation | KEY_USER_FINANCE |
| `sales:creditnote:admin` | Avoirs clients — administration |  |
| `sales:creditnote:create` | Avoirs clients — création | ACCOUNTANT |
| `sales:creditnote:read` | Avoirs clients — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:creditnote:update` | Avoirs clients — modification |  |
| `sales:creditnote:validate` | Avoirs clients — validation | KEY_USER_FINANCE |
| `sales:delivery:admin` | Bons de livraison — administration |  |
| `sales:delivery:create` | Bons de livraison — création |  |
| `sales:delivery:read` | Bons de livraison — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, SALES_REP, STOREKEEPER, TREASURER, WAREHOUSE_TEAM_LEAD |
| `sales:delivery:update` | Bons de livraison — modification |  |
| `sales:delivery:validate` | Bons de livraison — validation |  |
| `sales:discount:admin` | Remises hors barème — administration |  |
| `sales:discount:create` | Remises hors barème — création |  |
| `sales:discount:read` | Remises hors barème — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:discount:update` | Remises hors barème — modification |  |
| `sales:discount:validate` | Remises hors barème — validation | EXECUTIVE, KEY_USER_SALES |
| `sales:invoice:admin` | Factures clients — administration |  |
| `sales:invoice:create` | Factures clients — création | ACCOUNTANT |
| `sales:invoice:read` | Factures clients — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:invoice:update` | Factures clients — modification |  |
| `sales:invoice:validate` | Factures clients — validation |  |
| `sales:order:admin` | Commandes clients — administration |  |
| `sales:order:create` | Commandes clients — création | SALES_REP |
| `sales:order:read` | Commandes clients — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:order:update` | Commandes clients — modification | SALES_REP |
| `sales:order:validate` | Commandes clients — validation |  |
| `sales:pricelist:admin` | Tarifs, remises et promotions — administration | KEY_USER_SALES |
| `sales:pricelist:create` | Tarifs, remises et promotions — création | KEY_USER_SALES |
| `sales:pricelist:read` | Tarifs, remises et promotions — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:pricelist:update` | Tarifs, remises et promotions — modification | KEY_USER_SALES |
| `sales:pricelist:validate` | Tarifs, remises et promotions — validation | EXECUTIVE, KEY_USER_SALES |
| `sales:quote:admin` | Devis — administration | SALES_REP |
| `sales:quote:create` | Devis — création | SALES_REP |
| `sales:quote:read` | Devis — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, KEY_USER_SALES, MANAGEMENT_CONTROLLER, SALES_REP, TREASURER |
| `sales:quote:update` | Devis — modification | SALES_REP |
| `sales:quote:validate` | Devis — validation | SALES_REP |

## Module `supplierportal`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `supplierportal:account:admin` | Accès fournisseurs au portail — administration | BUYER, KEY_USER_PURCHASING |
| `supplierportal:account:create` | Accès fournisseurs au portail — création | BUYER, KEY_USER_PURCHASING |
| `supplierportal:account:read` | Accès fournisseurs au portail — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `supplierportal:account:update` | Accès fournisseurs au portail — modification | BUYER, KEY_USER_PURCHASING |
| `supplierportal:account:validate` | Accès fournisseurs au portail — validation | BUYER, KEY_USER_PURCHASING |
| `supplierportal:portal:admin` | Portail fournisseur (libre-service) — administration | BUYER, SUPPLIER_PORTAL |
| `supplierportal:portal:create` | Portail fournisseur (libre-service) — création | BUYER, SUPPLIER_PORTAL |
| `supplierportal:portal:read` | Portail fournisseur (libre-service) — lecture | AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER, SUPPLIER_PORTAL |
| `supplierportal:portal:update` | Portail fournisseur (libre-service) — modification | BUYER, SUPPLIER_PORTAL |
| `supplierportal:portal:validate` | Portail fournisseur (libre-service) — validation | BUYER, SUPPLIER_PORTAL |
| `supplierportal:submission:admin` | Factures déposées par les fournisseurs — administration | ACCOUNTANT, BUYER |
| `supplierportal:submission:create` | Factures déposées par les fournisseurs — création | ACCOUNTANT, BUYER |
| `supplierportal:submission:read` | Factures déposées par les fournisseurs — lecture | ACCOUNTANT, AUDITOR, BUYER, ERP_ADMIN, EXECUTIVE, KEY_USER_PURCHASING, MANAGEMENT_CONTROLLER |
| `supplierportal:submission:update` | Factures déposées par les fournisseurs — modification | ACCOUNTANT, BUYER |
| `supplierportal:submission:validate` | Factures déposées par les fournisseurs — validation | ACCOUNTANT, BUYER |

## Module `tax`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `tax:config:admin` | Tables fiscales — administration | ACCOUNTANT, KEY_USER_FINANCE |
| `tax:config:create` | Tables fiscales — création | ACCOUNTANT |
| `tax:config:read` | Tables fiscales — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `tax:config:update` | Tables fiscales — modification | ACCOUNTANT |
| `tax:config:validate` | Tables fiscales — validation | ACCOUNTANT |
| `tax:declaration:admin` | Déclarations fiscales — administration | ACCOUNTANT |
| `tax:declaration:create` | Déclarations fiscales — création | ACCOUNTANT |
| `tax:declaration:read` | Déclarations fiscales — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `tax:declaration:update` | Déclarations fiscales — modification | ACCOUNTANT |
| `tax:declaration:validate` | Déclarations fiscales — validation | ACCOUNTANT |

## Module `treasury`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `treasury:account:admin` | Comptes bancaires — administration | TREASURER |
| `treasury:account:create` | Comptes bancaires — création | TREASURER |
| `treasury:account:read` | Comptes bancaires — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:account:update` | Comptes bancaires — modification | TREASURER |
| `treasury:account:validate` | Comptes bancaires — validation | TREASURER |
| `treasury:cash:admin` | Caisses — administration | TREASURER |
| `treasury:cash:create` | Caisses — création | TREASURER |
| `treasury:cash:read` | Caisses — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:cash:update` | Caisses — modification | TREASURER |
| `treasury:cash:validate` | Caisses — validation | TREASURER |
| `treasury:config:admin` | Paramétrage trésorerie — administration | KEY_USER_FINANCE |
| `treasury:config:create` | Paramétrage trésorerie — création |  |
| `treasury:config:read` | Paramétrage trésorerie — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `treasury:config:update` | Paramétrage trésorerie — modification |  |
| `treasury:config:validate` | Paramétrage trésorerie — validation |  |
| `treasury:forecast:admin` | Prévisions de trésorerie — administration | TREASURER |
| `treasury:forecast:create` | Prévisions de trésorerie — création | TREASURER |
| `treasury:forecast:read` | Prévisions de trésorerie — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:forecast:update` | Prévisions de trésorerie — modification | TREASURER |
| `treasury:forecast:validate` | Prévisions de trésorerie — validation | TREASURER |
| `treasury:instrument:admin` | Chèques et effets — administration | TREASURER |
| `treasury:instrument:create` | Chèques et effets — création | TREASURER |
| `treasury:instrument:read` | Chèques et effets — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:instrument:update` | Chèques et effets — modification | TREASURER |
| `treasury:instrument:validate` | Chèques et effets — validation | TREASURER |
| `treasury:mandate:admin` | Pouvoirs de signature — administration | KEY_USER_FINANCE |
| `treasury:mandate:create` | Pouvoirs de signature — création | KEY_USER_FINANCE |
| `treasury:mandate:read` | Pouvoirs de signature — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:mandate:update` | Pouvoirs de signature — modification | KEY_USER_FINANCE |
| `treasury:mandate:validate` | Pouvoirs de signature — validation | KEY_USER_FINANCE |
| `treasury:payment:admin` | Ordres de virement — administration |  |
| `treasury:payment:create` | Ordres de virement — création | TREASURER |
| `treasury:payment:read` | Ordres de virement — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:payment:update` | Ordres de virement — modification | TREASURER |
| `treasury:payment:validate` | Ordres de virement — validation | EXECUTIVE, KEY_USER_FINANCE |
| `treasury:receipt:admin` | Encaissements — administration | TREASURER |
| `treasury:receipt:create` | Encaissements — création | TREASURER |
| `treasury:receipt:read` | Encaissements — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:receipt:update` | Encaissements — modification | TREASURER |
| `treasury:receipt:validate` | Encaissements — validation | TREASURER |
| `treasury:reconciliation:admin` | Rapprochement bancaire — administration | TREASURER |
| `treasury:reconciliation:create` | Rapprochement bancaire — création | TREASURER |
| `treasury:reconciliation:read` | Rapprochement bancaire — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:reconciliation:update` | Rapprochement bancaire — modification | TREASURER |
| `treasury:reconciliation:validate` | Rapprochement bancaire — validation | TREASURER |
| `treasury:statement:admin` | Relevés bancaires — administration | TREASURER |
| `treasury:statement:create` | Relevés bancaires — création | TREASURER |
| `treasury:statement:read` | Relevés bancaires — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER, TREASURER |
| `treasury:statement:update` | Relevés bancaires — modification | TREASURER |
| `treasury:statement:validate` | Relevés bancaires — validation | TREASURER |
| `treasury:transfer:admin` | Virements de salaires — administration |  |
| `treasury:transfer:create` | Virements de salaires — création |  |
| `treasury:transfer:read` | Virements de salaires — lecture | ACCOUNTANT, AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_FINANCE, MANAGEMENT_CONTROLLER |
| `treasury:transfer:update` | Virements de salaires — modification |  |
| `treasury:transfer:validate` | Virements de salaires — validation |  |

## Module `warehouse`

| Permission | Description | Rôles par défaut |
|---|---|---|
| `warehouse:config:admin` | Paramétrage entrepôt — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:config:create` | Paramétrage entrepôt — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:config:read` | Paramétrage entrepôt — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:config:update` | Paramétrage entrepôt — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:config:validate` | Paramétrage entrepôt — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:label:admin` | Étiquettes logistiques GS1 — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:label:create` | Étiquettes logistiques GS1 — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:label:read` | Étiquettes logistiques GS1 — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:label:update` | Étiquettes logistiques GS1 — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:label:validate` | Étiquettes logistiques GS1 — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:picking:admin` | Préparation de commandes — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:picking:create` | Préparation de commandes — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:picking:read` | Préparation de commandes — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:picking:update` | Préparation de commandes — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:picking:validate` | Préparation de commandes — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:putaway:admin` | Règles de rangement — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:putaway:create` | Règles de rangement — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:putaway:read` | Règles de rangement — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:putaway:update` | Règles de rangement — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:putaway:validate` | Règles de rangement — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:shipping:admin` | Contrôle et expédition — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:shipping:create` | Contrôle et expédition — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:shipping:read` | Contrôle et expédition — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:shipping:update` | Contrôle et expédition — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:shipping:validate` | Contrôle et expédition — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:task:admin` | Tâches d’entrepôt — administration | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |
| `warehouse:task:create` | Tâches d’entrepôt — création | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:task:read` | Tâches d’entrepôt — lecture | AUDITOR, ERP_ADMIN, EXECUTIVE, KEY_USER_INVENTORY, KEY_USER_WAREHOUSE, MANAGEMENT_CONTROLLER, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:task:update` | Tâches d’entrepôt — modification | KEY_USER_WAREHOUSE, STOREKEEPER, WAREHOUSE_TEAM_LEAD |
| `warehouse:task:validate` | Tâches d’entrepôt — validation | KEY_USER_WAREHOUSE, WAREHOUSE_TEAM_LEAD |


## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
