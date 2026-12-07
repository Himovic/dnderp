---
title: T04 — Authentification, Keycloak et MFA
version: 1.0
owner: RSSI
author: D&D Data&Development
reviewer: RSSI INALCA
reviewed: 2026-12-07
---
# T04 — Authentification, Keycloak et MFA

L'identité est **déléguée à Keycloak** (OIDC) ; les **autorisations** (rôles × périmètres × dates, séparation des
tâches) sont **gérées par l'ERP** (ADR 0003, 0007). Ce chapitre décrit le royaume `dd-erp`, les flux de connexion,
le second facteur, le contrôle des jetons par l'API, et les tâches d'administration courantes dans la console Keycloak.

## 1. Rôles respectifs de Keycloak et de l'ERP

| Fonction | Keycloak | ERP |
|---|---|---|
| Identifiant, mot de passe, politique, verrouillage | ✔ | — |
| Second facteur (OTP) et flux conditionnel | ✔ | contrôle `amr` / `acr` du jeton |
| SSO, sessions, déconnexion | ✔ | — |
| Fédération AD / LDAP / SAML | ✔ | — |
| Rôles (catalogue) | rôles de royaume = **amorçage** au premier login | **maître** : `platform.app_role` |
| Affectation rôle × périmètre × période | — | ✔ (`platform.role_assignment`) |
| Séparation des tâches, dérogations, revues de droits | — | ✔ |
| Journal des connexions | événements Keycloak (1 an) | `platform.login_event` (sessions, refus MFA) |

**Premier login** (provisionnement « juste à temps ») : l'API crée le compte ERP à partir du jeton (identifiant,
nom, e-mail, langue) puis importe les rôles de royaume du jeton, **chacun soumis au contrôle SoD** ; un rôle en
conflit bloquant n'est pas importé et l'administrateur sécurité est notifié. Ensuite, un changement de rôle dans
Keycloak est **sans effet** : il se fait dans **Administration → Utilisateurs** (traçabilité et SoD garanties).

## 2. Le royaume `dd-erp`

Le royaume est **généré** par `scripts/generate_keycloak_realm.py` (jamais édité à la main) :

```bash
python3 scripts/generate_keycloak_realm.py                                  # DEV : deploy/keycloak/dd-erp-realm.json (avec démo)
python3 scripts/generate_keycloak_realm.py /tmp/realm-prod.json --production  # PROD : sans utilisateurs, OTP non réutilisable
```

![Console Keycloak : royaume dd-erp](../img/ecrans/kc-01-royaume.jpg)

### 2.1 Réglages du royaume

| Réglage | Valeur | Raison |
|---|---|---|
| Langues | `fr` (défaut), `ar`, `en` ; l'attribut utilisateur `locale` est transmis dans le jeton | page de connexion et application dans la langue de l'utilisateur |
| Inscription libre | désactivée | comptes créés par l'administration ou la fédération |
| Mot de passe oublié | activé (lien par e-mail) | |
| Politique de mot de passe | `length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername and passwordHistory(5)` | 12 caractères, 4 classes, pas l'identifiant, pas les 5 derniers |
| Protection force brute | 5 échecs → attente croissante de 60 s, max 15 min ; remise à zéro après 12 h ; pas de verrouillage permanent | |
| Durée du jeton d'accès | 300 s (renouvelé silencieusement par l'application) | |
| Session SSO | 30 min d'inactivité, 10 h maximum | |
| OTP | TOTP, HmacSHA1, 6 chiffres, 30 s ; applications FreeOTP, Google Authenticator, Microsoft Authenticator | |
| Réutilisation d'un code OTP dans sa fenêtre | autorisée en DEV seulement (connexions E2E parallèles), refusée en `--production` | |
| Événements | connexion, échec, déconnexion, échange de code, changement de mot de passe et d'OTP, verrouillage temporaire ; conservés 1 an ; événements d'administration détaillés | piste d'audit des accès |
| `sslRequired` | `external` | HTTPS obligatoire hors réseau local |

![Politique de mot de passe](../img/ecrans/kc-10-politique-mot-de-passe.jpg)

![Détection de force brute](../img/ecrans/kc-09-anti-force-brute.jpg)

### 2.2 Clients

