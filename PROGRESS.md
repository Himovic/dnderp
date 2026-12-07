# PROGRESS — D&D ERP

Suivi par phase (plan §11). Le détail exigence par exigence est généré dans
`docs/traceability.md` / `docs/traceability.csv` (`python3 scripts/traceability.py`).

| Phase | Contenu | Statut |
| --- | --- | --- |
| 0 | Squelette, CI, docker-compose, Modulith + ArchUnit, shell Angular FR/AR/EN, SSO | ✅ Terminée |
| 1 | Socle `platform` + `masterdata` | ✅ Terminée — critères verts localement |
| 2 | Finance, trésorerie, fiscalité, immobilisations, budgets, consolidation | ✅ Terminée — critères verts localement |
| 3 | Achats + import/transit + portail fournisseur | ✅ Terminée — critères verts localement |
| 4 | Stocks + entrepôt + mobile + étiquettes | ✅ Terminée — critères verts localement |
| 5 | Ventes + CRM + portail client + logistique + POS | ✅ Terminée — critères verts localement |
| 6 | Production + APS + bétail vif | ✅ Terminée — critères verts localement |
| 7 | Qualité + HACCP + chaîne du froid | ✅ Terminée — critères verts localement |
| 8 | Maintenance | ✅ Terminée — critères verts localement |
| 9 | RH + paie + notes de frais | ✅ Terminée — critères verts localement |
| 10 | BI + KPI + alertes + Power BI | ✅ Terminée — critères verts localement |
| 11 | Interfaces + console de rejeu + IA | ✅ Terminée — critères verts localement |
| 12 | Durcissement sécurité / performance / PRA, Helm, documentation | ✅ Terminée — porte `--check-must` verte (401/401 MUST) |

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

## Phase 2 — détail

**Critères d'acceptation (verts)** — voir `docs/plans/phase-2.md` (tableau des tests d'acceptation) :
cycle comptable complet, clôture mensuelle avec contrôles bloquants contribués par les modules,
rapprochement bancaire, états SCF, démonstration D07 de bout en bout (E2E `phase2-finance`).

**Livré**
- `finance` : plan SCF (modèle) et plans multiples, exercices/périodes avec fermeture par module,
  journaux paramétrables, écritures équilibrées et numérotées sans trou, validation par un autre
  comptable, immuabilité et extourne, écritures récurrentes, lettrage auto/manuel avec tolérance,
  axes analytiques illimités et clés de répartition (100 %), schémas de comptabilisation paramétrables
  par événement, cours de change datés (SPOT/AVERAGE/CLOSING), balances, grand livre, journaux,
  balance âgée, bilan, TCR, flux de trésorerie, clôture avec check-list (`ClosingCheck`), table de
  passage vers le plan groupe. API `Ledger`.
- `tax` : taxes et taux datés (TVA 19/9/0, timbre espèces à tranches, IBS, IRG à barème progressif,
  retenue à la source, TAP désactivée), ajout/retrait sans code, G50 préparatoire, liquidation TVA.
  API `TaxEngine`.
- `treasury` : comptes bancaires, mandats plafonnés, formats de relevé paramétrables, import idempotent,
  rapprochement automatique (montant, date ± N jours, référence) et exceptions, état de rapprochement,
  propositions de paiement → ordres à double signature, anti-fraude RIB, fichier de virement,
  lettrage, chèques/effets, prévisions hebdomadaires prévu/réalisé.
- `assets` : registre, catégories paramétrables, plans linéaire (prorata temporis) et dégressif
  (coefficients, bascule linéaire), mise en service (SoD), dotations mensuelles, transferts, cessions
  avec dotation complémentaire, inventaire physique (manquants, déplacés).
- `budget` : versions et révisions (référence unique par exercice), validation (SoD), contrôle
  budgétaire des engagements (`BudgetControl`, règle `BUDGET_EXCEEDED` BLOCK/WARN, horizon YEAR/YTD),
  autorisations de dépassement, budget/réalisé.
- `consolidation` : périmètres illimités, intégration globale/proportionnelle, minoritaires, conversion
  DZD→EUR (clôture/moyen, écart de conversion), éliminations intra-groupe paramétrées avec contrôle
  d'écart, exécutions conservées et export CSV.
- Rôle `TREASURER`, mandataires (`EXECUTIVE`, `KEY_USER_FINANCE`) et règles d'exécution (ADR 0009) ;
  utilisateurs de démo `tresorier`, `daf`, `chef-comptable`.
- Frontend : comptabilité (écritures, saisie, validation, extourne, états, clôtures, paramétrage),
  trésorerie (paiements, ordre de virement, rapprochement, prévisions, comptes), fiscalité (taxes,
  G50), immobilisations (registre, mise en service, dotations), budgets, consolidation.
- Démonstration D07 : `docs/demo/D07-finance.md`.

