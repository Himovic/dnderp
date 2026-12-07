---
title: Documentation D&D ERP
version: 1.2
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Documentation D&D ERP

| Sujet | Document |
|---|---|
| **Manuel détaillé** (technique, fonctionnel, démonstrations illustrées, annexes) | [manuel D&D ERP](manuel/README.md) |
| Exigences (source de vérité) | [cahier des charges](requirements/), [index des exigences](requirements/INDEX.md) |
| Architecture | [architecture](architecture.md), [décisions d'architecture](adr/), [modèle BI](bi-data-model.md) |
| Performance | [tests de charge et index](performance.md) (`perf/erp-load.js`) |
| API | [OpenAPI 3.1](api/dd-erp-openapi.json) (également servie par `/v3/api-docs`) |
| Traçabilité exigences → tests | [matrice](traceability.md) (générée par `scripts/traceability.py`) |
| Plans de réalisation | [plans par phase](plans/) |
| Exploitation | [installation](ops/installation.md), [sauvegarde et restauration](ops/backup-restore.md), [PRA](ops/pra.md), [réversibilité](ops/reversibility.md), [sécurité](ops/security.md), [supervision](ops/monitoring.md), [versions et déploiements](ops/upgrade.md) |
| Utilisateurs | [guides utilisateur](user-guides/README.md), [scénarios de démonstration](demo/) |
| Versions | [journal des modifications](../CHANGELOG.md) |

## Règles de gestion documentaire
1. Chaque document d'exploitation et guide utilisateur porte un en-tête : titre, version, propriétaire, auteur,
   relecteur (différent de l'auteur) et date de relecture.
2. Chaque modification incrémente la version et ajoute une ligne à la section « Historique » ; la documentation est
   versionnée avec le code (Git) et livrée avec chaque version de l'application.
3. Chaque décision d'architecture (ADR) indique son statut.
4. Ces règles et la validité des liens internes sont vérifiées automatiquement (`DocumentationTest`).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
| 1.1 | 2026-12-07 | D&D Data&Development | Lien vers le rapport de performance |
| 1.2 | 2026-12-07 | D&D Data&Development | Lien vers le manuel détaillé |
