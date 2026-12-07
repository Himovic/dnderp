---
title: T02 — Environnements DEV, TEST et PROD
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T02 — Environnements DEV, TEST et PROD

D&D ERP est livré sous forme d'**images de conteneurs identiques** pour tous les environnements : seule la
configuration (variables d'environnement, secrets, paramètres en base) change. Ce chapitre décrit les trois
environnements, leurs différences, la configuration complète et la promotion du paramétrage de l'un à l'autre.

## 1. Les trois environnements

| | DEV (développement / démonstration) | TEST (recette, préproduction) | PROD (production) |
|---|---|---|---|
| Valeur de `ERP_ENVIRONMENT` | `DEV` | `RECETTE` | `PROD` |
| Bandeau de l'interface | « DEV » (badge `env-badge` sous le logo du menu) | « RECETTE » | aucun bandeau |
| Déploiement | `docker compose` sur un poste ou une VM ([T03 §2](T03-deploiement.md#2-déploiement-dev-avec-docker-compose)) | chart Helm `deploy/helm/dd-erp` ([T03 §4](T03-deploiement.md#4-déploiement-test-et-prod-avec-helm)) | chart Helm |
| Base de données | conteneur PostgreSQL local (volume `pgdata`) | PostgreSQL 16 dédié ou managé, TLS | PostgreSQL 16 dédié ou managé, TLS, haute disponibilité, archivage WAL |
| Keycloak | conteneur `start-dev`, royaume importé avec les **utilisateurs de démonstration** | Keycloak d'entreprise, royaume `--production` (sans utilisateurs) + utilisateurs de recette ou fédération AD/LDAP | Keycloak d'entreprise, royaume `--production`, fédération AD/LDAP, MFA |
| Données de démonstration (`seed/`) | chargées (`ERP_SEED_LOCATIONS=classpath:seed`) | facultatives (jeu de recette ou reprise) | **interdites** : le démarrage est refusé (`OPS_SEED_FORBIDDEN_IN_PROD`) |
| OTP réutilisable dans sa fenêtre de 30 s | oui (connexions E2E parallèles) | non | non |
| Stockage des pièces jointes | disque du conteneur (`filesystem`) ou MinIO | S3 (MinIO, Ceph…) | S3 avec chiffrement côté serveur |
| HTTPS | non (http://localhost) | oui (ingress TLS) | oui (ingress TLS, HSTS 1 an) |
| Sauvegarde | manuelle | tâche planifiée du chart | tâche planifiée du chart + copie hors site + PRA annuel |
| Tests | unitaires, intégration, E2E | campagne E2E complète, tests de charge k6 | contrôle du journal des déploiements |

Une recette se fait **sur la même image** que celle qui ira en production : on ne reconstruit pas entre TEST et PROD,
on promeut l'étiquette d'image (voir [T03 §5](T03-deploiement.md#5-mise-à-jour-et-retour-arrière)).

## 2. Garde-fous propres à la production

| Garde-fou | Mécanisme | Code |
|---|---|---|
| Pas de données de démonstration | `PersistenceConfig.checkSeedAllowed` refuse le démarrage si `erp.seed.locations` est renseigné et `erp.environment=PROD` | `OPS_SEED_FORBIDDEN_IN_PROD` |
| Pas d'utilisateurs de démonstration | `python3 scripts/generate_keycloak_realm.py --production` génère un royaume sans utilisateur, OTP non réutilisable | — |
| Pas de retour à une version antérieure | le journal des déploiements refuse une version plus ancienne que la dernière démarrée | `OPS_DEPLOY_DOWNGRADE` |
| Volume de charge interdit | `perf/volume-seed.sql` refuse de s'exécuter sur une base qui a connu un déploiement `PROD` | — |
| MFA obligatoire pour les rôles sensibles | Keycloak (flux conditionnel) **et** contrôle de l'API sur `amr`/`acr` | `MFA_REQUIRED`, règle `SEC_MFA_REQUIRED` |
| Aucun secret dans les images ni dans le chart | secrets Kubernetes créés avant l'installation, référencés par nom | — |

## 3. Référence de configuration du backend

Toutes les propriétés se règlent par variable d'environnement (liaison souple de Spring Boot :
`erp.storage.s3.access-key` ↔ `ERP_STORAGE_S3_ACCESSKEY`). Les valeurs par défaut conviennent au poste de
développement.

### 3.1 Connexion et sécurité

| Variable | Propriété | Défaut | Rôle |
|---|---|---|---|
| `DB_URL` | `spring.datasource.url` | `jdbc:postgresql://localhost:5432/dd_erp` | URL JDBC (en production `?sslmode=require`) |
| `DB_USERNAME`, `DB_PASSWORD` | `spring.datasource.*` | `dd_erp` / `dd_erp` | **secret** en TEST/PROD |
| `DB_POOL_SIZE` | `spring.datasource.hikari.maximum-pool-size` | 30 | taille du pool par instance (Helm : 20) |
| `OIDC_ISSUER` | `erp.security.issuer` | `http://localhost:8180/realms/dd-erp` | émetteur **public** (tel que vu par les navigateurs) ; doit égaler la claim `iss` |
| `OIDC_JWK_SET_URI` | `erp.security.jwk-set-uri` | `…/protocol/openid-connect/certs` | clés de signature, atteintes par le réseau interne |
| `OIDC_AUDIENCE` | `erp.security.audience` | `dd-erp-api` | audience exigée dans le jeton |
| `CORS_ALLOWED_ORIGINS` | `erp.security.cors-allowed-origins` | `http://localhost:4200,http://localhost:8081` | origines du frontend autorisées |
| `ERP_TRANSPORT_SIGNINGKEY` | `erp.transport.signing-key` | `change-me-transport-key` | clé HMAC des packages de configuration ; **secret**, identique dans tous les environnements qui échangent des packages |

### 3.2 Environnement et exploitation

| Variable | Propriété | Défaut | Rôle |
|---|---|---|---|
| `ERP_ENVIRONMENT` | `erp.environment` | `DEV` | `DEV`, `RECETTE` ou `PROD` |
| `ERP_BUILD_COMMIT` | `erp.build.commit` | — | commit enregistré dans le journal des déploiements |
| `ERP_SEED_LOCATIONS` | `erp.seed.locations` | — | données de démonstration (`classpath:seed`) ; vide en PROD |
| `ERP_AI_URL` | `erp.ai.url` | `http://localhost:8000` | service IA interne ; indisponible = assistant désactivé |
| `SERVER_PORT` | `server.port` | 8080 | port HTTP |
| `TRACING_SAMPLING` | `management.tracing.sampling.probability` | 0.1 | échantillonnage des traces (effectif si un exportateur de traces est ajouté) |
| `SPRING_PROFILES_ACTIVE=json-logs` | — | — | journaux JSON (profil `application-json-logs.yml`) pour un collecteur de logs |
| `JAVA_TOOL_OPTIONS` | — | — | options JVM (Helm : `-XX:MaxRAMPercentage=75`) |

### 3.3 Stockage des documents

| Variable | Défaut | Rôle |
|---|---|---|
| `ERP_STORAGE_TYPE` | `filesystem` | `filesystem` ou `s3` |
| `ERP_STORAGE_ROOT` | `${java.io.tmpdir}/dd-erp-storage` | dossier si `filesystem` (à monter sur un volume persistant) |
| `ERP_STORAGE_S3_ENDPOINT` | `http://localhost:9000` | point d'accès S3 / MinIO |
| `ERP_STORAGE_S3_BUCKET` | `dd-erp-documents` | compartiment (créé au premier usage s'il n'existe pas) |
| `ERP_STORAGE_S3_ACCESSKEY`, `ERP_STORAGE_S3_SECRETKEY` | — | **secrets** d'accès |
| `ERP_STORAGE_S3_SSE` | `false` | chiffrement côté serveur des objets |

> En DEV, la pile `docker compose` laisse le stockage `filesystem` dans le conteneur : les pièces jointes
> disparaissent si le conteneur backend est recréé. Pour une démonstration durable, renseigner les variables S3
> vers le service `minio` de la pile.

### 3.4 Messagerie

| Variable | Défaut | Rôle |
|---|---|---|
| `ERP_MAIL_ENABLED` | `false` | envoi des notifications par e-mail (sinon notification dans l'application uniquement) |
| `ERP_MAIL_FROM` | `erp@dd-erp.local` | expéditeur |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | — | serveur SMTP (secret pour le mot de passe) |

### 3.5 Tâches planifiées

Toutes les tâches sont protégées par ShedLock (une seule instance les exécute quand l'API tourne sur plusieurs pods)
et tracées dans **Administration → Console** (exécutions, durée, résultat ; relance manuelle possible). Les
expressions sont au format cron Spring (secondes en premier).

| Propriété | Défaut | Tâche |
|---|---|---|
| `erp.audit.verification-cron` | `0 30 2 * * *` | recalcul de la chaîne de hachage du journal d'audit |
| `erp.bi.snapshot-cron` | `0 40 2 * * *` | instantanés mensuels des indicateurs (mois courant, et mois précédent les 5 premiers jours) |
| `erp.finance.recurring-cron` | `0 0 3 * * *` | génération des écritures récurrentes (abonnements) |
| `erp.maintenance.preventive-cron` | `0 15 5 * * *` | génération des OT préventifs calendaires |
| `erp.inventory.expiry-cron` | `0 0 6 * * *` | alertes et blocages de péremption |
| `erp.inventory.expiry-events-cron` | `0 15 6 * * *` | événements de péremption (une fois par lot et par date) |
| `erp.hr.authorization-check-cron` | `0 0 6 * * MON` | expiration des habilitations et compétences |
| `erp.maintenance.contract-check-cron` | `0 10 6 * * *` | échéances des contrats de maintenance |
| `erp.purchasing.alerts-cron` | `0 30 6 * * *` | alertes achats (retards de livraison, BC non soldés) |
| `erp.sales.dunning-cron` | `0 30 7 * * *` | relances clients par niveau |
| `erp.security.access-expiry-cron` | `0 5 0 * * *` | expiration des accès temporaires |
| `erp.operations.backup-check-cron` | `0 15 * * * *` | contrôle du RPO des sauvegardes |
| `erp.coldchain.offline-check-cron` | `0 */10 * * * *` | capteurs de température muets |
| `erp.quality.haccp-check-cron` | `0 */15 * * * *` | retards de surveillance HACCP |
| `erp.helpdesk.sla-check-interval` | `PT10M` | dépassement des SLA des tickets d'assistance |
| `erp.workflow.escalation-interval` | `PT15M` | escalade des tâches de validation en retard |
| `erp.integration.monitor-interval-ms` | 60000 | détection des incidents d'interface |
| `erp.integration.delivery-interval-ms` / `-initial-delay-ms` | 10000 / 30000 | livraison des messages sortants |
| `erp.integration.delivery-enabled` | `true` | désactiver la livraison sortante (ex. environnement cloné) |

> Sur une copie de production restaurée en recette, désactiver la livraison sortante
> (`ERP_INTEGRATION_DELIVERYENABLED=false`) et l'envoi d'e-mails pour ne pas solliciter les partenaires réels.

## 4. Référence de configuration du frontend

Le conteneur nginx génère au démarrage `/config.json` et les en-têtes de sécurité
(`frontend/deploy/40-render-config.sh`) :

| Variable | Exemple | Rôle |
|---|---|---|
| `API_URL` | `https://api.erp.example.dz` | URL publique de l'API (ajoutée à `connect-src` de la CSP) |
| `OIDC_ISSUER` | `https://sso.example.dz/realms/dd-erp` | émetteur Keycloak (ajouté à `connect-src` et `form-action`) |
| `OIDC_CLIENT_ID` | `dd-erp-web` | client public OIDC |
| `ERP_ENVIRONMENT` | `PROD` | bandeau d'environnement |
| `HSTS_MAX_AGE` | `31536000` | durée HSTS (0 pour désactiver en HTTP) |

## 5. Paramétrage métier par environnement

Les paramètres métier (seuils, comptes, numérotations, règles de contrôle, rôles, circuits) sont **en base** et
propres à chaque environnement. Ils sont créés au premier démarrage avec leurs valeurs par défaut
([annexe A5](../annexes/A5-parametres.md), [annexe A4](../annexes/A4-regles-de-controle.md)) et ne sont jamais
écrasés par une mise à jour.

### Promotion du paramétrage : le transport de configuration

Le paramétrage mis au point en DEV puis validé en TEST se promeut en PROD par un **package de transport** signé
(`TransportService`) :

```mermaid
flowchart LR
  D[DEV<br/>GET /platform/transport/export] -->|package JSON signé HMAC| T[TEST<br/>POST /platform/transport/diff<br/>puis /import]
  T -->|même package, après recette| P[PROD<br/>diff puis import]
```

1. **Exporter** (`GET /api/v1/platform/transport/export`) : JSON versionné `dd-erp-config/1` contenant paramètres,
   règles de contrôle, rôles et leurs permissions, règles SoD et circuits de validation globaux, avec empreinte
   SHA-256 et signature HMAC (`ERP_TRANSPORT_SIGNINGKEY`).
2. **Comparer** (`POST /api/v1/platform/transport/diff`) : vérifie la signature et liste les différences avec
   l'environnement cible sans rien appliquer.
3. **Importer** (`POST /api/v1/platform/transport/import`) : applique les objets avec les permissions de
   l'importateur ; chaque import est tracé (`platform.transport_log` : sens, version, environnement source,
   empreinte, résumé, acteur) et chaque objet modifié passe par l'audit.

Les **données** (articles, tiers, documents) ne se transportent pas : elles se reprennent par les imports CSV/XLSX
([T06 §9](T06-plateforme.md#9-imports-csv--xlsx)) ou les interfaces.

## 6. Ressources recommandées

| Environnement | API | Base | Keycloak | Frontend | IA |
|---|---|---|---|---|---|
| DEV (tout sur un poste) | 4 vCPU, 16 Go de RAM au total pour la pile complète | — | — | — | — |
| TEST | 2 pods × (0,5–2 vCPU, 1–2 Go) | 2 vCPU, 8 Go, 100 Go SSD | 1 vCPU, 2 Go | 2 pods × 64–256 Mo | 1 pod, 0,25–1 vCPU, 0,5–1 Go |
| PROD | 2 à 6 pods (HPA à 70 % CPU) | 4–8 vCPU, 16–32 Go, SSD, réplica | 2 nœuds | 2 pods | 1 pod |

Les mesures de référence (50 utilisateurs simultanés, p95 < 0,7 s) sont dans le [rapport de performance](../../performance.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
