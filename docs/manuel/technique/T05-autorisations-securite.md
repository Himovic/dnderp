---
title: T05 — Autorisations, séparation des tâches, contrôle interne et sécurité
version: 1.0
owner: RSSI
author: D&D Data&Development
reviewer: RSSI INALCA
reviewed: 2026-12-07
---
# T05 — Autorisations, séparation des tâches, contrôle interne et sécurité

## 1. Modèle d'autorisation (RBAC avec périmètres)

```mermaid
erDiagram
  USER_ACCOUNT ||--o{ ROLE_ASSIGNMENT : "détient"
  APP_ROLE ||--o{ ROLE_ASSIGNMENT : "est affecté"
  APP_ROLE ||--o{ ROLE_PERMISSION : "porte des motifs"
  PERMISSION }o..o{ ROLE_PERMISSION : "couverte par motif"
  ROLE_ASSIGNMENT }o--o| SOD_OVERRIDE : "dérogation éventuelle"
  USER_ACCOUNT { string username string manager_username date valid_from date valid_to bool active }
  ROLE_ASSIGNMENT { enum scope_type string scope_value date valid_from date valid_to bool revoked }
  APP_ROLE { string code bool mfa_required bool system_role }
  ROLE_PERMISSION { string pattern }
```

- **Permission** concrète : `module:ressource:action`, action ∈ `read`, `create`, `update`, `validate`, `admin`
  (ex. `purchasing:order:validate`). Chaque module publie son catalogue (`PermissionCatalog`) ; 978 permissions
  ([annexe A2](../annexes/A2-permissions.md)).
- **Rôle** : ensemble de **motifs** dont chaque segment peut valoir `*` (`purchasing:*:read`, `*:*:read`). Nombre de
  rôles et de motifs illimité ; les rôles livrés sont `system_role` (modifiables, non supprimables).
- **Affectation** : utilisateur × rôle × **périmètre** × **période** :

| Type de périmètre (`scope_type`) | Valeur | Effet |
|---|---|---|
| `GLOBAL` | — | toutes les sociétés |
| `COMPANY` | identifiant de société | la société seulement |
| `SITE` | code site | un site (usine, magasin) |
| `WAREHOUSE` | code entrepôt | un entrepôt |
| `COST_CENTER` | code centre de coût | un centre de coût |
| `SALES_TEAM` | code équipe | une équipe commerciale |

- **Droits effectifs** = union des motifs des affectations **valides** (compte actif et dans ses dates, affectation non
  révoquée et dans ses dates). Ils sont calculés une fois par requête HTTP et mis en cache, invalidés à chaque
  modification. L'interface les lit par `GET /api/v1/platform/me/permissions` pour afficher menus et boutons ;
  l'API, elle, **contrôle toujours** (`AccessControl.require`) : masquer un bouton n'est jamais une sécurité.
- Les **validations par circuit** reposent sur le rôle de l'étape du circuit, pas sur une permission `validate`
  globale (ADR 0008) : la Direction n'a que `*:*:read` et ses étapes de circuits.
- Les comptes **externes** (portails) n'ont aucune permission interne : leur tiers est résolu côté serveur à partir
  d'un lien de compte explicite et chaque appel est filtré (ADR 0011, 0013).

![Administration des rôles et de leurs motifs](../img/ecrans/adm-03-roles.jpg)

![Fiche utilisateur : affectations datées par périmètre](../img/ecrans/adm-02-utilisateur-detail.jpg)

## 2. Séparation des tâches (SoD)

Deux niveaux, tous deux **bloquants** ([annexe A3](../annexes/A3-separation-des-taches.md)) :

### 2.1 Incompatibilités d'affectation (37 règles `platform.sod_rule`)

Une règle associe deux motifs A et B (ex. `SOD_P2P_6` : saisir les RIB ↔ signer les virements). Un utilisateur est
en conflit si un de ses motifs **recouvre** A et un autre (ou le même) recouvre B ; deux motifs se recouvrent si,
segment par segment, l'un vaut `*` ou ils sont égaux. Les conflits sont évalués sur **toutes** les affectations
valides, quel que soit le périmètre.

