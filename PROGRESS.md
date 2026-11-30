# PROGRESS — D&D ERP

Suivi par phase (plan §11). Le détail exigence par exigence est généré dans
`docs/traceability.md` / `docs/traceability.csv` (`python3 scripts/traceability.py`).

| Phase | Contenu | Statut |
| --- | --- | --- |
| 0 | Squelette, CI, docker-compose, Modulith + ArchUnit, shell Angular FR/AR/EN, SSO | ✅ Terminée — critères verts localement (CI GitHub à confirmer au premier run) |
| 1 | Socle `platform` + `masterdata` | ⏳ À démarrer |
| 2 | Finance, trésorerie, fiscalité, immobilisations, budgets | — |
| 3 | Achats + import/transit + portail fournisseur | — |
| 4 | Stocks + entrepôt + mobile + étiquettes | — |
| 5 | Ventes + CRM + portail client + logistique + POS | — |
| 6 | Production + APS + bétail vif | — |
| 7 | Qualité + HACCP + chaîne du froid | — |
| 8 | Maintenance | — |
| 9 | RH + paie + notes de frais | — |
| 10 | BI + KPI + alertes + Power BI | — |
| 11 | Interfaces + console de rejeu + IA | — |
| 12 | Durcissement sécurité / performance / PRA, Helm, documentation | — |

## Phase 0 — détail

**Livré**
- Catalogue des exigences extrait du PDF : `docs/requirements/exigences_inalca.csv`
  (573 exigences dont 401 MUST, 42 scénarios SCE, 9 démonstrations D01-D09).
- Backend : modules Maven `platform`, `masterdata`, `app` ; Spring Boot 3.5.16, Spring Modulith 1.4.9 ;
  schéma PostgreSQL et historique Flyway par module ; outbox Modulith ; resource server JWT
  (issuer + audience) ; erreurs métier codées et traduites FR/AR/EN ; OpenAPI (`/v3/api-docs`,
  Swagger UI) ; Actuator health/prometheus ; en-têtes de sécurité.
- Keycloak : realm `dd-erp`, 23 rôles Annexe G (libellés FR/AR/EN), 23 utilisateurs de démo,
  PKCE, audience API, verrouillage après 5 échecs, politique de mot de passe, journal des événements.
- Frontend : Angular 22 (standalone, signals), Material, navigation des 32 domaines en lazy loading,
  OIDC code flow + PKCE, FR/AR/EN avec RTL complet, configuration d'exécution, PWA.
- Docker : images backend/frontend non-root avec healthcheck ; `docker compose up` (racine) lance
  PostgreSQL 16, RabbitMQ, Redis, MinIO, Keycloak 26.4, backend, frontend.
- CI GitHub Actions : backend, frontend, E2E sur la stack compose, matrice de traçabilité, Trivy ;
  workflow hebdomadaire OWASP Dependency-Check + npm audit.

**Tests (verts en local, 30/11/2026)**
- Backend : 22 tests (unitaires, intégration Testcontainers PostgreSQL + Keycloak réel, ArchUnit,
  Modulith) — Checkstyle et SpotBugs sans violation.
- Frontend : 6 tests Vitest (RTL, parité des clés de traduction, garde d'authentification), ESLint OK.
- E2E Playwright sur la stack compose : 5 scénarios (connexion SSO, bascule arabe RTL / anglais,
  navigation lazy, mot de passe erroné refusé, déconnexion).
- Trivy (vulnérabilités HIGH/CRITICAL, secrets, misconfigurations) : propre, avec 2 exceptions
  documentées (ADR 0005).

**Traçabilité** : 8 exigences couvertes partiellement (DSI-159, DSI-160, DSI-163, DSI-168,
EXT-0415, EXT-0416, EXT-0418, EXT-0442) ; aucune exigence déclarée complète en phase 0.

**Points ouverts**
- ADR 0005 : Spring Boot 3.5 / Spring Framework 6.2 sont hors support open source ; deux CVE
  critiques n'ont de correctif qu'en Spring Framework 7 (Spring Boot 4). Non exploitables dans
  D&D ERP (pas de vues XSLT/SSE), acceptées temporairement — décision de migration à prendre.
- MinIO : les images officielles ne sont plus publiées sur Docker Hub ; `pgsty/minio` utilisée par
  défaut (variable `MINIO_IMAGE`).
- MFA conditionnel par rôle (finance, paie, admin) : rôle `MFA_REQUIRED` livré, flux
  d'authentification à brancher en phase 1.
