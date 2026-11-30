# PROGRESS — D&D ERP

Suivi par phase (plan §11). Le détail exigence par exigence est généré dans
`docs/traceability.md` / `docs/traceability.csv` (`python3 scripts/traceability.py`).

| Phase | Contenu | Statut |
| --- | --- | --- |
| 0 | Squelette, CI, docker-compose, Modulith + ArchUnit, shell Angular FR/AR/EN, SSO | ✅ Terminée |
| 1 | Socle `platform` + `masterdata` | ✅ Terminée — critères verts localement |
| 2 | Finance, trésorerie, fiscalité, immobilisations, budgets | ⏳ Suivante |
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

## Phase 1 — détail

**Critères d'acceptation (verts)**
| Critère | Tests |
| --- | --- |
| RBAC (rôles × permissions × périmètres, validité) | `IamIT` (7 tests), E2E `phase1-platform` |
| SoD à l'attribution (blocage, dérogation par un 2ᵉ admin, import SSO filtré) | `IamIT`, E2E conflit SOD_P2P_2 |
| SoD à l'exécution | `IamIT.executionSodRefusesSameActor`, `WorkflowIT` (auto-approbation), `ItemIT`, `PartnerIT` |
| Workflow à seuils (N+1 / DFC ≥ 500 k / DG ≥ 2 M DA, parallèle, délégation, escalade, refus) | `WorkflowIT` (8 tests) |
| Audit chaîné vérifié (append-only, falsification détectée) | `AuditChainIT` (3 tests), E2E vérification |
| Numérotation sans trou (40 allocations concurrentes, rollback) | `NumberingIT` |
| Import générique avec rejets (simulation, idempotence) | `ImportIT`, `MasterdataImportIT` |
| Double unité (pièces + poids réel, tolérance, conversions) | `DualQuantityIT`, E2E contrôle hors tolérance |

**Livré** — platform : organisation (sociétés, sites, calendrier ven.-sam. + fériés datés), IAM et
provisionnement JIT (ADR 0007), matrice SoD de la section 5 (36 règles, ADR 0008), 20 règles d'exécution,
revue des droits avec PV (SCE-041), journal d'audit chaîné, numérotation, paramètres datés et règles de
contrôle, moteur de workflow et boîte « À valider », GED, notifications/webhooks, import/export,
vues/favoris/recherche globale, helpdesk SLA, console technique, transport de paramétrage signé.
masterdata : unités/conversions, familles illimitées, articles avec circuit de validation par le
propriétaire, doublons (trigrammes), GTIN, double unité, tiers (RC/NIF/NIS/AI paramétrables, doublons,
validation, RIB avec clé et contre-appel), entrepôts/zones/emplacements, tableau de bord qualité des
données, imports articles/tiers. Frontend : boîte « À valider », administration (utilisateurs avec
simulation SoD, rôles, SoD, audit, imports, console), référentiels (articles, tiers, logistique,
gouvernance), helpdesk, sélecteur de société. Jeu de démo fictif INALCA (`seed/sql`).

**Tests** : backend 64 (platform 40, masterdata 10, app 14) + Checkstyle/SpotBugs/ArchUnit/Modulith ;
frontend 6 (Vitest) + ESLint ; E2E 9 scénarios Playwright sur la stack compose.

**Points ouverts** : MFA conditionnel (rôles `mfa_required` marqués, flux Keycloak en phase 12) ;
OCR des pièces (phase 11) ; écrans d'administration des circuits de workflow et des paramètres
(API disponibles).
