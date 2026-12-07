---
title: T03 — Construction et déploiement
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T03 — Construction et déploiement

Ce chapitre explique pas à pas comment construire les images, démarrer la pile complète sur un poste (DEV), installer
la recette et la production sur Kubernetes (Helm), puis mettre à jour, revenir en arrière et vérifier un déploiement.
La configuration détaillée est au chapitre [T02](T02-environnements.md).

## 1. Prérequis

| Outil | Version | Usage |
|---|---|---|
| Docker Engine + Compose v2 | 24+ | images et pile DEV |
| JDK | 21 | construction du backend hors conteneur |
| Maven | 3.9 | idem |
| Node.js | 22 | frontend, tests E2E (Playwright) |
| Python | 3.12 | service IA, scripts (`scripts/*.py`) |
| Helm | 3.16+ | recette et production |
| Kubernetes | 1.28+ avec contrôleur d'ingress (nginx) et cert-manager ou certificat fourni | recette et production |
| PostgreSQL | 16 (extension `pg_trgm` disponible) | base |
| Keycloak | 26.x | identité |
| k6 | 0.5x+ | tests de charge (facultatif) |

## 2. Déploiement DEV avec docker compose

### 2.1 Démarrage

Depuis la racine du dépôt (le fichier `compose.yaml` inclut `deploy/docker-compose.yml` avec les valeurs de
`deploy/.env.example`) :

```bash
docker compose up -d --build --wait
```

Derrière un proxy TLS d'entreprise, fournir le certificat racine et un miroir Maven au moment de la construction :

```bash
MAVEN_MIRROR_URL=https://maven-central.storage-download.googleapis.com/maven2 EXTRA_CA_FILE=/chemin/ca.pem docker compose build
```

Ordre de démarrage (contrôlé par les `healthcheck` et `depends_on`) : `postgres` (crée aussi la base `keycloak` par
`deploy/postgres/init`) → `rabbitmq`, `redis`, `minio` → `keycloak` (import du royaume `deploy/keycloak/dd-erp-realm.json`)
→ `backend` (migrations Flyway de chaque module, chargement des données de démonstration `seed/`) → `ai`, `frontend`.

| URL | Service | Identifiants |
|---|---|---|
| http://localhost:8081 | application web | comptes de démonstration, mot de passe `DemoErp2026!` ([annexe A1](../annexes/A1-roles.md)) |
| http://localhost:8080/swagger-ui.html | documentation interactive de l'API | jeton (bouton *Authorize*) |
| http://localhost:8080/actuator/health | santé de l'API | — |
| http://localhost:8180/admin | console d'administration Keycloak | `admin` / `admin` (DEV uniquement) |
| http://localhost:9001 | console MinIO | `dd_erp` / `dd_erp_minio_secret` (DEV) |

Les utilisateurs des rôles soumis au MFA (`admin`, `secadmin`, `ku-finance`, `daf`, `cdg`, `comptable`,
`chef-comptable`, `manager-rh`, `direction`, `tresorier`, `gest-paie`) saisissent en plus un code à 6 chiffres
calculé avec le secret de démonstration `DemoErpOtpSecret2026` (à enregistrer dans une application d'authentification
en saisie manuelle, TOTP SHA-1, 30 s) — voir [T04 §5](T04-authentification-keycloak.md#5-mfa--second-facteur-otp).

![Page de connexion Keycloak du royaume dd-erp](../img/ecrans/auth-01-keycloak-connexion.jpg)

### 2.2 Opérations courantes

```bash
docker compose ps                                   # état et santé des conteneurs
docker compose logs -f backend                      # journaux de l'API
docker compose restart backend                      # redémarrage de l'API seule
docker compose down                                 # arrêt (données conservées)
docker compose down -v                              # arrêt et suppression des volumes : base vide, royaume réimporté
```

> Le royaume Keycloak n'est importé que sur une base Keycloak vide : après une modification de
> `deploy/keycloak/dd-erp-realm.json` (par `python3 scripts/generate_keycloak_realm.py`), repartir de
> `docker compose down -v`.

### 2.3 Développement sans conteneur applicatif

```bash
docker compose up -d postgres keycloak             # dépendances seules
cd backend && mvn -B -Dquick -DskipTests install && java -jar app/target/*.jar
cd frontend && npm ci && npx ng serve              # http://localhost:4200 (API :8080, Keycloak :8180)
cd ai && pip install -r requirements.txt && uvicorn app.main:app --port 8000
```

## 3. Images de conteneurs

| Image | Fichier | Construction | Exécution |
|---|---|---|---|
| `dd-erp/backend` | `backend/Dockerfile` | multi-étapes : `maven:3.9-eclipse-temurin-21` construit tous les modules, puis `eclipse-temurin:21-jre-alpine` | utilisateur 10001, port 8080, `HEALTHCHECK` sur `/actuator/health` |
| `dd-erp/frontend` | `frontend/Dockerfile` | `node` construit l'application (`ng build --configuration production`), puis `nginx:1.27-alpine` | utilisateur 101, port 8080, rendu de `config.json` et des en-têtes au démarrage |
| `dd-erp/ai` | `ai/Dockerfile` | `python:3.12-slim`, dépendances `requirements.txt` | utilisateur 10001, port 8000 interne |
| `dd-erp/backup` | `deploy/backup/Dockerfile` | `postgres:16-alpine` + bash, curl, openssl | utilisateur 10001, scripts `/opt/dd-erp/backup.sh` et `restore.sh` |

Règles communes : utilisateurs **numériques non root** (exigé par `runAsNonRoot`), système de fichiers racine en
lecture seule en Kubernetes, aucun secret dans l'image, certificat de proxy éventuel passé comme secret de build
(`extra_ca`) et jamais copié dans l'image finale (ADR 0006). Les images sont analysées par Trivy en CI (vulnérabilités
HIGH/CRITICAL bloquantes, voir [T11](T11-qualite-tests.md)).