**Tests** : backend 84 (platform 40, masterdata 10, finance 6, treasury 3, tax 2, assets 4, budget 2,
consolidation 2, app 15) + Checkstyle/SpotBugs/ArchUnit/Modulith ; frontend 8 (Vitest) + ESLint ;
E2E 10 scénarios Playwright (dont D07, rejouable sur les mêmes données).

**Traçabilité** : 77 exigences PASS (56 MUST), 23 PARTIAL, 0 FAIL ; D07, SCE-008, TRS-013 à TRS-019,
FIN-001..004/006/008/010/011 et EXT-0025..0036 au vert. Restent partiels en finance : clôture annuelle
(EXT-0037..0039), workflows financiers (FIN-009), analyse des écarts de coûts (FIN-012, avec la
production en phase 6).

**Corrections transverses** : provisionnement SSO sérialisé par utilisateur (requêtes parallèles de la
première connexion) ; `DataTable` annule la requête en cours à chaque rechargement (réponse tardive) ;
les écrans chargent leurs données quand la société courante est résolue.

**Points ouverts** : la comptabilisation des factures fournisseurs/clients viendra des modules
achats/ventes (phases 3 et 5) — en phase 2 elles sont saisies en écritures manuelles ou via `Ledger` ;
mise en équivalence non demandée (ADR 0010) ; formats de relevés propres à chaque banque algérienne à
ajouter par paramétrage ; barème de timbre à confirmer avec la loi de finances en vigueur.

## Phase 3 — détail

**Critères d'acceptation (verts)** — voir `docs/plans/phase-3.md` : cycle Procure-to-Pay complet avec
PCI 0 à 5 bloquants (test nominal + test de violation pour chacun), PCI 6 assuré par la trésorerie
(phase 2), réception partielle et reliquat, rapprochement tripartite avec tolérance paramétrable,
dossier d'import avec frais d'approche répartis, portail fournisseur cloisonné, D01 et SCE-001 à
SCE-004 verts (E2E `phase3-purchasing`).

**Livré**
- `purchasing` : DA (PCI 0), circuit d'approbation à seuils et engagement budgétaire (PCI 1),
  consultations à nombre minimal de devis et décision motivée (PCI 2), contrats-cadres validés par un
  autre utilisateur, BC adossés à une DA approuvée avec plafond (PCI 3), réceptions en double unité avec
  lots, contrôle de délai, surlivraison et quarantaine qualité (PCI 4), factures avec rapprochement BC ↔
  BR ↔ facture, acceptation motivée ou avoir, bon à payer par un autre utilisateur et comptabilisation
  (PCI 5), historique des prix, évaluation fournisseurs, alertes et synthèse quotidienne.
- `importtransit` : dossiers d'import (incoterm, devise, domiciliation, crédit/remise documentaire),
  expéditions, documents obligatoires, dédouanement (droits, TVA import déductible), frais d'approche
  répartis par valeur/poids/quantité et incorporés au stock.
- `supplierportal` : accès fournisseur relié explicitement à un tiers, commandes, confirmation, dépôt de
  factures (GED), statut de paiement ; traitement des dépôts par la comptabilité fournisseurs.
- Finance : schémas `PURCHASE_RECEIPT`, `SUPPLIER_INVOICE_MATCHED`, `LANDED_COST`, `IMPORT_VAT` ;
  codes TVA français (`TVA19`…) ; `Ledger.requireAnalyticValue`.
- Rôles : visa BAP du key user finance, lecture des BC par le magasinier, décision qualité du
  responsable qualité, DA par les services opérationnels, rôle externe `SUPPLIER_PORTAL` (ADR 0011).
- Frontend : demandes d'achat, consultation et comparatif, bons de commande avec réceptions et saisie
  de facture, factures (écart, acceptation, BAP), alertes et quarantaine, dossiers d'import, portail
  fournisseur. Démonstration D01 : `docs/demo/D01-procure-to-pay.md`.

**Tests** : backend 98 (platform 40, masterdata 10, finance 6, treasury 3, tax 2, assets 4, budget 2,
consolidation 2, purchasing 11, importtransit 1, supplierportal 1, app 16) + Checkstyle/SpotBugs/ArchUnit/
Modulith ; frontend 8 (Vitest) + ESLint ; E2E 12 scénarios Playwright.

**Traçabilité** : 132 exigences PASS, 0 FAIL ; ACH-020 à ACH-029, D01, SCE-001 à SCE-004 et
EXT-0046 à EXT-0090 au vert.

**Points ouverts** : les mouvements physiques de stock issus des réceptions arrivent avec le module
`inventory` (phase 4, événement `GoodsReceived`) ; la revalorisation des lots par les coûts d'approche
également (`LandedCostsAllocated`) ; formats d'échange EDI avec les transitaires à paramétrer.

## Phase 4 — détail

