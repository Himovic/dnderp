---
title: T09 — BI (indicateurs) et IA, architecture technique
version: 1.0
owner: Contrôle de gestion
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T09 — BI (indicateurs) et IA, architecture technique

L'usage fonctionnel des tableaux de bord est décrit en [F11](../fonctionnel/F11-pilotage-bi.md) ; ce chapitre
explique comment les indicateurs sont produits, historisés, sécurisés et exposés, et comment fonctionne l'assistant IA.

## 1. Principe : chaque module calcule ses indicateurs

```mermaid
flowchart LR
  subgraph Modules métier
    F[finance<br/>FinanceKpis] 
    S[sales<br/>SalesKpis]
    I[inventory / warehouse]
    P[production, quality,<br/>maintenance, hr, payroll,<br/>purchasing, integration, helpdesk]
  end
  F & S & I & P -->|SPI KpiProvider<br/>value / breakdown / details| B[module bi]
  B --> SN[(bi.snapshot<br/>instantanés mensuels)]
  B --> AL[(bi.alert)]
  B --> EX[(bi.export_log)]
  B --> UI[Tableaux de bord<br/>/bi/dashboards]
  B --> FEED[Flux Power BI<br/>/bi/feed]
  SN --> AI[module ai<br/>BiKpis.history]
```

- Un module publie ses KPI par un bean `KpiProvider` (plateforme `api`) :
  - `definitions()` : code, domaine, unité (`AMOUNT`, `PERCENT`, `DAYS`, `HOURS`, `COUNT`, `KG`, `RATIO`), sens
    (plus haut = mieux ?), seuils de vigilance et d'alerte par défaut, axes d'analyse, confidentialité, libellés
    FR/EN/AR ;
  - `value(code, query)` : valeur sur une période (et un filtre d'axe éventuel) ;
  - `breakdown(code, axe, query)` : ventilation par axe (client, famille, site, équipement…) ;
  - `details(code, query, page)` : documents sources paginés avec une colonne `link` qui ouvre le document dans
    l'interface (« forer » jusqu'à la pièce).
- Les calculs portent sur **les tables du module propriétaire** ; le module `bi` ne lit aucune table métier. Ajouter un
  KPI = ajouter une définition et son calcul dans le module propriétaire, sans toucher au module BI.
- Les fournisseurs n'appellent pas `AccessControl` (calcul planifié sans utilisateur) : le module BI contrôle les
  droits (tableau, confidentialité, export).
- Catalogue complet : [annexe A7](../annexes/A7-indicateurs.md) ; modèle de données : [bi-data-model](../../bi-data-model.md).

## 2. Paramétrage par société et changement à quatre yeux

- À la première utilisation, chaque définition est copiée dans `bi.kpi` pour la société (seuils, cible, rôle
  responsable, actif, confidentiel) ; seules les dimensions suivent le code.
- Toute modification est une **demande** (`bi.kpi_change`, motif obligatoire) appliquée après validation par un autre
  utilisateur (SoD `BI_KPI_CHANGE` : contrôle de gestion ↔ direction / key user finance).
