---
title: D09 — Démonstration Sécurité, authentification et gouvernance
version: 1.0
owner: RSSI INALCA
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D09 — Sécurité : SSO Keycloak, MFA, langues, séparation des tâches, gouvernance des données, audit

| | |
|---|---|
| **Objectif** | démontrer l'authentification unique (Keycloak), le second facteur pour les rôles sensibles, le refus d'un mauvais mot de passe, la déconnexion SSO, l'interface trilingue avec RTL, le conflit de séparation des tâches bloquant, la gouvernance d'un article (doublon, validation par le propriétaire, double unité) et la vérification de la chaîne d'audit |
| **Exigences** | D09, EXT-0404, EXT-0409, EXT-0410, EXT-0416, DSI-163, EXT-0136, EXT-0137, EXT-0139, SCE-040, EXT-0414 (partiels pour la partie interface) |
| **Acteurs** | anonyme, `comptable`, `chef-comptable` (rôle MFA), `auditeur`, `direction`, `acheteur`, `secadmin`, `ku-stocks` |
| **Tests automatisés** | `e2e/tests/phase0-sso.spec.ts` (SSO, langues, MFA, déconnexion) et `e2e/tests/phase1-platform.spec.ts` (`[~D09]` SoD, `[~EXT-0136]` article, `[~SCE-040]` audit) ; côté API : `KeycloakSsoIT`, `MfaRealmConsistencyIT`, `PlatformWebIT`, `IamIT`, `AuditChainIT`… ([T11](../technique/T11-qualite-tests.md)) |
| **Références** | [T04 — Keycloak](../technique/T04-authentification-keycloak.md), [T05 — autorisations](../technique/T05-autorisations-securite.md), [F00](../fonctionnel/F00-prise-en-main.md), [F01](../fonctionnel/F01-administration.md), [F02](../fonctionnel/F02-donnees-de-base.md) |

## 1. Connexion unique (EXT-0416)

| # | Acteur | Action | Résultat attendu |
|---|---|---|---|
| 1 | anonyme | ouvre `http://localhost:8081` | redirection vers la page de connexion Keycloak du royaume `dd-erp` |
| 2 | `comptable` | saisit identifiant et mot de passe (`DemoErp2026!`) | retour dans l'ERP ; nom « Amina Comptable », rôle *Comptable* affiché |

| Page de connexion Keycloak | Accueil après connexion |
|---|---|
| ![Connexion](../img/demo/wrong-password-is-refused-01-anonyme-keycloak-connexion.jpg) | ![Accueil](../img/demo/EXT-0416-01-comptable-accueil.jpg) |

## 2. Mot de passe erroné

Saisie de `comptable` avec un mauvais mot de passe : Keycloak refuse (*identifiant ou mot de passe invalide*) ; la
tentative est journalisée et la protection anti-force brute du royaume s'applique après plusieurs échecs
([kc-09](../img/ecrans/kc-09-anti-force-brute.jpg)).

![Mot de passe refusé](../img/demo/wrong-password-is-refused-02-anonyme-mot-de-passe-refuse.jpg)

## 3. Second facteur pour un rôle sensible (EXT-0409, EXT-0410)

| # | Action | Résultat |
|---|---|---|
| 1 | `chef-comptable` (rôle `ACCOUNTANT` marqué `mfa_required`) saisit son mot de passe | Keycloak demande le **code à usage unique** (flux OTP conditionnel) |
| 2 | saisit `000000` | code refusé |
| 3 | saisit le code TOTP courant (secret de démonstration `DemoErpOtpSecret2026`) | connexion ; l'API accepte le jeton car il porte `amr` / `acr` du second facteur (sinon `MFA_REQUIRED`) |

| Code demandé | Code refusé |
|---|---|
| ![OTP](../img/demo/EXT-0409-01-anonyme-code-otp.jpg) | ![OTP refusé](../img/demo/EXT-0409-02-anonyme-code-otp-refuse.jpg) |

Configuration côté Keycloak : flux d'authentification avec la condition « rôle MFA » et politique de mot de passe.

