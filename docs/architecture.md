# Architecture — D&D ERP

Vue C4 (niveaux 1 à 3). Les décisions structurantes sont dans `docs/adr/`.

## Niveau 1 — Contexte
```
 Utilisateurs internes (23 rôles Annexe G) ──┐
 Fournisseurs / clients (portails B2B) ───────┤             ┌── Banques (relevés, virements)
 Magasins (caisses PWA hors ligne) ───────────┼──► D&D ERP ─┼── Biotime (pointages), balances, sondes
 Terminaux de scan Android (hors ligne) ──────┤             ├── WMS (futur), MES existant
 Direction / Power BI ────────────────────────┘             └── Groupe Cremonini (reporting), SMTP
```

## Niveau 2 — Conteneurs
| Conteneur | Technologie | Rôle |
| --- | --- | --- |
| Web app | Angular 22 + Material, PWA, nginx | UI FR/AR/EN (RTL), consomme exclusivement l'API |
| API ERP | Java 21, Spring Boot 3.5, Spring Modulith | Monolithe modulaire, un module par domaine, REST OpenAPI |
| Base de données | PostgreSQL 16 | Un schéma par module (+ `dwh` en phase 10) |
| Identité | Keycloak 26 | OIDC/SSO, MFA TOTP, fédération AD/LDAP/SAML |
| Messagerie | RabbitMQ 4 | Événements asynchrones et interfaces (outbox → broker) |
| Cache | Redis 7 | Cache applicatif, verrous distribués, limitation de débit |
| Stockage objet | MinIO (S3) | Pièces jointes, GED, chiffrement côté serveur |
| Service IA | Python 3.12 FastAPI (phase 11) | Prévisions, OCR, anomalies — propose, ne décide jamais |
| App mobile | Capacitor/Android (phase 4) | Scan GS1-128, hors ligne + synchronisation |

## Niveau 3 — Composants de l'API
```
dz.dnd.erp
├── ErpApplication (app)              assemblage, configuration
├── platform  (noyau partagé)          api · persistence · internal/{security, persistence, web, …}
├── masterdata                         articles, unités, tiers, organisation logistique
└── <domaine> (phases 2→11)            finance, treasury, purchasing, sales, inventory, production, …
```
- Chaque module possède son schéma, ses migrations, ses messages i18n, ses contrôleurs `/api/v1/<module>`.
- Les modules communiquent par API publiée ou événements de domaine (registre de publication
  Spring Modulith = outbox transactionnelle dans `platform.event_publication`).
- Vérifications automatiques : `ModularityTest` (Modulith) et `ArchitectureRulesTest` (ArchUnit).
- Documentation générée des modules (PlantUML, canvases) : `backend/app/target/modulith-docs/`.

## Sécurité (résumé)
Jetons JWT Keycloak validés (signature, issuer, audience `dd-erp-api`), API sans état, en-têtes
CSP / X-Frame-Options / nosniff / Referrer-Policy, CORS restreint aux origines configurées,
erreurs RFC 9457 sans trace technique, conteneurs non root.
