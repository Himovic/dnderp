---
title: Manuel D&D ERP — documentation technique et fonctionnelle
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Manuel D&D ERP — documentation technique et fonctionnelle détaillée

Ce manuel décrit **tout** l'ERP D&D tel que livré pour INALCA Algérie : architecture, environnements DEV / TEST /
PROD, déploiement, authentification Keycloak et MFA, autorisations et contrôle interne, chaque module métier écran
par écran, la BI, les interfaces et l'assistant IA, puis des **démonstrations pas à pas** illustrées par les captures
d'écran de l'application réelle. Il complète les documents d'exploitation ([`docs/ops`](../ops/installation.md)) et
les guides utilisateur courts ([`docs/user-guides`](../user-guides/README.md)).

| Public | Commencer par |
|---|---|
| Direction, chefs de projet | [T01](technique/T01-architecture.md), [F00](fonctionnel/F00-prise-en-main.md), les démonstrations D01 à D12 |
| Utilisateurs métier, key users | [F00](fonctionnel/F00-prise-en-main.md) puis le chapitre F de son domaine, la démonstration associée |
| Administrateurs, RSSI | [T02](technique/T02-environnements.md) à [T05](technique/T05-autorisations-securite.md), [T10](technique/T10-exploitation.md), [F01](fonctionnel/F01-administration.md), [D09](demonstrations/D09-securite-gouvernance.md) |
| Développeurs, intégrateurs | [T01](technique/T01-architecture.md), [T06](technique/T06-plateforme.md) à [T08](technique/T08-donnees.md), [T11](technique/T11-qualite-tests.md), [T12](technique/T12-developpement.md), [annexe A9](annexes/A9-api.md) |

## 1. Documentation technique

| Chapitre | Contenu |
|---|---|
| [T01 — Architecture générale](technique/T01-architecture.md) | vue d'ensemble, monolithe modulaire, modules, flux, technologies |
| [T02 — Environnements DEV, TEST et PROD](technique/T02-environnements.md) | rôle de chaque environnement, configuration, variables, données |
| [T03 — Construction et déploiement](technique/T03-deploiement.md) | images, docker compose, chart Helm, mise en production, versions |
| [T04 — Authentification, Keycloak et MFA](technique/T04-authentification-keycloak.md) | royaume, clients OIDC, rôles, flux MFA conditionnel, jetons, console Keycloak |
| [T05 — Autorisations, séparation des tâches, contrôle interne et sécurité](technique/T05-autorisations-securite.md) | RBAC et périmètres, SoD, règles PCI, audit chaîné, chiffrement, en-têtes |
| [T06 — Services de la plateforme](technique/T06-plateforme.md) | numérotation, workflows, paramètres, GED, notifications, imports, recherche |
| [T07 — API REST et interfaces](technique/T07-api-integration.md) | conventions REST, erreurs, clients API, interfaces entrantes / sortantes, rejeu, flux Power BI |
| [T08 — Données, migrations et événements](technique/T08-donnees.md) | schémas PostgreSQL, Flyway, événements de domaine, données de démonstration |
| [T09 — BI et IA](technique/T09-bi-ia.md) | fournisseurs de KPI, instantanés, alertes, sécurité des indicateurs, service IA |
| [T10 — Exploitation, supervision, sauvegarde et PRA](technique/T10-exploitation.md) | supervision, journaux, sauvegardes chiffrées, PRA, réversibilité |
| [T11 — Qualité, tests, CI et traçabilité](technique/T11-qualite-tests.md) | pyramide de tests, CI, matrice exigences → tests |
| [T12 — Guide du développeur](technique/T12-developpement.md) | poste de travail, conventions, ajouter un module, un KPI, une interface |

## 2. Documentation fonctionnelle