Pour publier dans un registre :

```bash
VERSION=0.13.0 REG=registry.example.dz/dd-erp
for i in backend frontend ai; do docker tag dd-erp/$i:dev $REG/$i:$VERSION && docker push $REG/$i:$VERSION; done
docker build -t $REG/backup:$VERSION deploy/backup && docker push $REG/backup:$VERSION
```

## 4. Déploiement TEST et PROD avec Helm

Le chart `deploy/helm/dd-erp` (version 0.13.0) déploie l'API, l'application web, le service IA, l'ingress TLS, la
tâche de sauvegarde, les budgets de perturbation et les politiques réseau. Il **ne contient aucun secret** et ne
déploie ni PostgreSQL ni Keycloak (services d'entreprise existants).

### 4.1 Ressources créées

| Objet | Nom | Détail |
|---|---|---|
| Deployment + Service + HPA | `<release>-backend` | 2 à 6 réplicas (70 % CPU), sondes `startup`/`liveness`/`readiness` Actuator, annotations Prometheus |
| Deployment + Service | `<release>-frontend` | 2 réplicas nginx |
| Deployment + Service | `<release>-ai` | 1 réplica, joignable seulement par le backend (`NetworkPolicy`) |
| Ingress | `<release>` | deux hôtes (`urls.web`, `urls.api`), certificat `ingress.tlsSecret` |
| CronJob + PVC | `<release>-backup` | `15 1 * * *`, volume `backup.storage` (200 Gi par défaut) |
| PodDisruptionBudget | backend, frontend | `minAvailable: 1` |
| NetworkPolicy | backend, ai, frontend | entrées limitées à l'ingress et aux composants du chart |

### 4.2 Étape 1 — préparer PostgreSQL et Keycloak

```sql
-- PostgreSQL 16 : base et rôle applicatif (les schémas sont créés par les migrations de l'application)
CREATE ROLE dd_erp LOGIN PASSWORD '<secret>';
CREATE DATABASE dd_erp OWNER dd_erp;
\c dd_erp
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;   -- recherche ; la migration masterdata V2 la crée si le rôle en a le droit
-- Rôle de sauvegarde capable de lire dd_erp et keycloak
CREATE ROLE dd_erp_backup LOGIN PASSWORD '<secret>' IN ROLE pg_read_all_data;
```

```bash
# Royaume de production : sans utilisateurs de démonstration, OTP non réutilisable
python3 scripts/generate_keycloak_realm.py /tmp/dd-erp-realm-prod.json --production
```

Importer ce royaume dans Keycloak (console → *Create realm* → *Browse*, ou `kc.sh import`), puis adapter dans le
client `dd-erp-web` les *Valid redirect URIs* et *Web origins* à l'URL publique (`https://erp.example.dz/*`), et
configurer la fédération d'annuaire (AD/LDAP) — détails en [T04](T04-authentification-keycloak.md).

### 4.3 Étape 2 — créer les secrets

```bash
NS=dd-erp
kubectl create namespace $NS
kubectl -n $NS create secret generic dd-erp-db          --from-literal=username=dd_erp --from-literal=password='<secret>'
kubectl -n $NS create secret generic dd-erp-transport   --from-literal=signing-key="$(openssl rand -hex 32)"
kubectl -n $NS create secret generic dd-erp-storage     --from-literal=access-key='<cle>' --from-literal=secret-key='<secret>'
kubectl -n $NS create secret generic dd-erp-backup-db   --from-literal=username=dd_erp_backup --from-literal=password='<secret>'
kubectl -n $NS create secret generic dd-erp-backup      --from-file=passphrase=/secure/backup-passphrase --from-literal=api-key='<cle BACKUP_AGENT>'
kubectl -n $NS create secret tls dd-erp-tls --cert=erp.crt --key=erp.key
```

> La clé `api-key` de la sauvegarde est celle d'un client API de rôle `BACKUP_AGENT` créé dans l'ERP
> (**Intégration → Clients API**, activé par un second administrateur) : on peut installer d'abord avec
> `backup.enabled=false`, créer le client, puis activer la sauvegarde. La même clé `signing-key` de transport doit être
> créée dans chaque environnement qui échange des packages de configuration.

### 4.4 Étape 3 — fichier de valeurs par environnement

```yaml
# values-recette.yaml
global:
  environment: RECETTE
image:
  registry: registry.example.dz/dd-erp
urls:
  web: https://erp-recette.example.dz
  api: https://api.erp-recette.example.dz
  oidcIssuer: https://sso.example.dz/realms/dd-erp-recette
  oidcJwkSetUri: http://keycloak.sso.svc.cluster.local:8080/realms/dd-erp-recette/protocol/openid-connect/certs
database:
  url: jdbc:postgresql://pg-recette.db.svc.cluster.local:5432/dd_erp?sslmode=require
storage:
  endpoint: https://s3.example.dz
  bucket: dd-erp-recette-documents
backend:
  replicas: 1
  autoscaling: { enabled: false }
  extraEnv:
    - { name: ERP_INTEGRATION_DELIVERYENABLED, value: "false" }   # pas d'envoi aux partenaires depuis la recette
```

```yaml
# values-prod.yaml
global:
  environment: PROD
image:
  registry: registry.example.dz/dd-erp
urls:
  web: https://erp.example.dz
  api: https://api.erp.example.dz
  oidcIssuer: https://sso.example.dz/realms/dd-erp
  oidcJwkSetUri: http://keycloak.sso.svc.cluster.local:8080/realms/dd-erp/protocol/openid-connect/certs
database:
  url: jdbc:postgresql://pg-prod.db.svc.cluster.local:5432/dd_erp?sslmode=require
  poolSize: 20
backup:
  storage: { storageClass: replicated-remote, size: 500Gi }
```

### 4.5 Étape 4 — installer

```bash
helm lint --strict deploy/helm/dd-erp -f values-prod.yaml
helm template dd-erp deploy/helm/dd-erp -f values-prod.yaml | less          # revue des manifestes
helm upgrade --install dd-erp deploy/helm/dd-erp -n dd-erp -f values-prod.yaml --set backend.tag=0.13.0 \
  --set frontend.tag=0.13.0 --set ai.tag=0.13.0 --set backup.tag=0.13.0 --wait --timeout 15m
```

Au premier démarrage, l'API crée les 31 schémas, applique toutes les migrations, crée les rôles, permissions,
paramètres et règles par défaut, puis enregistre le déploiement (version, commit, environnement, niveau de migration
de chaque schéma).

### 4.6 Étape 5 — vérifier

| Vérification | Commande / écran | Attendu |
|---|---|---|
| Pods prêts | `kubectl -n dd-erp get pods` | tous `Running`, `READY 1/1` |
| Santé API | `curl https://api.erp.example.dz/actuator/health` | `{"status":"UP"}` |
| Version et environnement | `curl https://api.erp.example.dz/api/v1/platform/public/info` | version, `PROD`, langues |
| En-têtes de sécurité | `curl -I https://erp.example.dz` | `Content-Security-Policy`, `Strict-Transport-Security`, `X-Frame-Options: DENY`… |
| Connexion | ouvrir `https://erp.example.dz` | redirection Keycloak, OTP pour un rôle sensible |
| Journal des déploiements | **Administration → Exploitation** | une ligne pour ce démarrage, migrations à jour |
| Chaîne d'audit | **Administration → Audit → Vérifier** | chaîne intègre |
| Sauvegarde | lendemain : **Administration → Exploitation** | dernière sauvegarde réussie, chiffrée, RPO vert |

![Écran Exploitation : déploiements, sauvegardes, PRA](../img/ecrans/adm-07-exploitation.jpg)

## 5. Mise à jour et retour arrière

1. **Sauvegarde vérifiée** de la production (ou contrôle que celle de la nuit est `VERIFIED`).
2. Déploiement de la nouvelle version **en recette**, campagne E2E (`cd e2e && npx playwright test --trace off`
   contre l'URL de recette avec `E2E_BASE_URL`) et validation métier.
3. Transport du paramétrage si nécessaire ([T02 §5](T02-environnements.md#5-paramétrage-métier-par-environnement)).
4. `helm upgrade` de la production avec les **mêmes étiquettes d'image** que la recette.
5. Contrôle du journal des déploiements et de la chaîne d'audit.

Les migrations Flyway ne sont **jamais modifiées** après livraison ; Hibernate fonctionne en mode `validate` (un écart
entre code et schéma empêche le démarrage au lieu de corrompre des données).

**Retour arrière** : démarrer une version plus ancienne que la dernière démarrée est refusé
(`OPS_DEPLOY_DOWNGRADE`), car son code ne connaîtrait pas le schéma migré. Le retour arrière se fait donc par
**restauration de la sauvegarde** prise avant la mise à jour, puis redéploiement de l'ancienne version
(procédure dans [Sauvegarde et restauration](../../ops/backup-restore.md)). `helm rollback` n'est utilisable que pour
une modification de configuration sans changement de version.

## 6. Désinstallation

```bash
helm uninstall dd-erp -n dd-erp          # les secrets et le PVC de sauvegarde sont conservés
```

La base, Keycloak et le stockage S3 sont externes au chart et ne sont pas supprimés. Avant une désinstallation
définitive, produire l'**export de réversibilité** ([T10 §6](T10-exploitation.md#6-réversibilité)).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