| Sévérité | Effet à l'affectation |
|---|---|
| `BLOCK` | refusée, sauf **dérogation** motivée et datée approuvée par un **autre** administrateur sécurité (consommée à l'affectation) |
| `ALERT` | acceptée, l'administrateur sécurité est notifié |

Avant d'affecter, l'écran simule les conflits (`GET /users/{u}/assignments/simulate`). Un test de non-régression
garantit qu'**aucun rôle livré n'est à lui seul en conflit bloquant**.

![Matrice SoD et dérogations](../img/ecrans/adm-04-sod.jpg)

### 2.2 Règles d'exécution (70 règles `platform.sod_execution_rule`)

Sur un document donné, la personne qui prépare ne valide pas : `SegregationOfDuties.assertDistinct("REGLE",
preparateur, valideur)` refuse l'opération avec le code de la règle. Exemples : `P2P_REQUISITION_APPROVAL`,
`TRS_PAYMENT_DOUBLE_SIGNATURE` (deux signataires distincts), `Q2R_RELEASE_DOUBLE_VALIDATION`, `PAY_VALIDATION`,
`INT_PAYLOAD_FIX`, `OPS_DR_VALIDATION`. Désactiver une règle d'exécution exige un motif et est audité.

### 2.3 Revue périodique des droits

**Administration → SoD → Revues** : une campagne de revue liste chaque affectation ; le valideur la confirme ou la
révoque ; la campagne est clôturée avec un procès-verbal. Les accès **temporaires** passent par une demande datée
(`POST /platform/access-requests`, durée ≤ `security.access.max-days`) validée par un autre utilisateur
(`IAM_ACCESS_REQUEST`) ; l'expiration est un traitement quotidien tracé.

## 3. Contrôle interne (PCI) : règles de contrôle

Les 81 règles de `platform.control_rule` ([annexe A4](../annexes/A4-regles-de-controle.md)) matérialisent le plan de
contrôle interne de chaque processus :

| Mode | Comportement |
|---|---|
| `BLOCK` | l'opération est refusée : réponse 422 avec le code de la règle (ex. `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED`) et un message traduit |
| `WARN` | l'opération passe, un avertissement est journalisé et renvoyé |
| `OFF` | contrôle inactif (désactivation auditée) |

- Le **seuil** éventuel est comparé par `ControlRules.enforce(code, société, valeur)` (valeur ≥ seuil) ou
  `enforceMax`. Exemples : `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED` (1 %), `OPS_BACKUP_RPO` (26 h),
  `PRD_UNDECLARED_LOSS` (2 %), `QUA_NC_SCRAP_EXECUTIVE` (5 000 000 DA).
- Chaque société peut surcharger mode et seuil (`POST /control-rules/{code}/company-override`) ; les valeurs par
  défaut sont créées au démarrage et jamais écrasées.
- Les invariants non paramétrables (ex. un BC doit être adossé à une DA approuvée, une écriture validée ne se
  modifie pas) sont codés et testés, sans règle désactivable.

Chaque règle a un **test nominal** et un **test de violation refusée** (règle 3 du projet), tracés dans la
[matrice](../../traceability.md).

## 4. Journal d'audit chaîné

- Toute modification d'état appelle `AuditTrail.record(...)` : horodatage, acteur, adresse IP, société, module,
  type et identifiant d'objet, action, **état avant / après**, différence, motif.
- Chaque entrée porte le hachage de la précédente (`prev_hash`) et le sien (`hash`, calculé en base par
  `platform.audit_hash`) ; un verrou consultatif sérialise les ajouts. Un déclencheur interdit `UPDATE`, `DELETE` et
  `TRUNCATE` sur `platform.audit_log`.
- La chaîne est recalculée chaque nuit (`erp.audit.verification-cron`) et à la demande
  (**Administration → Audit → Vérifier**, `POST /platform/audit/verify`) ; le résultat est historisé
  (`audit_verification`). Toute altération est détectée.
- Recherche multicritère et **export contrôlé** (lui-même audité).

![Journal d'audit et vérification de la chaîne](../img/ecrans/adm-05-audit.jpg)

## 5. Immuabilité des documents

- Écritures comptables validées, factures, avoirs, mouvements de stock, bulletins validés : jamais modifiés ; on les
  corrige par **contre-passation** ou **avoir**.
- Le grand livre de stock (`inventory.movement`) est protégé par des règles PostgreSQL interdisant `UPDATE`/`DELETE`.
- Numérotation **sans trou** (`NumberingService.next` dans la transaction du document) : un numéro consommé appartient
  à un document existant.

## 6. Protections applicatives

| Menace | Protection |
|---|---|
| Vol de session | jetons courts (5 min), sans cookie applicatif ; SSO 30 min d'inactivité |
| Usurpation d'un rôle sensible | MFA Keycloak + contrôle `amr`/`acr` par l'API (`MFA_REQUIRED`) |
| Force brute | verrouillage progressif Keycloak, politique de mot de passe |
| Injection SQL | requêtes paramétrées (JdbcTemplate / JPA), aucun SQL concaténé avec une saisie |
| XSS | Angular échappe les données ; CSP stricte `script-src 'self'` sans script en ligne |
| Clickjacking | `frame-ancestors 'none'`, `X-Frame-Options: DENY` |
| CSRF | API sans état à jeton porteur (pas de cookie d'authentification) |
| CORS | origines autorisées explicitement (`CORS_ALLOWED_ORIGINS`) |
| Fuite d'informations | erreurs RFC 9457 sans trace technique (`include-stacktrace: never`), pas d'en-tête `Server` |
| Fraude au RIB | RIB payable seulement s'il est actif et confirmé par contre-appel ; changement récent signalé (`TRS_RIB_RECENT_CHANGE`) ; RIB identique à celui signé (`TRS_RIB_CHANGED_SINCE_SIGNATURE`) |
| Abus d'API | clés hachées, expiration, quota (429), journal des appels |
| Fichiers malveillants | taille maximale 100 Mo, stockage hors racine web, empreinte SHA-256 |
| Dépendances vulnérables | Trivy en CI (HIGH/CRITICAL bloquants), OWASP Dependency-Check (`mvn -Psecurity verify`) |

### En-têtes HTTP

| En-tête | Frontend (nginx) | API |
|---|---|---|
| `Content-Security-Policy` | `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self' <API> <IdP>; frame-src 'none'; frame-ancestors 'none'; form-action 'self' <IdP>; base-uri 'self'; object-src 'none'; worker-src 'self'; manifest-src 'self'` (généré au démarrage) | `default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'; form-action 'self'` |
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains` (`HSTS_MAX_AGE`) | `max-age=31536000 ; includeSubDomains`, sur HTTPS uniquement |
| `X-Content-Type-Options` | `nosniff` | `nosniff` |
| `X-Frame-Options` | `DENY` | `DENY` |
| `Referrer-Policy` | `no-referrer` | `no-referrer` |
| `Permissions-Policy` | `camera=(self), geolocation=(), microphone=()` (caméra pour le scan mobile) | `camera=(), geolocation=(), microphone=()` |
| `Cross-Origin-Opener-Policy` | `same-origin` | `same-origin` |
| `Cross-Origin-Resource-Policy` | `same-origin` | — |
| `Cache-Control` | `no-store` sur `config.json`, `no-cache` sur `index.html` et `ngsw.json`, un an `immutable` sur les fichiers versionnés | `no-store` |

Le test E2E « security headers » vérifie que l'application entière fonctionne sous sa CSP **sans aucune violation**.

## 7. Chiffrement et secrets

- En transit : TLS à l'ingress (HSTS), `sslmode=require` vers PostgreSQL en recette / production.
- Au repos : sauvegardes chiffrées AES-256 (`OPS_BACKUP_ENCRYPTED`), chiffrement côté serveur des pièces jointes
  (`ERP_STORAGE_S3_SSE`), chiffrement des volumes par l'infrastructure.
- Secrets : uniquement en variables d'environnement issues de secrets Kubernetes ; jamais dans le code, le chart ni
  la base (une interface sortante stocke le **nom** de la variable qui contient son secret, `secret_env`). Les seuls
  secrets présents dans le dépôt sont **publics et réservés à la démonstration** (`DemoErp2026!`,
  `DemoErpOtpSecret2026`, mots de passe de la pile DEV) ; Trivy et la revue de code les surveillent.

## 8. Écrans de sécurité

![Administration → Sécurité : connexions et refus MFA](../img/ecrans/adm-06-securite.jpg)

| Écran | Contenu |
|---|---|
| **Administration → Utilisateurs** | comptes, validité, manager, langue, dernière connexion ; affectations ; désactivation (révoque tout) |
| **Administration → Rôles** | rôles, motifs, MFA requis |
| **Administration → SoD** | incompatibilités, règles d'exécution, dérogations, campagnes de revue |
| **Administration → Audit** | journal filtrable, vérification de la chaîne, export |
| **Administration → Sécurité** | connexions (méthode, second facteur), refus MFA, demandes d'accès temporaires |
| **Administration → Console** | exports d'administration CSV journalisés (utilisateurs, affectations, permissions, SoD, paramètres, règles), tâches planifiées |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