| Flux MFA conditionnel | Politique de mot de passe |
|---|---|
| ![Flux MFA](../img/ecrans/kc-08-flux-mfa-conditionnel.jpg) | ![Politique](../img/ecrans/kc-10-politique-mot-de-passe.jpg) |

## 4. Interface trilingue et RTL (DSI-163)

`auditeur` passe en **arabe** : toute l'interface bascule de droite à gauche (menu *المحاسبة*, rôle *مدقق (قراءة
فقط)*) ; puis en **anglais** (*Accounting*). La langue est envoyée à l'API (`Accept-Language`) : messages
d'erreur traduits.

| Arabe (RTL) | Anglais |
|---|---|
| ![Arabe](../img/demo/DSI-163-01-auditeur-arabe.jpg) | ![Anglais](../img/demo/DSI-163-02-auditeur-anglais.jpg) |

## 5. Déconnexion SSO

`direction` ouvre le menu utilisateur et choisit *Se déconnecter* : la session Keycloak est terminée (retour à la
page de connexion, l'ERP n'est plus accessible sans nouvelle authentification).

![Menu utilisateur](../img/demo/sign-out-ends-the-01-direction-menu-utilisateur.jpg)

## 6. Séparation des tâches bloquante (D09, EXT-0404)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `acheteur` | se connecte | rôle *Acheteur* (`BUYER`) |
| 2 | `secadmin` | *Administration → Utilisateurs → acheteur* : tente d'ajouter le rôle *Magasinier* (`STOREKEEPER`) | conflit **SOD_P2P_2** (commande ↔ réception) en **BLOCK** : l'affectation est désactivée ; un conflit `SOD_P2P_0` en ALERT est seulement signalé |

| Accueil acheteur | Conflit bloquant |
|---|---|
| ![Acheteur](../img/demo/D09-01-acheteur.jpg) | ![Conflit SoD](../img/ecrans/adm-10-conflit-sod-bloquant.jpg) |

Les mêmes règles sont appliquées **à l'exécution** : un utilisateur qui cumulerait deux rôles incompatibles reçoit un
refus 403 `SOD_<règle>` sur la seconde action (voir les refus des démonstrations D01 à D07).

## 7. Gouvernance d'un article (EXT-0136, EXT-0137, EXT-0139)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `acheteur` | crée un article « Faux-filet de bœuf sous vide » (5 kg nominal) | l'ERP signale l'article **similaire** `FF-BOV` (détection de doublon) |
| 2 | `acheteur` | renomme « Faux-filet E2E sous vide », tolérance 10 %, DLC 21 jours ; soumet | **Brouillon** → **En attente de validation** |
| 3 | `ku-stocks` (propriétaire de la donnée) | valide | **Actif** |
| 4 | `ku-stocks` | contrôle de double unité : 10 pièces pour 56 kg, puis 52 kg | 56 kg refusé (*« hors tolérance »*), 52 kg accepté |

![Article soumis à validation](../img/demo/EXT-0136-01-acheteur.jpg)

## 8. Journal d'audit chaîné (SCE-040, EXT-0414)

`secadmin` ouvre *Administration → Audit*, filtre sur l'entité `Item` : chaque création, modification et
validation apparaît avec l'avant / après, l'utilisateur et l'horodatage ; *Vérifier la chaîne* recalcule les
empreintes SHA-256 chaînées et affiche ✓ (toute altération d'une ligne casserait la chaîne).

![Audit](../img/ecrans/adm-05-audit.jpg)

## 9. Console Keycloak (administration)

| Royaume | Rôles | Utilisateurs |
|---|---|---|
| ![Royaume](../img/ecrans/kc-01-royaume.jpg) | ![Rôles](../img/ecrans/kc-02-roles.jpg) | ![Utilisateurs](../img/ecrans/kc-03-utilisateurs.jpg) |

| Clients | Sessions | Événements |
|---|---|---|
| ![Clients](../img/ecrans/kc-05-clients.jpg) | ![Sessions](../img/ecrans/kc-06-sessions.jpg) | ![Événements](../img/ecrans/kc-07-evenements.jpg) |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