**Critères d'acceptation** — voir `docs/plans/phase-4.md` : grand livre de stock immuable en double unité,
lots avec statut qualité (blocage, double validation de libération, non-conformité, rebut au seuil), FEFO
bloquant, transferts inter-sites avec pertes en transit, inventaires tournants/annuels à l'aveugle validés par
un autre utilisateur, valorisation CUMP égale à la comptabilité (contrôle de clôture), WMS (rangement,
préparation par scan, contrôle final, cross-docking), étiquettes GS1-128, terminal mobile hors ligne ;
D03 et SCE-013 à SCE-022.

**Livré**
- `inventory` : lots (origine, DLC calculée par la durée de vie), mouvements immuables, soldes article × lot ×
  emplacement (pièces, poids réel, réservé), CUMP par article, réservations FEFO, sorties (`INV_FEFO_OVERRIDE`),
  blocage / libération à deux valideurs / NC / rebut (`INV_SCRAP_THRESHOLD`), alertes de péremption
  planifiées, traçabilité amont/aval, transferts inter-sites, inventaires (SoD `INV_ADJUSTMENT`, seuil
  `INV_ADJUSTMENT_VALUE`), consommation sur centre de coût, reprise du stock initial (import
  `inventory.opening-stock`), contrôle de clôture `INV_STOCK_EQUALS_LEDGER` ; écouteurs des réceptions,
  décisions qualité et frais d'approche.
- `warehouse` : règles de rangement, tâches confirmées par scan (`WMS_TEMPERATURE_CLASS`), listes de
  préparation FEFO, prélèvement par scan (`WMS_WRONG_LOT`), contrôle final à l'aveugle par un autre
  utilisateur (`O2C_PICKING_CONTROL`, `WMS_CONTROL_MISMATCH`), expédition comptabilisée (`GOODS_ISSUE`),
  cross-docking, étiquettes SSCC GS1-128 en ZPL et PDF ; API `WarehouseOrders` / `WarehouseEvents.Shipped`.
- Finance : schémas `INVENTORY_OPENING`, `GOODS_ISSUE`. Masterdata : recherche indexée d'un emplacement par
  code. Rôles (migration platform V9) : statut des lots réservé à la qualité, rebut au-delà du seuil et gros
  écarts d'inventaire à la Direction, contrôle final au chef d'équipe entrepôt (ADR 0012).
- Frontend : stock, lots et traçabilité, péremption, transferts, inventaires, valorisation ; tâches
  d'entrepôt, préparation et contrôle, étiquettes, terminal mobile (file hors ligne, scan clavier/caméra).
  Démonstration D03 : `docs/demo/D03-traceability.md`.

**Tests** : inventory 11 et warehouse 5 tests d'intégration/unitaires (nominal + violation pour chaque contrôle
bloquant), app 16 ; E2E 14 scénarios Playwright dont `phase4-inventory` (D03, SCE-014 à SCE-020).

**Traçabilité** : 178 exigences PASS (126 MUST), 21 partielles, 0 FAIL ; STK-050 à STK-063, D03, SCE-013 à
SCE-022 et EXT-0142 à EXT-0180 au vert.

**Points ouverts** : GTIN des articles (AI 01/02) à ajouter à la fiche article ; impression directe sur
imprimantes réseau (le ZPL est téléchargé) ; utilisateur qualité supplémentaire de démo pour finaliser la
double libération en E2E (couverte par les tests d'intégration).

## Phase 5 — détail

**Critères d'acceptation** — voir `docs/plans/phase-5.md` : cycle Order-to-Cash complet avec PCI 0 à 7 bloquants
(test nominal + test de violation), CRM, tournées avec preuve de livraison et chaîne du froid, caisses des magasins,
portail client cloisonné ; D02, SCE-005, SCE-006, SCE-009 à SCE-012 verts.

**Livré**
- `sales` : tarifs datés (client, groupe, général) activés par un autre utilisateur, barème de remises et
  promotions, commandes (prix du tarif imposé, remise hors barème validée par la Direction commerciale, encours et
  échus → blocage automatique levé par le crédit), allocation FEFO par le système avec reliquats, BL issus de
  l'expédition WMS et preuve de livraison (scan du BL émargé), factures construites depuis les BL (RC/NIF), avoirs
  motivés validés par un autre utilisateur, encaissements lettrés, balance âgée et relances planifiées.
- `crm` : opportunités, étapes et probabilités paramétrées, qualification obligatoire, activités, pipeline pondéré,
  conversion en client (tiers brouillon via `PartnerOnboarding`).
- `logistics` : flotte, chauffeurs, tournées, émargement à l'arrêt, relevés de température et blocage de clôture
  en cas de rupture non acquittée par la qualité, coût kilométrique.
- `pos` : caisses des magasins, sessions avec fond de caisse, tickets en double unité idempotents (hors ligne),
  sortie FEFO de l'emplacement magasin, comptage, Z validé par un autre utilisateur avec justification des écarts,
  comptabilisation des ventes, du coût et de l'écart.
- `customerportal` : compte relié à un client, catalogue à ses prix, commande soumise aux mêmes contrôles, commandes,
  factures et relevé.
- Finance : schémas `POS_DAILY_SALES`, `POS_CASH_VARIANCE` ; plateforme V10 (rôles O2C, rôle `CUSTOMER_PORTAL`, règles
  SoD d'exécution, retrait du joker logistique du chef d'équipe) ; démo : tarif général, barème, promotion, magasin
  Corso et sa caisse, camion frigorifique, compte `client-gros` (ADR 0013, `docs/demo/D02-order-to-cash.md`).
- Frontend : commandes, détail (soumission, validations, reliquats, BL et émargement, facturation), factures (avoirs,
  encaissement), recouvrement, tarifs ; pipeline CRM et opportunité ; tournées ; caisse ; espace client.

**Tests** : sales 6, crm 1, logistics 1, pos 2, customerportal 1 tests d'intégration (nominal + violation par
contrôle), app 17 ; E2E 18 scénarios Playwright dont `phase5-sales` (D02, SCE-009, SCE-011, SCE-012, caisse, portail).

