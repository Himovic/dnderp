# Phase 0 — Squelette, CI, environnement de développement

## Objectif
Poser un socle exécutable sur lequel toutes les phases suivantes s'appuient : dépôt structuré,
backend modulaire vérifié, SSO Keycloak, interface Angular multilingue (FR/AR/EN, RTL), stack
Docker complète et intégration continue.

## Critères d'acceptation (cahier de construction §11)
| Critère | Preuve |
| --- | --- |
| `docker compose up` démarre tout | `docker compose up -d --build --wait` → postgres, rabbitmq, redis, minio, keycloak, backend, frontend démarrés (healthchecks verts) |
| Login SSO | `e2e/tests/phase0-sso.spec.ts` (redirection Keycloak → connexion → API `/me` avec rôle Annexe G) ; `KeycloakSsoIT` (realm livré importé dans un vrai Keycloak, jeton accepté, jeton altéré refusé) |
| CI verte | `.github/workflows/ci.yml` : backend (tests + Checkstyle + SpotBugs + ArchUnit + Modulith), frontend (lint + tests + build), E2E (compose + Playwright), traçabilité, Trivy |

## Incréments
1. Catalogue d'exigences : extraction du PDF → `docs/requirements/exigences_inalca.csv`
   (573 exigences + 42 SCE + 9 démonstrations) par `scripts/extract_requirements.py`.
2. Backend Maven multi-modules : `platform`, `masterdata`, `app` ; Spring Modulith ; schéma
   PostgreSQL par module avec migrations Flyway par module ; outbox (event publication registry).
3. Sécurité : resource server JWT (issuer + audience), mapping des rôles Keycloak, en-têtes de
   sécurité, CORS paramétrable, erreurs métier codées et traduites (RFC 9457).
4. Tests d'architecture : `ModularityTest` (frontières de modules), `ArchitectureRulesTest`
   (pas de `double` pour montants/poids, pas d'injection de champ, `java.time`, schéma par entité,
   contrôleurs dans `web`).
5. Keycloak : realm `dd-erp` (clients `dd-erp-web` PKCE et `dd-erp-api`), 23 rôles Annexe G,
   1 utilisateur de démo par rôle, verrouillage après échecs, politique de mot de passe, OTP prêt.
6. Angular : shell Material, navigation des 32 domaines (lazy routes), OIDC code flow + PKCE,
   FR/AR/EN avec bascule RTL, configuration d'exécution `/config.json`, PWA.
7. Docker : Dockerfiles multi-étapes non-root, compose de développement, secret de build
   `extra_ca` pour proxy TLS d'entreprise.
8. CI + matrice de traçabilité générée (`scripts/traceability.py`) avec notion de couverture partielle.

## Hors périmètre (phases suivantes)
RBAC fin par permissions et périmètres, SoD, workflow, audit chaîné, numérotation, GED, import
générique (phase 1) ; flux MFA conditionnel par rôle (phase 1) ; Helm/k3s, observabilité
Grafana/Loki/OTel (phase 12).
