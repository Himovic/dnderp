---
title: Performance — tests de charge et index
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Performance — tests de charge et index

## Démarche
- **Parcours mesurés** (`perf/erp-load.js`, k6) : listes paginées (articles, commandes clients, écritures
  comptables), recherche globale, tableaux de bord KPI (finance, ventes, achats, entrepôt). Chaque utilisateur virtuel
  enchaîne les trois parcours puis marque une pause (`THINK_TIME_S`, 1 s par défaut).
- **Seuils paramétrés** (jamais dans le code) : `P95_LIST_MS` (800), `P95_SEARCH_MS` (1000), `P95_KPI_MS` (2000),
  taux d'erreur < 1 %, contrôles > 99 %. Charge : `VUS` (50), `RAMP` (1 min), `HOLD` (5 min).
- **Authentification** : jetons d'un utilisateur en lecture seule (`auditeur`) obtenus par la vraie page Keycloak
  (`perf/get-token.mjs`), renouvelés par le jeton de rafraîchissement avant expiration (5 min) ; ou clé d'un client
  API (`ERP_API_KEY`).
- **Volumétrie** : `perf/volume-seed.sql` ajoute des milliers de références par année simulée sur une base de TEST
  (refusé si la base a connu un déploiement `PROD`).
- **Exécution** : manuelle (commande ci-dessous) et hebdomadaire en CI (`.github/workflows/perf.yml`, rapport
  `perf-summary` en artefact).

```bash
eval "$(node perf/get-token.mjs)" && k6 run -e VUS=50 -e HOLD=5m perf/erp-load.js
```

## Résultats de référence (07/12/2026)
Pile `docker compose` complète sur un poste de 4 vCPU / 15 Go (API, PostgreSQL, Keycloak, IA, frontend sur la même
machine que le générateur de charge), données de démonstration + 15 000 articles (`years=3`).

| Parcours | Requêtes | p50 | p90 | p95 | Seuil p95 |
|---|---|---|---|---|---|
| Listes paginées | ≈ 32 400 | 74 ms | 241 ms | 304 ms | 800 ms |
| Recherche globale | ≈ 10 800 | 48 ms | 113 ms | 131 ms | 1 000 ms |
| Tableaux de bord KPI | ≈ 10 800 | 168 ms | 553 ms | 692 ms | 2 000 ms |
| **Total** | **53 985** (138 req/s) | 76 ms | 281 ms | 378 ms | — |

50 utilisateurs virtuels pendant 5 min (après 1 min de montée), 0 erreur HTTP, 100 % des contrôles réussis, jetons
renouvelés en cours de test. Tous les seuils sont respectés.

## Index vérifiés (`EXPLAIN ANALYZE`, 15 000 articles)
| Requête | Plan | Temps |
|---|---|---|
| Liste des articles d'une société triée par code, page 5 | `Index Scan` sur `item (company_id, code)` | 0,09 ms |
| Recherche d'article par sous-chaîne (code ou libellé) — avant | `Seq Scan` sur `item` | 14 ms |
| Recherche d'article par sous-chaîne — après `V4__search_indexes` | `BitmapOr` de deux index trigrammes sur `lower(code)` et `lower(name_fr)` | 0,8 ms |

La migration masterdata `V4__search_indexes.sql` ajoute les index trigrammes des recherches d'articles et de tiers ;
toutes les listes sont paginées côté serveur (règle 1) et filtrées par société sur des index composites.

## Points de vigilance
- Les tableaux de bord calculent les KPI sur les tables métier (ADR 0018) : ce sont les appels les plus coûteux
  (p95 ≈ 0,7 s). Au-delà, s'appuyer sur les instantanés figés de la BI plutôt que sur le calcul à la volée.
- Les mesures ci-dessus partagent une seule machine entre la charge et l'application : en recette, exécuter k6 depuis
  un poste distinct et comparer au tableau de référence.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) : campagne k6 de référence et index de recherche |