**Points ouverts** : retours marchandises avec réintégration en stock (avoir sans retour physique aujourd'hui) ;
impression des documents commerciaux (PDF) ; relances par e-mail/SMS (notifications internes aujourd'hui).

## Phase 6 — détail

**Critères d'acceptation** — voir `docs/plans/phase-6.md` : OF de découpe de bout en bout avec PCI P2Pr 0 à 6
bloquants (test nominal + test de violation), CBN et capacité, bétail vif jusqu'à l'abattage ; D04, SCE-023 à
SCE-026 verts.

**Livré**
- `production` : postes de charge, nomenclatures inversées de découpe (entrées, sorties, sous-produits, déchets avec
  ratio de poids et part de coût) validées par un autre utilisateur, gammes ; OF figeant la nomenclature, lancement
  par un autre utilisateur que le créateur avec réservation FEFO et refus des manquants, consommations par lot et
  poids (encours), déclarations de sorties en quarantaine avec coûts joints, rebuts et arrêts motivés, fin d'OF
  refusée au-delà de la perte non déclarée tolérée, clôture financière par le contrôle de gestion (rendement, écart
  comptabilisé), généalogie des lots, rapport de rendements.
- `planning` : prévisions mensuelles, CBN à un niveau (prévisions + demande ferme − stock − OF ouverts), ordres
  planifiés FAB/ACHAT, charge vs capacité des postes, validation par le planificateur avec dérogation motivée,
  affermissement en OF, ordonnancement à capacité finie.
- `livestock` : parcs, achats d'animaux bouclés avec certificat sanitaire, pesées, inspections ante-mortem et
  traitements (délai d'attente), mortalité, ventes de vif, abattage en lot de carcasses avec rendement carcasse.
- Finance V7 (schémas production et bétail), plateforme V11 (rôle `PRODUCTION_LEAD` « Chef d'atelier », droits,
  SoD `P2PR_ORDER_LAUNCH` et `P2PR_BOM_APPROVAL`), démo : postes DECOUPE-1 et HACHOIR, nomenclature DEC-CARC-BOV,
  parc PARC-1, utilisateur `chef-atelier` (ADR 0014, `docs/demo/D04-production.md`).
- Frontend : OF (liste, détail avec lancement, consommation, déclarations, fin, clôture), nomenclatures, rendements,
  planification (prévisions, CBN, charge, ordonnancement), cheptel (achat, inspection, abattage).

**Tests (verts en local, 01/12/2026)** : `mvn -B install` complet (Checkstyle, SpotBugs) ; `ProductionOrderIT`, `PlanningIT`,
`LivestockIT` (nominal + violation par contrôle), `DemoSeedIT` ; E2E 21/21 ; traçabilité 279 PASS / 0 FAIL ;
E2E `phase6-production` (D04, SCE-023, SCE-024, SCE-026, planification, bétail vif).

**Compléments (01/12/2026)** : CBN multi-niveaux par code de bas niveau (refus des nomenclatures cycliques), OF de
sous-traitance (PRO-097, prestation constatée en encours et incorporée au coût), balances connectées (pesées à usage
unique, étalonnage échu bloquant, poids manuel interdit par paramètre) — ADR 0014 §8-10, écran Production › Balances.

## Phase 7 — détail

**Critères d'acceptation** — voir `docs/plans/phase-7.md` : cycle Q2R avec PCI 0 à 6 bloquants (test nominal + test de
violation), HACCP, chaîne du froid ; D05, SCE-027 à SCE-029 verts.

**Livré**
- `quality` : instruments et étalonnage ; plans de contrôle versionnés validés par un autre utilisateur ; lots
  d'inspection automatiques à la création d'un lot (réception, production) ou manuels ; prélèvement réservé à la
  qualité, résultats avec instrument étalonné et réactif tracé, conformité calculée ; décision d'usage, dérogation
  par un autre utilisateur ; garde de libération des lots (SPI inventaire `LotReleaseGuard`) ; non-conformités avec
  isolement immédiat, décision par un autre utilisateur, rebut validé par le contrôle de gestion puis la Direction
  au-delà de 5 M DA et comptabilisé ; CAPA (méthode, cause racine, plan validé, actions et preuves, efficacité à
  N+3 mois par l'AQ) ; audits (constats, CAPA, preuves, clôture) ; HACCP (CCP, surveillance, écart → NC,
  vérification, retards) ; documents qualité versionnés et approuvés ; indicateurs.
- `coldchain` : capteurs couvrant des emplacements, relevés, excursions confirmées après tolérance (NC, alerte,
  blocage automatique des lots paramétrable), excursions brèves, acquittement motivé, capteurs muets, registre
  journalier.
- Inventaire : événement `LotCreated`, API `LotQuality`, SPI `LotReleaseGuard` ; plateforme V13 (rôle
  `QUALITY_TECHNICIAN`, droits, règles SoD d'exécution) ; démo : instruments, plan PC-LIB-01, CCP-DEC-01, capteur
  TS-CF02, balance BAL-SOL-1, utilisateur `technicien-cq` (ADR 0015, `docs/demo/D05-quality.md`).
- Frontend : Qualité (tableau de bord, inspections, NC, CAPA, audits, HACCP, plans et instruments, documents) et
  Chaîne du froid (capteurs en temps réel, registre, excursions).

**Tests (verts en local, 01/12/2026)** : `mvn -B install` complet (25 modules, Checkstyle, SpotBugs) ; `QualityIT` (5 scénarios : inspection et garde de libération, NC et CAPA, rebut et seuils, audit et
documents, HACCP), `ColdChainIT` (2) ; E2E `phase7-quality` (D05, SCE-028, audit, HACCP et capteur).

**Points ouverts** : passerelle IoT et balances physiques (API prête) ; plans d'échantillonnage statistiques (NQA).

## Phase 8 — détail

**Critères d'acceptation** — voir `docs/plans/phase-8.md` : GMAO avec PCI maintenance 0 à 7 bloquants (test nominal +
test de violation) ; D06, SCE-030 à SCE-032 verts.

**Livré**
- `maintenance` : arborescence d'équipements sans limite de profondeur, criticité historisée, compteurs monotones ;
  plans préventifs calendaires et par compteur avec génération unique par échéance (planifiée et à la demande) ; DI
  qualifiées avec arrêt d'équipement, transformées en OT par un autre utilisateur ; diagnostic avec l'historique ;
  planification des techniciens et réservation FEFO des pièces ; permis de travail et consignation ; sorties de
  pièces par le magasin sur OT, comptabilisées, réapprovisionnement par demande d'achat au point de commande ;
  heures, compte rendu, prestations externes (DA approuvée au-delà du seuil, bon validé par le responsable) ;
  recette par la production ; valorisation figée et clôture ; MTBF, MTTR, disponibilité, % préventif à l'échéance,
  coûts par équipement, charge des techniciens.
- Achats : API `PurchaseRequisitions` (DA proposée par le système, soumise au workflow) ; finance V9
  (`MAINTENANCE_CONSUMPTION`) ; plateforme V14 (rôle `MAINTENANCE_MANAGER`, droits, SoD `MNT_ACCEPTANCE`,
  `MNT_CLOSING`) ; démo : arborescence de la ligne de découpe, compresseur CF02, compteur d'heures, plans PM-GRAISSAGE
  et PM-REV500, pièce PDR-LAME avec point de commande, utilisateur `resp-maintenance` (ADR 0016,
  `docs/demo/D06-maintenance.md`).
- Frontend : tableau de bord (indicateurs, fiabilité, coûts), DI, OT (diagnostic, planification, permis, pièces,
  heures, prestations, recette, clôture), équipements (arbre, compteurs, historique), préventif et planning.

**Tests (verts en local, 01/12/2026)** : `mvn -B install` complet (26 modules) ; E2E 26/26 ; `MaintenanceIT` (préventif calendrier et compteur, permis, magasin, recette, clôture, coûts ; correctif,
prestations et DA, MTBF/MTTR) ; E2E `phase8-maintenance` (D06, SCE-030 à SCE-032).

**Points ouverts** : application mobile du technicien (l'API est prête) ; import des historiques GMAO existants.

## Phase 9 — détail

**Critères d'acceptation** — voir `docs/plans/phase-9.md` : contrôles H2R (PCI 0 à 5, congés, notes de frais)
bloquants avec test nominal et test de violation ; SCE-033 à SCE-035 verts.

**Livré**
- `hr` : organisation (unités sans limite de profondeur, responsable hiérarchique, centre de coût), grades et grille,
  postes budgétés ; demandes d'embauche validées par un tiers ; dossiers et pièces (GED), intégration en paie validée
  par un tiers ; affectations et historique de carrière ; congés (acquisition, jours ouvrés paramétrés, réservation
  des jours en attente, approbation par le manager, clôture annuelle avec report plafonné), absences ; compétences et
  habilitations par poste, écarts, alertes d'expiration ; formation (besoins, sessions, présences, évaluation à froid,
  paiement contrôlé) ; campagnes d'évaluation, calibration, enveloppe d'augmentations ; sortie (STC, restitutions,
  quitus, révocation des accès par la sécurité) ; indicateurs (effectif, absentéisme, turnover, formation).
- `payroll` : rubriques et barème IRG datés, éléments variables plafonnés, calcul (CNAS, IRG, absences, heures
  supplémentaires), recalcul jusqu'à validation, variation M/M-1 justifiée, validation et virement séparés,
  écritures par salarié, fichier de virement, déclaration CNAS, bulletins en libre-service.
- `expenses` : notes de frais (catégories, indemnités kilométriques, plafonds, justificatifs), approbation par le
  manager, contrôle et comptabilisation, remboursement par la trésorerie.
- Finance V10 (`PAYROLL_PAYMENT`, `EXPENSE_REPORT`, `EXPENSE_PAYMENT`, tiers sur 421) ; plateforme V15 (rôles
  `PAYROLL_OFFICER`, `EMPLOYEE`, droits, SoD d'exécution H2R) ; démo V8 (organisation DG/PROD/QUAL, 4 salariés dont
  3 liés aux comptes `salarie`, `chef-atelier`, `technicien-cq`, compétences HACCP/DECOUPE) ; utilisateurs `gest-paie`
  et `salarie` (ADR 0017).
- Frontend : RH (vue d'ensemble, salariés et dossier, recrutement, congés, formation, évaluations), paie (paies du
  mois, détail et exports, mes bulletins), notes de frais (mes notes, notes à traiter, détail avec justificatifs).

**Tests (verts en local, 05/12/2026)** : `HrIT` (recrutement, intégration, sortie ; congés SCE-033 ; compétences,
formation, évaluations SCE-034/035), `PayrollIT` (calcul IRG/CNAS, contrôles, comptabilisation, virement, absences),
`ExpensesIT` ; `DemoSeedIT` ; E2E `phase9-hr` 4/4 (SCE-033, SCE-034/035, paie, note de frais).

**Points ouverts** : modèles de bulletin imprimables et déclaration annuelle (DAS) ; interface pointeuse (les
absences s'importent par l'import générique).

## Phase 10 — détail

**Critères d'acceptation** — voir `docs/plans/phase-10.md` : contrôles BI bloquants (paramétrage validé par un tiers,
historique figé, acquittement motivé, export confidentiel motivé et réservé, droit par tableau de bord) avec test
nominal et test de violation ; D08 et SCE-036 à SCE-039 verts.

**Livré**
- SPI plateforme `KpiProvider` / `KpiSupport` : 44 KPI publiés par 10 modules (ventes, finance, achats, stocks,
  entrepôt, production, qualité, maintenance, RH, paie, DSI/helpdesk), chacun avec valeur, ventilation par axe,
  filtres et documents sources liés à l'écran du document.
- Module `bi` (schéma 66) : paramétrage par société (seuils, cible, rôle responsable, confidentialité) modifié par
  demande validée par un tiers (SoD `BI_KPI_CHANGE`) ; historisation mensuelle planifiée et à la demande, empreinte
  SHA-256 et vérification, gel du mois ; alertes notifiées, acquittées avec analyse, clôturées au retour à la normale ;
  10 tableaux de bord paramétrables protégés par droit ; analyse (période, axe, filtre, historique, documents) ;
  exports CSV contrôlés (filigrane, motif, journal, audit) ; flux Power BI paginé et incrémental, vues en étoile
  (`docs/bi-data-model.md`) ; règle `BI_KPI_SLOW`.
- Plateforme V16 : droits BI par rôle (lecture du tableau de son domaine, contrôle de gestion administrateur,
  validation direction / key user finance, `bi:confidential:admin` pour RH / direction / contrôle de gestion).
- Frontend `bi` : tableaux de bord (cartes avec niveau, tendance 12 mois, alerte), analyse d'un KPI (barres
  cliquables, historique, documents, export), alertes, paramétrage et validations, journal des exports (ADR 0018).

