---
title: T11 — Qualité logicielle, tests, intégration continue et traçabilité
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T11 — Qualité logicielle, tests, intégration continue et traçabilité

## 1. Pyramide de tests

| Niveau | Outil | Volume | Ce qui est vérifié |
|---|---|---|---|
| Architecture | Spring Modulith `verify()`, ArchUnit | `ModularityTest`, `ArchitectureRulesTest` | frontières des modules, schéma par entité, pas de `double`/`Date`, contrôleurs en `..web..` |
| Intégration backend | JUnit 5 + Testcontainers (PostgreSQL, Keycloak) | 60 classes `*IT`, ~400 tests | chaque service sur une vraie base ; **chaque contrôle PCI / SoD a un test nominal et un test « violation refusée »** |
| Unitaires backend | JUnit 5 | 15 classes `*Test` | calculs purs (IRG, GS1, formats), documentation (`DocumentationTest`) |
| Frontend | Vitest (`ng test`) + ESLint (`ng lint`) | composants, traductions (`translations.spec.ts` : mêmes clés FR/AR/EN) | |
| Service IA | pytest | `ai/tests/test_service.py` | prévision, anomalies, extraction |
| De bout en bout | Playwright | 41 scénarios (`e2e/tests/phase*.spec.ts`) | parcours réels multi-utilisateurs par la vraie page Keycloak (MFA compris) sur la pile `docker compose` |
| Charge | k6 | `perf/erp-load.js` | p95 listes < 800 ms, recherche < 1 s, KPI < 2 s, erreurs < 1 % |
| Sécurité | Trivy, OWASP Dependency-Check, test des en-têtes | CI | vulnérabilités HIGH/CRITICAL bloquantes, secrets, mauvaises configurations, CSP sans violation |

Bases de test partagées par module : `PlatformIntegrationTest`, `MasterdataIntegrationTest`,
`PurchasingIntegrationTest`, `InventoryIntegrationTest`, `SalesIntegrationTest`, `HrIntegrationTest` (un contexte
Spring et un conteneur PostgreSQL par module, publiés en *test-jar* pour les modules en aval). Les utilisateurs de
test s'obtiennent par `TestUsers.as(username, rôles…)` et les noms par `unique(prefix)` (base partagée).

## 2. Commandes

```bash
cd backend && mvn -B verify                       # tout : compilation, tests, Checkstyle, SpotBugs (Docker requis)
cd backend && mvn -B -Dquick verify               # sans analyse statique
cd backend && mvn -B -Psecurity verify            # OWASP Dependency-Check (NVD_API_KEY recommandé)
cd frontend && npm ci && npx ng lint && npx ng test --watch=false && npx ng build
cd ai && pip install -r requirements-dev.txt && python -m pytest -q
docker compose up -d --build --wait && cd e2e && npm ci && npx playwright test --trace off
eval "$(node perf/get-token.mjs)" && k6 run -e VUS=50 -e HOLD=5m perf/erp-load.js
```

## 3. Intégration continue (`.github/workflows/ci.yml`)

| Job | Contenu | Bloquant |
|---|---|---|
| Backend | `mvn verify` (tests Testcontainers, Checkstyle, SpotBugs, ArchUnit), rapports JUnit en artefact | oui |
| Frontend | `npm ci`, `ng lint`, `ng test`, `ng build --configuration production` | oui |
| End-to-end | `docker compose up --build --wait`, Playwright, journaux de la pile en cas d'échec | oui |
| AI service | pytest | oui |
| Deployment artefacts | `helm lint --strict`, `helm template` (valeurs par défaut et minimales), syntaxe des scripts de sauvegarde, construction et contrôle de l'image de sauvegarde (non root, outils présents, refus sans phrase secrète) | oui |
| Traceability | `scripts/traceability.py` à partir des rapports JUnit et Playwright, matrice en artefact | oui |
| Trivy | vulnérabilités, secrets, mauvaises configurations (échec sur HIGH ou CRITICAL ; exceptions justifiées dans `.trivyignore` avec renvoi à l'ADR 0005) | oui |

Le workflow `perf.yml` exécute chaque dimanche à 02:37 le test de charge k6 sur une pile complète et publie le
résumé (`perf-summary`).

## 4. Traçabilité exigences → tests (règle 9)

- Source : `docs/requirements/exigences_inalca.csv` (573 exigences FIN/TRS/ACH/VEN/STK/PRO/QUA/MAI/RH/BI/DSI et
  EXT-0001..0444, 42 scénarios SCE, 9 démonstrations D01..D09), reconstruit depuis le cahier des charges par
  `scripts/extract_requirements.py` ; index : `docs/requirements/INDEX.md`.
- Liaison :
  - Java : `@Requirement("FIN-001")` ou `@Requirement(value = {"EXT-0416"}, partial = true)` (répétable) ;
  - Playwright / Vitest : étiquette dans le titre `test('[SCE-003] …')`, `[~DSI-163]` pour une couverture partielle.
- `python3 scripts/traceability.py` calcule pour chaque exigence **PASS / PARTIAL / FAIL / NOT_RUN / NOT_COVERED** et
  produit `docs/traceability.md` et `docs/traceability.csv` (réponse `STD` seulement si PASS).
- Porte de sortie : `python3 scripts/traceability.py --check-must` — **401 / 401 exigences MUST au statut PASS**.

État de la version livrée : 557 PASS, 4 PARTIAL, 12 NOT_COVERED (exigences SHOULD / COULD), 0 FAIL — voir la
[matrice](../../traceability.md).

## 5. Normes de code

| Domaine | Norme |
|---|---|
| Java | Java 21, injection par constructeur uniquement, 2 espaces, 120 colonnes, pas d'import joker (Checkstyle), SpotBugs sans alerte |
| Montants | `BigDecimal` uniquement ; DZD 2 décimales, prix unitaires 4, quantités 3 |
| Erreurs | `throw new BusinessException("CODE", args…)` + clé `error.CODE` dans les 4 fichiers de messages du module |
| Nommage des beans | noms de services et contrôleurs uniques entre modules (`@Service("salesOrderService")`) |
| Angular | composants autonomes, signaux, `OnPush`, préfixe `erp-`, `data-testid` pour les tests E2E, aucun libellé en dur (ngx-translate) |
| Commentaires | en anglais dans le code ; libellés d'interface FR / AR / EN |
| Documentation | en-tête contrôlé, historique, liens valides, ADR avec statut, journal des modifications par version (`DocumentationTest`) |

## 6. Documentation livrée avec le code

`DocumentationTest` (module `app`) vérifie à chaque construction : présence des documents obligatoires, en-tête
(titre, version, propriétaire, auteur, relecteur **différent** de l'auteur, date de relecture non future) des
documents contrôlés (`docs/README.md`, `docs/ops/`, `docs/user-guides/`, `docs/manuel/`), dernière ligne de
l'historique égale à la version, liens internes valides dans tout `docs/`, statut de chaque ADR, numérotation des ADR
sans trou, entrée du `CHANGELOG.md` pour chaque phase, OpenAPI 3.1 publiée.

Les captures d'écran de ce manuel sont produites automatiquement (voir [README du manuel](../README.md#régénérer-les-captures)).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
