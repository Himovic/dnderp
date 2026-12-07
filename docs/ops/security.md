---
title: Sécurité et gestion des accès
version: 1.1
owner: RSSI
author: D&D Data&Development
reviewer: RSSI INALCA
reviewed: 2026-12-07
---
# Sécurité et gestion des accès

- **Authentification** : SSO Keycloak (OIDC), jetons JWT à audience `dd-erp-api`. Les rôles sensibles
  (`ERP_ADMIN`, `SECURITY_ADMIN`, `KEY_USER_FINANCE`, `MANAGEMENT_CONTROLLER`, `ACCOUNTANT`, `HR_MANAGER`,
  `EXECUTIVE`, `TREASURER`, `PAYROLL_OFFICER`, colonne `mfa_required`) exigent un second facteur (OTP) : l'API
  refuse un jeton sans `amr` MFA (`MFA_REQUIRED`, règle `SEC_MFA_REQUIRED`). Le royaume Keycloak livré demande le code
  pour exactement ces rôles (`MFA_ROLES` de `scripts/generate_keycloak_realm.py`) ; la concordance est vérifiée par
  `MfaRealmConsistencyIT`.
- **Autorisations** : RBAC avec permissions `module:ressource:action` et périmètres (société, site) ; l'ERP est
  maître des affectations (ADR 0007). Séparation des tâches : matrice de rôles incompatibles et règles d'exécution
  (le préparateur ne valide pas).
- **Accès temporaires** : demande motivée et datée (`security.access.max-days`, 365 j), validée par le RSSI,
  expiration automatique et tracée (SCE-040).
- **Traçabilité** : journal d'audit chaîné par hachage (vérification `GET /api/v1/platform/audit/verify`),
  historique des connexions et des refus MFA (**Administration → Sécurité**).
- **Clés API** : hachées, rôle technique unique, expiration, quota, journal des appels (ADR 0019).
- **En-têtes HTTP** : CSP, HSTS, `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'` servis par
  nginx (frontend) et le backend. La CSP du frontend est générée au démarrage (`frontend/deploy/40-render-config.sh`)
  et n'autorise que l'origine de l'application, celle de l'API et celle de Keycloak (`script-src 'self'`, pas de
  script en ligne : le CSS critique n'est pas injecté en ligne) ; HSTS est envoyé par l'API sur les requêtes HTTPS
  (TLS terminé par le proxy, `X-Forwarded-Proto`). Contrôlé par `PlatformWebIT#securityHeadersArePresent`.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
| 1.1 | 2026-12-07 | D&D Data&Development | Gestionnaire de paie soumis au MFA ; contrôle de concordance du royaume |
