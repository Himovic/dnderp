---
title: Sauvegarde et restauration
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: RSSI INALCA
reviewed: 2026-12-07
---
# Sauvegarde et restauration

## Politique
- Sauvegarde logique complète quotidienne des bases `dd_erp` et `keycloak` par `deploy/backup/backup.sh` (cron
  `15 1 * * *`), chiffrée AES-256 (`BACKUP_PASSPHRASE_FILE`, conservé hors du serveur de sauvegarde), empreinte SHA-256
  à côté de l'archive, rétention locale `ops.backup.retention-days` (35 jours) et copie hors site.
- Archivage continu des WAL PostgreSQL recommandé en production pour réduire le RPO sous 24 h.
- Chaque exécution est déclarée à l'ERP (`POST /api/v1/platform/operations/backups`) par un client API du rôle
  technique `BACKUP_AGENT`. Règles bloquantes : `OPS_BACKUP_ENCRYPTED` (une sauvegarde non chiffrée est enregistrée
  en échec), `OPS_BACKUP_RPO` (aucune sauvegarde réussie depuis 26 h : alerte et statut rouge dans
  **Administration → Exploitation**).
- Contrôle d'intégrité : l'administrateur recalcule l'empreinte d'une archive et la soumet
  (`POST /operations/backups/{id}/verify`) ; un écart passe la sauvegarde en `MISMATCH`.

## Restauration
```bash
BACKUP_PASSPHRASE_FILE=/secure/pass deploy/backup/restore.sh /var/backups/dd-erp/dd-erp-<horodatage>.tar.enc
```
Par défaut la restauration crée `dd_erp_restore` et `keycloak_restore` (jamais d'écrasement de la production).
En reprise réelle : arrêter le backend, restaurer avec un suffixe vide, redémarrer, puis vérifier la chaîne d'audit
(`GET /api/v1/platform/audit/verify`).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
