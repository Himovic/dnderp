# Journal des modifications

Format : [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/), versionnage sémantique. Une version par phase
livrée (plans dans `docs/plans/phase-N.md`).

## [0.13.1] — 2026-12-07 — Documentation détaillée
### Ajouté
- Manuel détaillé en français `docs/manuel/` : 12 chapitres techniques (architecture, environnements DEV / TEST /
  PROD, déploiement, Keycloak et MFA, autorisations, plateforme, API, données, BI / IA, exploitation, tests,
  développement), 13 chapitres fonctionnels écran par écran, 12 démonstrations illustrées par les captures des tests
  de bout en bout, 10 annexes générées (`scripts/generate_manual_annexes.py`) ; captures produites par
  `e2e/docs/capture.spec.ts` et par `shot()` des scénarios (`DOC_SHOTS_DIR`).
- Registre de la GED : écran de recherche paginée des documents d'une société (objet, type, empreinte, conservation,
  téléchargement) et `GET /api/v1/platform/dms/register`.
### Modifié
- Barre supérieure et menu adaptés aux petits écrans (menu en surimpression sous 720 px).
- `DocumentationTest` contrôle aussi le manuel : en-têtes, historique, liens, ancres et images.

## [0.13.0] — 2026-12-07 — Phase 12
### Ajouté
- MFA par rôle sensible, demandes d'accès datées validées par le RSSI, historique des connexions (SCE-040, D09).
- Sauvegardes chiffrées déclarées et vérifiées, exercices PRA (RTO / RPO), journal des déploiements, export de
  réversibilité ; scripts `deploy/backup/` ; documentation d'exploitation `docs/ops/`.
- Analyses des ventes rapprochées de la comptabilité et historique client ; contrôles de lot, réévaluation du CUMP,
  valorisations du stock et historique des coûts, historique de péremption ; tableau de bord maintenance paramétrable ;
  historique de la supervision des interfaces ; écran « Réévaluations ».
- Chart Helm `deploy/helm/dd-erp`, image de sauvegarde, en-têtes de sécurité (CSP, HSTS), tests de charge k6
  (`perf/`, rapport `docs/performance.md`), index trigrammes de recherche, contrôle automatique de la documentation.
### Corrigé
- Gestionnaire de paie soumis au MFA dans le royaume Keycloak comme dans l'API ; rôle technique `MFA_REQUIRED` retiré
  du profil utilisateur.

## [0.12.0] — 2026-12-07 — Phase 11
### Ajouté
- Fiches d'interfaces validées, console de rejeu, clients API, supervision, assistant IA (SCE-042).

## [0.11.0] — 2026-12-07 — Phase 10
### Ajouté
- BI : indicateurs publiés par les modules, instantanés mensuels figés, alertes, exports contrôlés, connecteur BI (D08).

## [0.10.0] — 2026-12-05 — Phase 9
### Ajouté
- RH, paie et notes de frais (H2R).

## [0.9.0] — 2026-12-01 — Phase 8
### Ajouté
- Maintenance (GMAO) : équipements, demandes, ordres de travail, préventif, pièces (D06).

## [0.8.0] — 2026-12-01 — Phase 7
### Ajouté
- Qualité (Q2R), HACCP et chaîne du froid (D05).

## [0.7.0] — 2026-12-01 — Phase 6
### Ajouté
- Production, planification (MRP multi-niveaux, APS), sous-traitance, élevage et abattage (D04).

## [0.6.0] — 2026-12-01 — Phase 5
### Ajouté
- Order-to-cash, CRM, logistique, points de vente et portail client (D02).

## [0.5.0] — 2026-12-01 — Phase 4
### Ajouté
- Stocks (grand livre des mouvements, FEFO), entrepôt (WMS), étiquettes GS1, terminal mobile (D03).

## [0.4.0] — 2026-11-30 — Phase 3
### Ajouté
- Achats (PCI 0 à 5), import et transit, portail fournisseur (D01).

## [0.3.0] — 2026-11-30 — Phase 2
### Ajouté
- Finance : comptabilité SCF, fiscalité, trésorerie, immobilisations, budgets, consolidation (D07).

## [0.2.0] — 2026-11-30 — Phase 1
### Ajouté
- Plateforme (IAM, SoD, audit chaîné, numérotation, workflow, GED, imports) et données de base.

## [0.1.0] — 2026-11-30 — Phase 0
### Ajouté
- Squelette du dépôt, backend modulaire, SSO, interface multilingue, pile docker compose, CI.