- La composition des tableaux de bord (indicateurs, ordre, axe d'analyse) se modifie par
  `PUT /api/v1/bi/dashboards/{code}/cards` (contrôle de gestion, motivé et audité).

## 3. Historisation

| Élément | Détail |
|---|---|
| Déclenchement | tâche quotidienne `erp.bi.snapshot-cron` (mois courant ; mois précédent les 5 premiers jours) + calcul à la demande |
| Isolation | chaque KPI dans sa propre transaction (un échec n'arrête pas les autres) |
| Contenu | valeur, niveau `OK` / `WARN` / `ALERT` / `NONE`, seuils appliqués, durée de calcul, empreinte SHA-256 |
| Gel | un mois **figé** par le contrôle de gestion n'est plus recalculable (`BI_SNAPSHOT_FROZEN`) ; un mois non terminé ne peut pas être figé |
| Performance | durée historisée ; règle `BI_KPI_SLOW` (WARN, 2 000 ms) ; cartes servies depuis les instantanés |

## 4. Alertes

Un franchissement de seuil crée une alerte (une par KPI et par période), notifiée au rôle responsable avec un lien vers
l'analyse ; l'acquittement exige une analyse d'au moins 10 caractères (`BI_ALERT_COMMENT_REQUIRED`) ; l'alerte se
clôt automatiquement au retour à la normale.

## 5. Sécurité des indicateurs

| Droit | Effet |
|---|---|
| `bi:<domaine>:read` (`bi:dg:read`, `bi:finance:read`…) | voir le tableau de bord correspondant et ses KPI |
| `bi:kpi:read` | voir tout KPI non confidentiel |
| `bi:confidential:admin` | voir les KPI confidentiels (masse salariale) — action `admin` choisie pour que `*:*:read` ne l'accorde pas |
| `bi:export:create` | exporter (CSV filigrané, motif obligatoire pour un KPI confidentiel `BI_EXPORT_PURPOSE_REQUIRED`) |
| `bi:feed:read` | flux Power BI (compte technique) |

Sans le droit de confidentialité, la carte est masquée (ni valeur ni tendance) et l'analyse est refusée.

## 6. API BI

| Opération | Point d'accès (`/api/v1/bi/…`) |
|---|---|
| Tableaux de bord autorisés | `GET dashboards` |
| Cartes d'un tableau pour un mois | `GET companies/{companyId}/dashboards/{code}` |
| Composition d'un tableau | `GET` / `PUT dashboards/{code}/cards` |
| Catalogue et analyse d'un KPI (valeur, tendance, ventilation) | `GET companies/{companyId}/kpis`, `GET companies/{companyId}/kpis/{code}` |
| Documents sources (forage) | `GET companies/{companyId}/kpis/{code}/details` |
| Calcul, gel et vérification des instantanés | `POST companies/{companyId}/snapshots`, `POST …/snapshots/freeze`, `GET …/snapshots/verification` |
| Alertes | `GET companies/{companyId}/alerts`, `POST alerts/{id}/acknowledgement` |
| Demandes de changement de seuil / cible | `POST companies/{companyId}/kpis/{code}/changes`, `GET companies/{companyId}/changes`, `POST changes/{id}/decision` |
| Exports | `POST companies/{companyId}/kpis/{code}/export`, `GET companies/{companyId}/exports` |
| Flux Power BI | `GET feed/companies/{companyId}/kpis`, `GET feed/companies/{companyId}/snapshots?since=` |

Assistant IA (`/api/v1/ai/…`) : `GET status`, `POST companies/{companyId}/kpis/{code}/forecast`,
`POST companies/{companyId}/kpis/{code}/anomalies`, `POST companies/{companyId}/invoice-extraction`,
`GET companies/{companyId}/suggestions`, `GET suggestions/{id}`, `POST suggestions/{id}/accept|reject`.

Le détail des chemins est en [annexe A9 (module bi)](../annexes/A9-api.md#bi).

## 7. Assistant IA

```mermaid
sequenceDiagram
  participant U as Utilisateur (cdg, comptable)
  participant A as API ERP (module ai)
  participant BI as BiKpis.history
  participant S as Service IA (FastAPI interne)
  U->>A: prévoir le KPI INV_STOCK_VALUE sur 3 mois
  A->>BI: historique mensuel (instantanés)
  A->>S: POST /forecast {série, horizon}
  S-->>A: prévisions + intervalle 95 %
  A->>A: ai.suggestion (PROPOSED)
  U->>A: accepter (commentaire)
  A->>BI: proposeTarget → demande de changement (à valider par un autre utilisateur)
```

| Fonction | Entrée | Sortie | Décision |
|---|---|---|---|
| Prévision | historique mensuel d'un KPI (instantanés BI) | valeurs prévues + intervalle à 95 % (Holt, saisonnalité si ≥ 2 saisons) | acceptée → **demande** de changement d'objectif du KPI, validée à quatre yeux dans la BI |
| Anomalies | même historique | points au score robuste (médiane / MAD) au-delà de `ai.anomaly-threshold` | acceptée avec une analyse ≥ 10 caractères (`AI_ANALYSIS_REQUIRED`) ou rejetée motivée |
| Lecture de facture | PDF | numéro, date, NIF, HT, TVA, TTC, confiance (réduite si HT + TVA ≠ TTC) | acceptée → pré-saisie ; la facture reste saisie et contrôlée par la comptabilité |

- Une proposition décidée ne l'est pas deux fois (`AI_SUGGESTION_NOT_PROPOSED`) ; droit `ai:suggestion:validate`.
- Le module `ai` ne lit aucune table métier (historique via l'API `BiKpis`).
- Service indisponible → 503 `AI_UNAVAILABLE`, rien n'est stocké ; aucun flux métier n'en dépend.
- Le service tourne sans port publié, utilisateur non root, et n'a accès à aucune base.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
