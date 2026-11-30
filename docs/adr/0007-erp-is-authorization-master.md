# ADR 0007 — L'ERP est maître des autorisations ; provisionnement JIT depuis le SSO

- Statut : accepté (phase 1) — complète l'ADR 0003

## Décision
- Les affectations rôle × périmètre × période sont stockées dans `platform.role_assignment`. Elles seules
  ouvrent des droits ; les rôles présents dans le jeton Keycloak ne servent qu'au **premier login**.
- Premier login d'un utilisateur : création du compte ERP puis import des rôles du jeton existant dans
  l'ERP, **chacun soumis au contrôle SoD**. Un rôle en conflit bloquant n'est pas importé et la sécurité
  est notifiée (`assignIfAllowed`, sans marquer la transaction en échec).
- Les droits effectifs tiennent compte de la validité du compte (début/fin, actif) et de chaque
  affectation ; ils sont mis en cache par requête HTTP et par utilisateur, invalidés à chaque
  modification d'affectation ou de compte.
- La désactivation d'un compte révoque toutes ses affectations (seule la fonction sécurité / DSI le
  peut : `platform:user:admin`), conformément au contrôle H2R PCI5.

## Conséquences
Les dérogations SoD, la revue des droits et l'audit portent sur des données ERP, indépendamment de
l'annuaire. Un changement de rôle dans Keycloak après le premier login n'a pas d'effet : il passe par
l'écran d'affectation de l'ERP (traçabilité et SoD garanties).