**Corrections révélées par la campagne E2E complète** (base de démo réutilisée) :
- trésorerie : une ligne de paiement règle toutes les factures échues d'un fournisseur sans limite de longueur de
  la liste de références (`V2`), chaque facture payée est conservée (`V3`) et lettrée avec le paiement (l'écriture
  porte la référence de la facture unique, sinon le numéro de l'ordre) — `TreasuryIT` 30 factures ;
- IAM : la mise à jour de la dernière connexion (toutes les 15 min) ne passe plus par la version de l'entité ; des
  requêtes parallèles d'un même utilisateur ne provoquent plus d'erreur 500 de verrouillage optimiste
  (`ProvisioningIT`, reproduit avant correction) ;
- planification : le chargement initial du dernier calcul MRP n'écrase plus un calcul lancé entre-temps ;
- E2E rejouables sur une base réutilisée : détection de doublon d'article sur le libellé d'un article existant,
  lot de reprise unique par exécution (pièce de rechange), navigation RH vers sa vue d'ensemble, reconnexion
  Keycloak une fois si le formulaire est soumis avant d'être prêt. Campagne complète : 35/35 verte.

**Tests (verts en local, 06/12/2026)** : `BiIT` (tableaux et droits, historique/gel/empreinte, alertes, paramétrage à
quatre yeux, exports et confidentialité, flux et performance sur 10 ans d'historique), `BiProvidersIT` (tous les KPI,
axes, filtres et détails de tous les modules sur les schémas réels), `ModularityTest` ; E2E `phase10-bi` (D08,
SCE-036 à SCE-039, paramétrage à quatre yeux).

**Points ouverts** : tableaux de bord composables par l'utilisateur (la composition est aujourd'hui paramétrée en
base) ; graphiques avancés (le flux Power BI couvre les analyses ad hoc).