| Client | Type | Usage |
|---|---|---|
| `dd-erp-web` | public, *standard flow* (code d'autorisation) + **PKCE S256** ; ni implicite, ni *password grant*, ni compte de service | application web ; mappeurs : audience `dd-erp-api`, `amr`, `locale` |
| `dd-erp-api` | *bearer-only* | représente l'API : c'est l'**audience** exigée dans les jetons |

Les URI de redirection et origines livrées sont celles du poste de développement (`http://localhost:4200/*`,
`http://localhost:8081/*`) : les remplacer par l'URL publique en recette et en production.

![Clients du royaume](../img/ecrans/kc-05-clients.jpg)

### 2.3 Rôles de royaume

Le royaume contient les 32 rôles du catalogue ERP (libellés FR/AR/EN en attributs) et le rôle technique
`MFA_REQUIRED`. Les rôles sensibles en sont des **composites** : les détenir implique `MFA_REQUIRED`, que teste le
flux de connexion. La liste complète est en [annexe A1](../annexes/A1-roles.md).

![Rôles du royaume](../img/ecrans/kc-02-roles.jpg)

## 3. Flux de connexion (navigateur)

```mermaid
sequenceDiagram
  participant N as Navigateur (Angular)
  participant K as Keycloak
  participant A as API ERP
  N->>K: /auth?client_id=dd-erp-web&code_challenge=…(S256)
  K->>N: page de connexion (identifiant / mot de passe)
  N->>K: identifiant + mot de passe
  alt l'utilisateur détient MFA_REQUIRED
    K->>N: page « code à usage unique »
    N->>K: code TOTP
  end
  K->>N: redirection avec code d'autorisation
  N->>K: échange code + code_verifier → jetons (accès, rafraîchissement, id)
  N->>A: GET /api/v1/platform/me (Authorization: Bearer …)
  A->>A: signature (JWKs), iss, aud=dd-erp-api, expiration, amr si rôle MFA
  A->>N: profil, rôles ERP, permissions effectives
```

Les flux d'authentification du royaume sont personnalisés :

| Flux | Étapes |
|---|---|
| `dd-erp browser` (flux navigateur) | cookie SSO **ou** sous-flux `dd-erp browser forms` |
| `dd-erp browser forms` | formulaire identifiant / mot de passe (référence `amr` = `pwd`) → sous-flux conditionnel `dd-erp browser mfa` |
| `dd-erp browser mfa` | condition « l'utilisateur a le rôle `MFA_REQUIRED` » → formulaire OTP (référence `amr` = `otp`) |
| `dd-erp direct grant` | réservé aux clients de test : validation identifiant, mot de passe, puis OTP conditionnel (paramètre `totp`) |

![Flux d'authentification](../img/ecrans/kc-04-flux-authentification.jpg)

![Flux navigateur avec OTP conditionnel](../img/ecrans/kc-08-flux-mfa-conditionnel.jpg)

## 4. Contrôle du jeton par l'API

L'API est un *resource server* **sans état** (aucune session serveur) :

1. **Signature** vérifiée avec les clés publiques du royaume (`OIDC_JWK_SET_URI`, réseau interne).
2. **Émetteur** (`iss`) égal à l'URL **publique** du royaume (`OIDC_ISSUER`).
3. **Audience** `dd-erp-api` obligatoire (`OIDC_AUDIENCE`).
4. **Rôles techniques** Keycloak ignorés (`offline_access`, `uma_authorization`, `default-roles-*`).
5. **Second facteur** : si l'utilisateur détient un rôle marqué `mfa_required` dans l'ERP, le jeton doit prouver un
   second facteur — claim `amr` contenant une des méthodes du paramètre `security.mfa.methods`
   (`otp,hwk,swk,mfa,sms`) ou claim `acr` dans `security.mfa.acr-values` (`mfa`). Sinon : **403 `MFA_REQUIRED`**,
   règle `SEC_MFA_REQUIRED` (BLOCK), refus journalisé (`MFA_REFUSED`). Les clés d'API (`X-Api-Key`) ne sont pas
   concernées.
6. **Journal des connexions** : la première requête de chaque session est enregistrée (`platform.login_event` :
   utilisateur, session, client, adresse IP, navigateur, claims `amr` / `acr`, second facteur oui / non) et consultable dans
   **Administration → Sécurité**.

La cohérence entre les rôles MFA de Keycloak (`MFA_ROLES` du script) et ceux de l'ERP (`app_role.mfa_required`) est
vérifiée par le test `MfaRealmConsistencyIT` : un écart ferait échouer la construction.

## 5. MFA : second facteur OTP

Rôles soumis au MFA : `ERP_ADMIN`, `SECURITY_ADMIN`, `KEY_USER_FINANCE`, `MANAGEMENT_CONTROLLER`, `ACCOUNTANT`,
`HR_MANAGER`, `EXECUTIVE`, `TREASURER`, `PAYROLL_OFFICER`.

![Saisie du code à usage unique après le mot de passe](../img/ecrans/auth-02-keycloak-otp.jpg)

**Enrôlement d'un utilisateur réel** : un utilisateur d'un rôle MFA qui n'a pas encore d'OTP se voit demander, à la
connexion, de scanner un QR code avec son application d'authentification (action requise *Configure OTP* ; on peut
aussi l'imposer à l'avance dans *Users* → utilisateur → *Required user actions*). En cas de perte du téléphone : console Keycloak → *Users* → utilisateur →
*Credentials* → supprimer l'OTP → l'utilisateur se réenrôle à la connexion suivante (événement `REMOVE_TOTP` tracé).

**Comptes de démonstration** : les utilisateurs de démonstration des rôles MFA partagent le secret public
`DemoErpOtpSecret2026` (TOTP SHA-1, 6 chiffres, 30 s). Pour obtenir le code courant :

```bash
node -e "const c=require('crypto');const k=Buffer.from('DemoErpOtpSecret2026');const b=Buffer.alloc(8);b.writeBigUInt64BE(BigInt(Math.floor(Date.now()/30000)));const h=c.createHmac('sha1',k).update(b).digest();const o=h[19]&15;console.log(String((h.readUInt32BE(o)&0x7fffffff)%1e6).padStart(6,'0'))"
```

(ou enregistrer la clé en base32 `IRSW232FOJYE65DQKNSWG4TFOQZDAMRW` dans une application d'authentification).

## 6. Administration courante dans Keycloak

| Besoin | Où | Remarque |
|---|---|---|
| Créer un utilisateur local | *Users* → *Add user* → onglet *Credentials* (mot de passe temporaire) | lui attribuer un rôle de royaume pour l'amorçage, puis gérer ses droits dans l'ERP |
| Fédérer l'annuaire | *User federation* → *Add LDAP provider* (AD : `sAMAccountName`, `objectGUID`) | les comptes sont créés dans l'ERP au premier login |
| SAML / IdP externe | *Identity providers* | |
| Débloquer un compte verrouillé | *Users* → utilisateur → *Brute force: unlock* | |
| Forcer la réinitialisation d'OTP | *Users* → *Credentials* → supprimer `otp` | |
| Fermer les sessions d'un utilisateur | *Sessions* ou *Users* → *Sessions* → *Sign out* | l'ERP désactive en plus le compte (**Administration → Utilisateurs**) |
| Consulter les connexions | *Events* → *User events* | aussi **Administration → Sécurité** côté ERP |
| Régénérer le royaume | modifier `ROLES` / `MFA_ROLES` / `EXTRA_USERS` du script, relancer, réimporter | garder `MFA_ROLES` = `app_role.mfa_required` |

![Utilisateurs du royaume](../img/ecrans/kc-03-utilisateurs.jpg)

![Sessions actives](../img/ecrans/kc-06-sessions.jpg)

![Événements de connexion](../img/ecrans/kc-07-evenements.jpg)

> **Désactivation d'un collaborateur** : désactiver le compte dans l'ERP (révoque toutes ses affectations, réservé à
> la sécurité — `platform:user:admin`) **et** dans Keycloak / l'annuaire (plus de connexion possible).

## 7. Clés d'API (systèmes tiers)

Les systèmes externes n'utilisent pas Keycloak : ils s'authentifient avec l'en-tête `X-Api-Key` d'un **client API**
créé dans **Intégration → Clients API** (ADR 0019) :

- clé `dderp_` + 32 octets aléatoires, **affichée une seule fois**, seule son empreinte SHA-256 est stockée ;
- un seul rôle technique (jamais `ERP_ADMIN` ni `SECURITY_ADMIN` : paramètre `integration.api.forbidden-roles`),
  société optionnelle, expiration obligatoire (≤ `integration.api.max-validity-days`, 365 j), quota par minute
  (`integration.api.default-rate-limit`, 600 ; au-delà 429) ;
- activation par un autre administrateur que le créateur (SoD `INT_API_CLIENT`), rotation et révocation motivée ;
- chaque appel est journalisé (méthode, chemin, statut, durée).

## 8. Déconnexion

Le menu utilisateur → *Se déconnecter* termine la session SSO Keycloak (`end_session_endpoint`) et revient à la page de
connexion. À l'expiration de la session SSO (30 min d'inactivité), l'application redemande l'authentification.

![Menu utilisateur](../img/demo/sign-out-ends-the-01-direction-menu-utilisateur.jpg)

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
