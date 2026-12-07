---
title: Versions, mises à jour et déploiements
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Versions, mises à jour et déploiements

- Versionnage sémantique de l'application ; le [journal des modifications](../../CHANGELOG.md) liste chaque version.
- Chaque démarrage enregistre la version, le commit, la date de build et le niveau de migration de chaque schéma
  (**Administration → Exploitation → Déploiements**). Une version antérieure à celle déployée est refusée
  (`OPS_DEPLOY_DOWNGRADE`) : un retour arrière se fait par restauration d'une sauvegarde.
- Migrations : Flyway par module, jamais modifiées une fois livrées ; Hibernate en `validate`.
- Procédure : sauvegarde vérifiée → déploiement en recette → campagne E2E (`e2e/`) → validation métier →
  déploiement en production (`helm upgrade`) → contrôle du journal des déploiements.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
