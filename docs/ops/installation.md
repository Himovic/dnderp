---
title: Installation et configuration
version: 1.1
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# Installation et configuration

## Composants
| Composant | Image / binaire | Rôle |
|---|---|---|
| `backend` | `dd-erp/backend` (Java 21, Spring Boot 3.5) | API REST `/api/v1/**`, OpenAPI `/v3/api-docs` |
| `frontend` | `dd-erp/frontend` (Angular, nginx) | application web et PWA, `config.json` rendu depuis l'environnement |
| `ai` | `dd-erp/ai` (Python 3.12) | assistant (propositions uniquement), réseau interne |
| `postgres` | PostgreSQL 16 | un schéma par module, migrations Flyway par module |
| `keycloak` | Keycloak 26.4 | SSO OIDC, MFA (OTP) des rôles sensibles |
| `rabbitmq`, `redis`, `minio` | | messagerie, cache, stockage objet des documents |

## Environnements
Trois environnements : `DEV`, `RECETTE` (préproduction), `PROD`, fixés par la propriété `erp.environment`
(variable `ERP_ENVIRONMENT`). En `PROD`, le chargement des données de démonstration est refusé au démarrage
(`OPS_SEED_FORBIDDEN_IN_PROD`) et le royaume Keycloak se génère sans utilisateurs de démonstration
(`scripts/generate_keycloak_realm.py --production`).

- Poste de développement : `docker compose up -d --build --wait` depuis la racine (voir `deploy/docker-compose.yml`).
- Recette et production : chart Helm `deploy/helm/dd-erp` (`helm upgrade --install dd-erp deploy/helm/dd-erp -f
  values-<env>.yaml`), une release par environnement, base PostgreSQL managée ou dédiée, Keycloak existant.
  Le chart déploie l'API (sondes `liveness` / `readiness`, HPA, PDB), l'application web, le service IA (réseau
  interne, `NetworkPolicy`), l'ingress TLS et la tâche planifiée de sauvegarde. Il ne contient aucun secret : créer
  avant l'installation les secrets `dd-erp-db` (`username`, `password`), `dd-erp-backup-db` (`username`, `password`),
  `dd-erp-backup` (`passphrase`, `api-key` d'un client API du rôle `BACKUP_AGENT`), `dd-erp-storage` (`access-key`,
  `secret-key` du stockage objet de la GED), `dd-erp-transport` (`signing-key` des paquets de transport de paramétrage)
  et le certificat `dd-erp-tls`.
  Images : `backend/Dockerfile`, `frontend/Dockerfile`, `ai/Dockerfile`, `deploy/backup/Dockerfile` (utilisateurs
  non root numériques). `helm lint` / `helm template` sont exécutés par la CI (job `deploy-lint`).

## Variables d'environnement (aucun secret dans le code)
| Variable | Usage |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | connexion PostgreSQL |
| `OIDC_ISSUER`, `OIDC_JWK_SET_URI` | émetteur Keycloak public, JWKs internes ; audience `dd-erp-api` |
| `ERP_ENVIRONMENT` | `DEV`, `RECETTE` ou `PROD` |
| `ERP_BUILD_COMMIT` | commit enregistré dans le journal des déploiements (version : `/actuator/info`) |
| `ERP_AI_URL` | URL interne du service IA (facultatif) |
| `ERP_SEED_LOCATIONS` | données de démonstration (DEV uniquement) |
| secrets d'interfaces | nom de variable référencé par `secret_env` sur la fiche d'interface |

Les paramètres métier (seuils, règles de contrôle, numérotation, comptes) sont administrés par l'API
(`/api/v1/platform/parameters`, `/api/v1/platform/control-rules`, permission `platform:parameter:admin`) ou transportés
d'un environnement à l'autre par un paquet de transport signé ; ils sont historisés, motivés et peuvent être surchargés
par société. Description complète : [manuel, T02](../manuel/technique/T02-environnements.md) et
[annexes A4 / A5](../manuel/annexes/A5-parametres.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (phase 12) |
| 1.1 | 2026-12-07 | D&D Data&Development | Secrets de stockage et de transport ; administration des paramètres par l'API |