## Phase 11 — détail

**Critères d'acceptation** — voir `docs/plans/phase-11.md` : contrôles bloquants (fiche interface validée par un tiers,
correction de message rejouée par un autre utilisateur, abandon et correction motivés, client API à expiration bornée
activé par un tiers, rôles d'administration interdits aux clients API, clé révoquée refusée, proposition IA décidée une
seule fois et analyse obligatoire d'une anomalie) avec test nominal et test de violation ; SCE-042 vert.

**Livré**
- Module `integration` (schéma 67) : fiches interfaces de l'Annexe B (SoD `INT_INTERFACE_CHANGE`) ; entrant
  `POST /api/v1/integration/inbound/{code}` idempotent (`Idempotency-Key`) traité par le SPI plateforme
  `InboundHandler` — chaque import générique est une interface `import:<objet>` ; sortant par capture des événements
  de domaine, livraison HTTP signée HMAC-SHA256 avec tentatives à délai croissant puis message mort ; journal des
  messages et de chaque tentative / correction / rejeu ; console de rejeu (unitaire et groupé, correction motivée
  rejouée par un autre utilisateur — SoD `INT_PAYLOAD_FIX` —, abandon motivé) ; incidents (échec, message mort,
  bloqué, interface silencieuse) notifiés au rôle responsable et résolus automatiquement ; supervision (santé par
  interface et par client API, contrôle planifié et à la demande) ; KPI DSI `INT_ERROR_RATE` / `INT_MESSAGES`.
