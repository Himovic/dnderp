# D&D ERP

ERP web intégré de **D&D | Data&Development**, édition agroalimentaire — premier déploiement :
INALCA Algérie. Monolithe modulaire Java 21 / Spring Boot / Spring Modulith, Angular, PostgreSQL,
Keycloak, RabbitMQ, Redis, MinIO. Interface en français, arabe (RTL) et anglais.

## Démarrage rapide
```bash
docker compose up -d --build --wait
```
- Application : http://localhost:8081 (utilisateurs de démo : `admin`, `comptable`, `acheteur`,
  `magasinier`, `resp-qualite`, `direction`, `auditeur`… — mot de passe `DemoErp2026!`, démo uniquement)
- API : http://localhost:8080 — OpenAPI : http://localhost:8080/swagger-ui.html
- Keycloak : http://localhost:8180 (console d'administration `admin` / `admin` en développement)

## Documentation
- Règles et commandes du projet : [CLAUDE.md](CLAUDE.md)
- Avancement : [PROGRESS.md](PROGRESS.md) — plans de phase : `docs/plans/`
- Architecture : [docs/architecture.md](docs/architecture.md) — décisions : `docs/adr/`
- Exigences : `docs/requirements/` — traçabilité : [docs/traceability.md](docs/traceability.md)
