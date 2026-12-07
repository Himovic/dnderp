---
title: Plan de reprise d'activité (PRA)
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: RSSI INALCA
reviewed: 2026-12-07
---
# Plan de reprise d'activité (PRA)

## Objectifs
| Indicateur | Cible par défaut | Paramètre |
|---|---|---|
| RTO (durée maximale d'interruption) | 240 min | `ops.dr.rto-minutes` |
| RPO (perte de données maximale) | 1 440 min | `ops.dr.rpo-minutes` |

## Scénarios
1. Perte du serveur applicatif : redéploiement des images (Helm / compose), aucune donnée locale.
2. Perte ou corruption de la base : restauration de la dernière sauvegarde vérifiée (voir
   [Sauvegarde et restauration](backup-restore.md)), rejeu des WAL si l'archivage continu est actif.
3. Perte du site : restauration sur le site de secours à partir de la copie hors site.
4. Compromission : rotation des secrets (Keycloak, base, clés API, secrets d'interfaces), restauration d'une sauvegarde
   antérieure à l'incident, vérification de la chaîne d'audit.

## Exercice annuel (au minimum)
1. Restaurer une sauvegarde **vérifiée** dans l'environnement de recette (`restore.sh`).
2. Vérifier la chaîne d'audit et des contrôles de données (soldes, stock = comptabilité).
3. Déclarer l'exercice : `POST /api/v1/platform/operations/dr-exercises` (heure d'incident simulé, heure de
   restauration, contrôles, constats). Le RTO et le RPO mesurés sont comparés aux cibles.
4. Le RSSI (administrateur sécurité, un autre utilisateur — SoD `OPS_DR_VALIDATION`) valide ; un exercice hors
   cibles est refusé (`OPS_DR_TARGETS`) et donne lieu à un plan d'action.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