- Clients API : clé affichée une fois (empreinte SHA-256 seule stockée), un rôle technique, société, expiration
  bornée, quota par minute (429), activation par un tiers (SoD `INT_API_CLIENT`), rotation, révocation motivée,
  journal des appels ; authentification `X-Api-Key` par le SPI plateforme `ApiKeyResolver`.
- Plateforme : exports d'administration CSV journalisés (utilisateurs, affectations, permissions, SoD, paramètres,
  règles de contrôle, traitements) dans la console technique ; V17 droits intégration, V18 droits assistant IA.
- Service IA `ai/` (Python 3.12 FastAPI, conteneur interne non root) : prévision de Holt (saisonnalité, intervalle
  95 %), anomalies (score robuste médiane / MAD), lecture des champs d'une facture PDF ; module Java `ai` (schéma 68) :
  propositions acceptées ou rejetées par un utilisateur habilité, prévision acceptée → demande de changement
  d'objectif du KPI validée à quatre yeux par la BI (API `BiKpis`), service indisponible jamais bloquant (ADR 0019).
- Frontend : `integration` (supervision, interfaces, messages et console de rejeu, incidents, clients API),
  `ai` (assistant, propositions avec graphique historique / prévision / intervalle), exports dans la console.
- CI : job `ai` (pytest) ; `docker compose` lance le conteneur `ai` (`ERP_AI_URL`).

**Correction révélée par l'E2E** : l'objectif courant d'un KPI paramétré sans cible (`NULL`) provoquait une erreur
500 de la prévision (`findFirst` sur une valeur nulle) — corrigé dans `BiKpisService.target`, cas ajouté à `AiIT`
(rouge avant correction).

**Tests (verts en local, 07/12/2026)** : `IntegrationIT` (fiches et SoD, SCE-042 entrant idempotent / correction /
rejeu / abandon, sortant avec signature, tentatives, message mort et rejeu, supervision et KPI, clients API avec clé,
quota et révocation), `AiIT` (prévision acceptée en demande BI, anomalie et droits, extraction et service
indisponible), `AdminExportsIT`, tests Python du service IA (7) ; E2E `phase11-integration` (SCE-042 de bout en bout
avec un client API réel, exports d'administration, assistant IA avec le vrai service) ; campagne E2E complète 38/38 verte. Matrice : 547 lignes PASS (exigences : 499 PASS, 26 PARTIAL,
48 NOT_COVERED, 0 FAIL) — les MUST restantes sont l'objet de la phase 12.

