---
title: Guides utilisateur
version: 1.1
owner: Chef de projet INALCA
author: D&D Data&Development
reviewer: Key users INALCA
reviewed: 2026-12-07
---
# Guides utilisateur

L'application est disponible en français (par défaut), en arabe (interface de droite à gauche) et en anglais :
sélecteur de langue dans la barre supérieure. Chaque domaine est accessible depuis le menu latéral selon les droits
de l'utilisateur ; la société courante se choisit dans la barre supérieure.

Le mode d'emploi détaillé de chaque écran, avec captures, et les démonstrations pas à pas illustrées sont dans le
[manuel D&D ERP](../manuel/README.md) (chapitres F00 à F12 et D01 à D12).

| Domaine | Rôles principaux (comptes de démonstration) | Écrans | Scénario de démonstration |
|---|---|---|---|
| Achats et import | `acheteur`, `magasinier`, `comptable`, `fournisseur-emb` (portail) | demandes, commandes, réceptions, factures, dossiers d'import | [D01](../demo/D01-procure-to-pay.md) |
| Ventes, CRM, points de vente | `commercial`, `ku-commercial`, `comptable`, `tresorier`, `client-gros` (portail) | tarifs, commandes, livraisons, factures, avoirs, recouvrement, analyses des ventes, historique client | [D02](../demo/D02-order-to-cash.md) |
| Stocks et entrepôt | `magasinier`, `chef-entrepot`, `ku-stocks`, `cdg` | stock, lots, péremption, inventaires, transferts, valorisation, préparation | [D03](../demo/D03-traceability.md) |
| Production et élevage | `planificateur`, `chef-atelier`, `cdg` | nomenclatures, ordres, PDP / MRP, abattage | [D04](../demo/D04-production.md) |
| Qualité, HACCP, chaîne du froid | `technicien-cq`, `resp-qualite`, `ku-qualite` | contrôles, non-conformités, CAPA, plans HACCP, températures | [D05](../demo/D05-quality.md) |
| Maintenance | `resp-maintenance`, `technicien`, `ku-maintenance` | équipements, demandes, ordres de travail, plans préventifs, contrats, arrêts | [D06](../demo/D06-maintenance.md) |
| Finance | `comptable`, `chef-comptable`, `daf`, `tresorier`, `ku-finance` | écritures, lettrage, clôture, trésorerie, immobilisations, budgets, consolidation | [D07](../demo/D07-finance.md) |
| Ressources humaines et paie | `ku-rh`, `manager-rh`, `gest-paie`, `salarie` | dossiers, congés, formation, évaluations, paie, notes de frais | — |
| Pilotage (BI) | `cdg`, `direction`, `daf` | tableaux de bord, indicateurs, alertes, exports | — |
| Administration et exploitation | `admin`, `secadmin`, `auditeur` | utilisateurs, rôles, paramètres, sécurité, exploitation, interfaces | voir [exploitation](../ops/installation.md) |

Les documents validés sont immuables : une correction passe par une contre-passation ou un avoir. Les contrôles internes
(PCI) et la séparation des tâches sont bloquants : le message affiché indique la règle et la personne habilitée.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
| 1.1 | 2026-12-07 | D&D Data&Development | Renvoi vers le manuel détaillé |
