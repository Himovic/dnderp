# ADR 0003 — Keycloak authentifie, l'ERP autorise

- Statut : accepté (phase 0), à compléter en phase 1

## Contexte
Le contrôle SoD doit s'exercer à l'attribution d'un rôle et à l'exécution ; les périmètres
(société, site, entrepôt, centre de coût, équipe) sont des données métier.

## Décision
- Keycloak (OIDC) gère l'identité : SSO (AD/LDAP/SAML par fédération), MFA TOTP, politique de mot de
  passe, verrouillage, sessions expirantes, journal des connexions.
- Le realm livré contient les 23 rôles de l'Annexe G (libellés FR/AR/EN) servant d'amorçage.
- En phase 1, l'ERP devient maître des affectations rôle × permission × périmètre (tables
  `platform`), seules capables d'appliquer la matrice SoD ; les rôles Keycloak restent une source
  d'affectation initiale synchronisée.
- API : resource server sans état ; issuer = URL publique de Keycloak ; clés récupérées via le
  réseau interne (`OIDC_JWK_SET_URI`) ; audience `dd-erp-api` obligatoire ; rôles techniques
  Keycloak ignorés.
- Le client web `dd-erp-web` est public avec PKCE S256 ; aucun client livré n'autorise le
  « password grant ».