**Points ouverts** : interfaces fichier / SMTP réelles (dépôt SFTP, boîte mail) à brancher sur le même journal par
un `InboundHandler` dédié ; OCR des factures scannées (le service lit la couche texte des PDF).

## Phase 12 — détail

**Critères d'acceptation** — voir `docs/plans/phase-12.md` : toutes les exigences MUST à PASS
(`python3 scripts/traceability.py --check-must`), contrôles bloquants avec test nominal et test de violation (MFA exigé,
accès daté validé par un tiers, droit expiré, sauvegarde non chiffrée ou RPO dépassé, exercice PRA hors cible,
rétrogradation de version, données de démonstration en PROD, export de réversibilité à quatre yeux, réévaluation et
valorisation non rapprochée, correction de péremption, analyse des ventes non rapprochée), `helm lint`, tests de
charge, campagne E2E complète.

**Livré**
- Sécurité : MFA TOTP par rôle sensible (flux Keycloak « conditional OTP » + contrôle `amr`/`acr` côté API, règle
  `SEC_MFA_REQUIRED`), demandes d'accès datées validées par un tiers et expiration planifiée (SCE-040), historique des
  connexions et des refus MFA, en-têtes HTTP (CSP générée au démarrage du serveur web, HSTS, Permissions-Policy,
  COOP), profil `/me` limité aux rôles métier ; concordance royaume / catalogue des rôles MFA testée.
- Exploitation : sauvegardes chiffrées déclarées par un client API `BACKUP_AGENT` et vérifiées (RPO), exercices PRA
  (RTO / RPO, chaîne d'audit restaurée) validés par un tiers, journal des déploiements et des migrations (rétrogradation
  refusée), environnements DEV / RECETTE / PROD (seed refusé en PROD), export de réversibilité complet à quatre yeux avec
  manifeste d'empreintes ; scripts et image `deploy/backup/` ; chart Helm `deploy/helm/dd-erp` (sondes, HPA, PDB,
  NetworkPolicy, CronJob de sauvegarde, aucun secret) ; images en utilisateurs non root numériques.
- Compléments fonctionnels (MUST restantes) : contrats prestataires et arrêts planifiés de maintenance, traçabilité
  finance, contrôles d'adresse, analyses des ventes rapprochées des comptes 70 et historique client, contrôles de lot à
  la création, CUMP historisé, réévaluation à quatre yeux comptabilisée, valorisations datées rapprochées, corrections
  et événements de péremption, tableaux de bord paramétrables (maintenance), historique de supervision des interfaces ;
  écran « Réévaluations » (stocks).
- Performance : test k6 des parcours clés à seuils p95 paramétrés, jeton renouvelé, jeu de volumétrie, CI
  hebdomadaire ; index trigrammes des recherches d'articles et de tiers (`V4__search_indexes`) ; rapport
  `docs/performance.md`.
- Documentation : index `docs/README.md`, guides d'exploitation `docs/ops/`, index des guides utilisateur,
  `CHANGELOG.md`, ADR 0020 ; en-têtes, relecture, historique, liens et statut des ADR contrôlés par
  `DocumentationTest`.

**Corrections révélées par la campagne** : le gestionnaire de paie était soumis au MFA par l'API mais pas par le
royaume Keycloak (aucune page ne se chargeait) — rôle ajouté à `MFA_ROLES`, test `MfaRealmConsistencyIT` (rouge avant
correction) ; le marqueur technique `MFA_REQUIRED` apparaissait comme un rôle du profil — filtré par `/me`
(`PlatformWebIT`) ; l'aide de connexion E2E attend la fenêtre TOTP suivante quand Keycloak refuse un code déjà utilisé.

**Tests (verts en local, 07/12/2026)** : backend complet (31 modules, Checkstyle et SpotBugs sans anomalie) dont
`SecurityOperationsIT`, `KeycloakSsoIT`, `EnvironmentGuardTest`, `PlatformWebIT`, `FinanceTraceabilityIT`,
`MaintenanceIT`, `SalesAnalysisIT`, `ValuationExpiryIT`, `IntegrationIT`, `MaintenanceDashboardIT`,
`DocumentationTest`, `MfaRealmConsistencyIT` ; frontend (lint, tests, build) ; campagne E2E complète 41/41 ; k6 50
utilisateurs virtuels 6 min : 53 985 requêtes, 0 erreur, p95 listes 304 ms / recherche 131 ms / KPI 692 ms ;
`helm lint --strict`. Matrice : exigences 557 PASS, 4 PARTIAL, 12 NOT_COVERED, 0 FAIL — **MUST 401/401 PASS**.

**Points ouverts** : 16 exigences SHOULD / COULD non couvertes ou partielles (FIN-012, QUA-100, BI-138/140/141/143,
EXT-0020, 0024, 0040, 0096, 0120, 0180, 0363, 0375, 0407, 0427) ; image de sauvegarde construite en CI seulement (le
dépôt Alpine n'est pas joignable depuis le bac à sable) ; mesures de charge à refaire depuis un poste distinct en
recette.