| Chapitre | Domaines |
|---|---|
| [F00 — Prise en main](fonctionnel/F00-prise-en-main.md) | connexion, MFA, accueil, *À valider*, recherche, listes, sociétés, langues, mobile |
| [F01 — Administration, sécurité, GED et support](fonctionnel/F01-administration.md) | utilisateurs, rôles, SoD, audit, sécurité, exploitation, imports, console, GED, support |
| [F02 — Données de base](fonctionnel/F02-donnees-de-base.md) | articles, unités, double unité, tiers, organisation logistique, gouvernance |
| [F03 — Finance](fonctionnel/F03-finance.md) | comptabilité, trésorerie, fiscalité, immobilisations, budgets, consolidation |
| [F04 — Achats et import](fonctionnel/F04-achats-import.md) | demandes, consultations, commandes, réceptions, factures, import / transit, portail fournisseur |
| [F05 — Stocks et entrepôt](fonctionnel/F05-stocks-entrepot.md) | lots, péremption, transferts, inventaires, valorisation, WMS, terminal mobile, étiquettes |
| [F06 — Ventes, CRM, caisse, logistique](fonctionnel/F06-ventes-crm-pos-logistique.md) | tarifs, commandes, livraisons, tournées, factures, recouvrement, CRM, points de vente, portail client |
| [F07 — Production, planification, bétail vif](fonctionnel/F07-production-planification-elevage.md) | nomenclatures, OF, rendements, balances, PDP / CBN, achat et abattage d'animaux |
| [F08 — Qualité et chaîne du froid](fonctionnel/F08-qualite-chaine-du-froid.md) | plans de contrôle, inspections, NC, CAPA, audits, HACCP, documents, capteurs |
| [F09 — Maintenance](fonctionnel/F09-maintenance.md) | équipements, préventif, DI, OT, contrats, arrêts |
| [F10 — RH, paie, notes de frais](fonctionnel/F10-rh-paie-frais.md) | dossiers, recrutement, congés, formation, évaluations, paie algérienne, notes de frais |
| [F11 — Pilotage et BI](fonctionnel/F11-pilotage-bi.md) | tableaux de bord, analyse et forage, alertes, paramétrage à quatre yeux, exports |
| [F12 — Interfaces et assistant IA](fonctionnel/F12-integration-ia.md) | supervision, fiches d'interface, clients API, rejeu, incidents, prévisions, anomalies, lecture de factures |

## 3. Démonstrations illustrées

Chaque démonstration reprend un test de bout en bout Playwright exécuté sur la pile complète ; les captures
(`img/demo`) sont prises **pendant** ce test, à chaque étape, avec l'utilisateur connecté indiqué dans le nom du fichier.

| Démonstration | Cycle |
|---|---|
| [D01 — Achats](demonstrations/D01-achats.md) | demande → approbation → commande → réceptions → facture en écart → BAP motivé → portail fournisseur ; consultation à trois offres |
| [D02 — Ventes](demonstrations/D02-ventes.md) | commande avec remise validée → préparation FEFO → tournée → BL émargé → facture → avoir → encaissement lettré |
| [D03 — Stocks et traçabilité](demonstrations/D03-stocks-tracabilite.md) | lot bloqué à double libération, péremption, scan, contrôle à l'aveugle, GS1, traçabilité ; inventaire tournant |
| [D04 — Production](demonstrations/D04-production.md) | OF de découpe, consommation par lot, rebut, quarantaine, rendement |
| [D05 — Qualité](demonstrations/D05-qualite.md) | inspection non conforme, NC, CAPA, recontrôle, libération ; audit HACCP ; écart CCP |
| [D06 — Maintenance](demonstrations/D06-maintenance.md) | préventif sur compteur, pièce, permis, recette, clôture, coûts ; correctif sur panne |
| [D07 — Finance](demonstrations/D07-finance.md) | écriture validée, paiement à double signature, relevé, rapprochement, balance |
| [D08 — Pilotage et BI](demonstrations/D08-pilotage-bi.md) | tableau de direction, forage, export contrôlé, tableaux par domaine, seuil à quatre yeux |
| [D09 — Sécurité et gouvernance](demonstrations/D09-securite-gouvernance.md) | SSO Keycloak, MFA, langues / RTL, déconnexion, SoD bloquante, gouvernance d'article, audit |
| [D10 — RH et paie](demonstrations/D10-rh-paie.md) | congés, formation, paie, notes de frais |
| [D11 — Interfaces et IA](demonstrations/D11-integration-ia.md) | flux API rejeté, supervision, correction, rejeu, révocation ; prévision, anomalies, lecture de facture |
| [D12 — Scénarios complémentaires](demonstrations/D12-scenarios-complementaires.md) | CRM, caisse, portail client, CBN, bétail vif, valorisation datée |

