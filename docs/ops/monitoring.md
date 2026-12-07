---
title: Supervision
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Supervision

| Objet | Point d'accès | Historique |
|---|---|---|
| Santé applicative | `/actuator/health` (liveness / readiness), `/actuator/prometheus` | métriques Prometheus |
| Interfaces et clients API | **Intégration → Supervision** (`GET /api/v1/integration/monitoring`) | passes de détection (`/monitoring/runs`), santé horaire par interface (`/monitoring/health/{code}`), incidents ouverts et résolus avec durée (`/monitoring/incidents`) |
| Sauvegardes | **Administration → Exploitation** | toutes les exécutions, vérifications d'intégrité |
| Indicateurs DSI | tableau de bord BI « DSI » | instantanés mensuels figés |

La détection (messages bloqués, interfaces silencieuses au-delà de leur fréquence attendue) s'exécute chaque minute
(`erp.integration.monitor-interval-ms`) ; un incident est notifié au rôle responsable de l'interface et se ferme
automatiquement à la reprise du trafic.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
