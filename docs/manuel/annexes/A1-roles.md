---
title: Annexe A1 — Rôles et comptes de démonstration
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Annexe A1 — Rôles et comptes de démonstration

> Annexe générée par `scripts/generate_manual_annexes.py` à partir de la base DEV et du royaume Keycloak. Ne pas modifier à la main :
> relancer le script après une évolution du paramétrage par défaut.

Catalogue des rôles (Annexe G du cahier des charges et rôles ajoutés par les ADR). Un rôle marqué MFA exige un second facteur (OTP) à la connexion et l'API refuse un jeton sans second facteur.

| Code | Libellé FR | Libellé EN | MFA | Rôle système | Permissions | Comptes de démo |
|---|---|---|---|---|---|---|
| `ACCOUNTANT` | Comptable | Accountant | oui | oui | 135 | `comptable`, `chef-comptable` |
| `AUDITOR` | Auditeur (lecture seule globale) | Auditor (global read-only) |  | oui | 205 | `auditeur` |
| `BACKUP_AGENT` | Agent de sauvegarde (technique) | Backup agent (technical) |  | oui | 0 |  |
| `BUYER` | Acheteur | Buyer |  | oui | 77 | `acheteur` |
| `CUSTOMER_PORTAL` | Client (portail) | Customer (portal) |  | oui | 5 | `client-gros` |
| `EMPLOYEE` | Collaborateur (libre-service) | Employee (self-service) |  | oui | 4 | `salarie` |
| `ERP_ADMIN` | Administrateur ERP | ERP administrator | oui | oui | 269 | `admin` |
| `EXECUTIVE` | Direction | Executive management | oui | oui | 224 | `direction` |
| `HR_MANAGER` | Manager RH | HR manager | oui | oui | 95 | `manager-rh` |
| `KEY_USER_FINANCE` | Key User Finance | Finance key user | oui | oui | 103 | `ku-finance`, `daf` |
| `KEY_USER_HR` | Key User RH | HR key user |  | oui | 66 | `ku-rh` |
| `KEY_USER_INVENTORY` | Key User Stocks | Inventory key user |  | oui | 67 | `ku-stocks` |
| `KEY_USER_MAINTENANCE` | Key User Maintenance | Maintenance key user |  | oui | 56 | `ku-maintenance` |
| `KEY_USER_PRODUCTION` | Key User Production | Production key user |  | oui | 50 | `ku-production` |
| `KEY_USER_PURCHASING` | Key User Achats | Purchasing key user |  | oui | 50 | `ku-achats` |
| `KEY_USER_QUALITY` | Key User Qualité | Quality key user |  | oui | 70 | `ku-qualite` |
| `KEY_USER_SALES` | Key User Commercial | Sales key user |  | oui | 72 | `ku-commercial` |
| `KEY_USER_WAREHOUSE` | Key User Entrepôt | Warehouse key user |  | oui | 77 | `ku-entrepot` |
| `MAINTENANCE_MANAGER` | Responsable maintenance | Maintenance manager |  | oui | 79 | `resp-maintenance` |
| `MAINTENANCE_TECHNICIAN` | Technicien maintenance | Maintenance technician |  | oui | 41 | `technicien` |
| `MANAGEMENT_CONTROLLER` | Contrôleur de gestion | Management controller | oui | oui | 266 | `cdg` |
| `PAYROLL_OFFICER` | Gestionnaire paie | Payroll officer | oui | oui | 18 | `gest-paie` |
| `PRODUCTION_LEAD` | Chef d'atelier | Workshop lead |  | oui | 49 | `chef-atelier` |
| `PRODUCTION_PLANNER` | Planificateur production | Production planner |  | oui | 51 | `planificateur` |
| `QUALITY_MANAGER` | Responsable qualité | Quality manager |  | oui | 125 | `resp-qualite` |
| `QUALITY_TECHNICIAN` | Technicien contrôle qualité | Quality control technician |  | oui | 42 | `technicien-cq` |
| `SALES_REP` | Commercial | Sales representative |  | oui | 55 | `commercial` |
| `SECURITY_ADMIN` | Administrateur sécurité | Security administrator | oui | oui | 38 | `secadmin` |
| `STOREKEEPER` | Magasinier | Storekeeper |  | oui | 68 | `magasinier` |
| `SUPPLIER_PORTAL` | Fournisseur (portail) | Supplier (portal) |  | oui | 6 | `fournisseur-emb` |
| `TREASURER` | Trésorier | Treasurer | oui | oui | 65 | `tresorier` |
| `WAREHOUSE_TEAM_LEAD` | Chef d'équipe entrepôt | Warehouse team lead |  | oui | 79 | `chef-entrepot` |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
