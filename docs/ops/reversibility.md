---
title: Réversibilité des données
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: Direction juridique INALCA
reviewed: 2026-12-07
---
# Réversibilité des données

L'export de réversibilité fournit **toutes** les données d'une société dans un format ouvert, sans dépendance à
l'éditeur (ADR 0020).

- Demande motivée par l'administrateur ERP (`POST /api/v1/platform/reversibility-exports`), validée par
  l'administrateur sécurité (autre utilisateur, SoD `OPS_REVERSIBILITY_EXPORT`).
- Contenu : une archive ZIP avec un fichier CSV (UTF-8, séparateur `;`, en-têtes) par table de chaque module,
  restreint à la société par sa colonne `company_id` ou par la chaîne de clés étrangères, un `manifest.json` (tables,
  nombres de lignes, empreintes SHA-256 par fichier) et un `README` décrivant le format.
- L'archive est conservée dans la GED ; chaque téléchargement est journalisé (journal des exports et piste d'audit) ;
  `GET /reversibility-exports/{id}/verify` recalcule les empreintes.
- Le schéma de chaque module est documenté par ses migrations (`backend/*/src/main/resources/db/migration`) et l'API
  par l'OpenAPI (`docs/api/dd-erp-openapi.json`).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
