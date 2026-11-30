# ADR 0006 — Images de conteneurs et proxy TLS d'entreprise

- Statut : accepté (phase 0)

## Décisions
- Images applicatives multi-étapes, utilisateur non root, healthcheck ; configuration Angular
  injectée au démarrage (`/config.json`) pour qu'une même image serve DEV/TEST/PROD.
- MinIO ne publie plus d'images officielles sur Docker Hub : l'image par défaut est
  `pgsty/minio` (build communautaire maintenu), remplaçable via `MINIO_IMAGE` (registre interne).
- Les builds acceptent un secret optionnel `extra_ca` (PEM) pour les réseaux derrière un proxy TLS
  (`EXTRA_CA_FILE=… docker compose build`) et un miroir Maven (`MAVEN_MIRROR_URL`). Rien n'est
  ajouté à l'image finale.