## 4. Annexes de référence

Les annexes sont **générées** depuis le paramétrage par défaut (base DEV) et le royaume Keycloak par
`scripts/generate_manual_annexes.py` : elles sont exhaustives et ne se modifient pas à la main.

| Annexe | Contenu |
|---|---|
| [A1 — Rôles](annexes/A1-roles.md) | rôles, MFA, nombre de permissions, comptes de démonstration |
| [A2 — Permissions](annexes/A2-permissions.md) | permissions `module:ressource:action` par module et rôles qui les détiennent |
| [A3 — Séparation des tâches](annexes/A3-separation-des-taches.md) | règles de conflit de rôles (BLOCK / ALERT) et règles d'exécution |
| [A4 — Règles de contrôle](annexes/A4-regles-de-controle.md) | règles PCI BLOCK / WARN / OFF et seuils par défaut |
| [A5 — Paramètres](annexes/A5-parametres.md) | paramètres par défaut par module |
| [A6 — Schémas comptables](annexes/A6-schemas-comptables.md) | schémas de comptabilisation par événement |
| [A7 — Indicateurs](annexes/A7-indicateurs.md) | tableaux de bord et KPI (unité, seuils, axes, confidentialité) |
| [A8 — Dictionnaire de données](annexes/A8-dictionnaire-de-donnees.md) | tables et colonnes par schéma |
| [A9 — API](annexes/A9-api.md) | points d'accès REST par module |
| [A10 — Codes d'erreur](annexes/A10-codes-erreur.md) | codes métier et messages FR |

## 5. Conventions de lecture

- Les **noms d'utilisateur** de démonstration sont en `police fixe` (`comptable`, `daf`…) ; mot de passe commun
  `DemoErp2026!`, secret OTP des rôles MFA `DemoErpOtpSecret2026` — **démonstration uniquement**, jamais en TEST ou
  PROD.
- Les **libellés d'écran** sont en *italique*, les **statuts** en gras ; les codes de règles, permissions et erreurs
  sont ceux de l'application (voir les annexes).
- Les données visibles (INALCA-DZ, tiers, articles, montants) sont **fictives** (`seed/`).
- Le chemin d'un écran est indiqué *Groupe → Domaine → Onglet* tel qu'il apparaît dans le menu latéral.

## Régénérer les captures

Les captures sont produites par Playwright contre une pile démarrée (données de démonstration) ; elles se
régénèrent à chaque version pour rester fidèles à l'interface.

```bash
docker compose up -d --build --wait
```

```bash
cd e2e && npm ci && npx playwright test -c docs.config.ts --trace off
```

```bash
cd e2e && DOC_SHOTS_DIR=../docs/manuel/img/demo npx playwright test --trace off
```

```bash
python3 scripts/generate_manual_annexes.py
```

Version PDF consolidée (couverture, sommaire, signets, diagrammes rendus, toutes les captures) :

```bash
cd scripts/manual-pdf && npm ci && npm run build
```

Le fichier `docs/manuel/build/DD-ERP-manuel.pdf` (A4, environ 370 pages) est un produit de construction : il n'est pas
versionné et se régénère à chaque version.

- `e2e/docs/capture.spec.ts` parcourt chaque écran (`img/ecrans`, nommage `<domaine>-<n>-<écran>.jpg`) avec le
  compte métier adéquat, y compris la console Keycloak (`kc-*`) et le terminal mobile.
- Les scénarios E2E (`e2e/tests`) prennent une capture à chaque étape quand `DOC_SHOTS_DIR` est défini
  (`<scénario>-<étape>-<utilisateur>[-<libellé>].jpg`, fonction `shot()` de `e2e/tests/helpers.ts`).
- `DocumentationTest` vérifie l'en-tête, l'historique et chaque lien (y compris les images) de ce manuel.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
