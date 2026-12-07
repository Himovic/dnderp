# Phase 12 — Durcissement sécurité, performance, continuité, environnements, réversibilité, documentation

Exigences : EXT-0406 à EXT-0411 (SSO, MFA), EXT-0421 à EXT-0426 (sauvegarde, PRA), EXT-0427 à EXT-0435
(environnements, versioning), EXT-0439 à EXT-0444 (réversibilité, documentation), DSI-162, DSI-168, SCE-040, D09 ;
§9 du cahier des charges (cybersécurité, continuité, administration, performance). Porte de sortie :
`python3 scripts/traceability.py --check-must` — **toutes les exigences MUST à PASS**.

## 1. Sécurité (SSO, MFA, revue des droits)
- MFA TOTP obligatoire par rôle sensible (administrateurs, sécurité, trésorerie, DAF, paie) : politique paramétrée
  (`security.mfa.required-roles`), flux Keycloak « conditional OTP » généré par `generate_keycloak_realm.py`, contrôle
  côté API de la claim `amr`/`acr` pour ces rôles (refus `MFA_REQUIRED`), journal des enrôlements / réinitialisations.
- SSO : durée de session et d'inactivité paramétrées, déconnexion globale, journal des connexions (événements Keycloak
  importés dans l'audit), verrouillage après échecs (déjà au realm) testé.
- SCE-040 complet : création d'un compte, rôle à durée limitée, validation tracée, expiration automatique, revue
  périodique des droits (campagne de recertification avec décision motivée).
- En-têtes (CSP stricte côté nginx, HSTS, Referrer-Policy, Permissions-Policy) testés ; chiffrement au repos
  documenté (PostgreSQL / MinIO) ; aucun secret dans le code (scan dans la CI).

## 2. Performance
- Jeu de volumétrie (années d'écritures, lots, mouvements) généré par script ; tests de charge k6 sur les parcours
  clés (saisie de commande, liste paginée, recherche globale, KPI) avec seuils paramétrés (p95) ; index vérifiés
  (`EXPLAIN` sur les listes) ; rapport dans `docs/performance.md`.

## 3. Continuité (sauvegarde, PRA)
- Scripts `deploy/backup/` : sauvegarde PostgreSQL (dump par schéma + WAL), MinIO (miroir), configuration Keycloak ;
  chiffrement, rétention et RPO paramétrés ; vérification d'intégrité (empreintes) ; journal des sauvegardes
  consultable dans la console (EXT-0423).
- Test de restauration automatisé (restauration dans une base vide, vérification de la chaîne d'audit et des
  empreintes BI) ; procédure PRA (`docs/operations/pra.md`) avec RTO / RPO cibles, plan de continuité, procédure de
  reprise ; exercice tracé.

## 4. Environnements et versions
- Profils DEV / TEST / PROD (bandeau d'environnement, seed interdit en PROD, paramètres par environnement) ; transport
  des paramètres entre environnements (déjà en phase 1) contrôlé et tracé ; version applicative exposée
  (`/actuator/info`, pied de page), journal des déploiements et des migrations par module.
- Chart Helm `deploy/helm/dd-erp` (backend, frontend, ai, ingress, secrets externes, sondes, HPA) validé par
  `helm lint` / `helm template` en CI.

## 5. Réversibilité et documentation
- Export complet des données d'une société (CSV / JSON par objet, schéma documenté, empreintes) et réimport de contrôle
  — droit dédié, export journalisé (EXT-0439 à 0441).
- Documentation : architecture, exploitation, sécurité, API (OpenAPI publié), guides utilisateur par domaine FR/EN/AR
  ou FR, matrice de traçabilité ; versionnée avec le code, contrôle de présence en CI (EXT-0442 à 0444, DSI-168).

## 6. Couverture des MUST restantes
- Rattacher par des tests explicites les exigences fonctionnelles déjà livrées mais non étiquetées (plans de contrôle
  qualité, contrats prestataires et arrêts de maintenance, historique / traçabilité des objets finance et stock, adresse,
  lot, audit finance, clôture SCE-007) ; compléter les fonctions manquantes le cas échéant.

## Tests
Tests nominal + violation pour chaque contrôle (MFA exigé, droit expiré, export de réversibilité réservé, seed refusé en
PROD…), test de restauration, `helm lint`, k6 en CI hebdomadaire, campagne E2E complète, `--check-must` vert.
