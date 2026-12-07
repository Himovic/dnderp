---
title: T07 — API REST et interfaces
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T07 — API REST et interfaces

Toute fonction métier est un point d'accès REST : l'application web n'utilise rien d'autre. Ce chapitre décrit les
conventions de l'API, la manière de l'appeler, puis les mécanismes d'intégration avec les systèmes tiers (clients API,
interfaces entrantes et sortantes, console de rejeu, flux Power BI).

## 1. Conventions

| Sujet | Convention |
|---|---|
| Base | `/api/v1/<module>/<ressource>` (ex. `/api/v1/purchasing/orders/{id}/receipts`) |
| Description | OpenAPI **3.1** : `/v3/api-docs` (JSON), `/swagger-ui.html` (interactif), copie versionnée `docs/api/dd-erp-openapi.json` ; catalogue en [annexe A9](../annexes/A9-api.md) |
| Format | JSON UTF-8 ; dates ISO-8601 (`2026-12-07`), instants UTC (`2026-12-07T23:02:30Z`) ; montants et quantités en nombres décimaux exacts (DZD 2 décimales, prix unitaires 4, quantités 3) |
| Société | paramètre `companyId` (ou champ du corps) sur les ressources propres à une société |
| Langue | en-tête `Accept-Language: fr|ar|en` pour les messages d'erreur |
| Authentification | `Authorization: Bearer <jeton OIDC>` (utilisateurs) ou `X-Api-Key: dderp_…` (systèmes) |
| Pagination | `page` (à partir de 0), `size`, `sort=champ,asc|desc` ; réponse `{content, page, size, totalElements, totalPages}` |
| Idempotence | en-tête `Idempotency-Key` sur les interfaces entrantes ; `clientRef` sur les opérations des terminaux hors ligne (tickets de caisse, comptages, rangements) |
| Concurrence | champ `version` (verrouillage optimiste) : une modification sur une version périmée est refusée (409) |
| Erreurs | RFC 9457 *problem details* avec la propriété `code` |

### Exemple de liste paginée

```bash
curl -s -H "Authorization: Bearer $TOKEN" \
  "https://api.erp.example.dz/api/v1/masterdata/items?companyId=$COMPANY&page=0&size=2&sort=code"
```

```json
{
  "content": [
    { "id": "40000000-0000-0000-0000-000000000012", "code": "ABATS-BOV",
      "attributes": { "nameFr": "Abats de bœuf", "nameAr": "أحشاء بقر", "itemType": "BY_PRODUCT", "stockUom": "KG",
                      "catchWeight": false, "shelfLifeDays": 3, "shelfLifeType": "DLC", "lotManaged": true,
                      "pickingPolicy": "FEFO", "vatCode": "TVA19" },
      "status": "ACTIVE", "validatedBy": "ku-stocks", "version": 0 }
  ],
  "page": 0, "size": 2, "totalElements": 21, "totalPages": 11
}
```

### Exemples d'erreurs

```json
{ "type": "https://errors.dd-erp.dz/ACCESS_DENIED", "title": "ACCESS_DENIED", "status": 403,
  "detail": "Accès refusé : permission masterdata:item:create requise.",
  "instance": "/api/v1/masterdata/items", "code": "ACCESS_DENIED" }
```

| Statut | Cas | `code` (exemples) |
|---|---|---|
| 400 | requête mal formée, champ manquant | `VALIDATION_FAILED` |
| 401 | jeton absent / expiré / clé API invalide | — |
| 403 | permission manquante, second facteur absent, séparation des tâches (préparateur = valideur) | `ACCESS_DENIED`, `MFA_REQUIRED`, `SOD_<règle>` (ex. `SOD_FIN_JOURNAL_VALIDATION`) |
| 404 | objet inexistant **ou** hors du périmètre de l'appelant (portails) | `NOT_FOUND` |
| 409 | conflit de version, interface non active | `CONCURRENT_MODIFICATION`, `INT_INTERFACE_INACTIVE` |
| 422 | règle métier ou contrôle PCI refusé | `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED`, `O2C_PCI_4_POD_REQUIRED`, `INV_FEFO_OVERRIDE`… |
| 429 | quota du client API dépassé | — |
| 503 | service IA indisponible | `AI_UNAVAILABLE` |

La liste des codes métier et de leurs messages est en [annexe A10](../annexes/A10-codes-erreur.md).

## 2. Obtenir un jeton pour tester

- **Interface Swagger** (`/swagger-ui.html`) : bouton *Authorize* avec un jeton.
- **Script** `perf/get-token.mjs` : se connecte par la vraie page Keycloak avec Playwright et imprime
  `ERP_API_URL`, `OIDC_TOKEN_URL`, `ERP_TOKEN`, `ERP_REFRESH_TOKEN`, `ERP_COMPANY_ID` :

```bash
eval "$(node perf/get-token.mjs)"     # utilisateur auditeur (lecture seule) par défaut
curl -s -H "Authorization: Bearer $ERP_TOKEN" "$ERP_API_URL/api/v1/platform/me"
```

- Un système tiers n'utilise **pas** de jeton utilisateur : il reçoit un client API.

![Swagger UI de l'API](../img/ecrans/api-01-swagger.jpg)

Les opérations sont regroupées par **tag** (module et ressource) ; chacune peut être déployée et essayée avec un
jeton (bouton *Authorize*) :

![Swagger UI, opérations par tag](../img/ecrans/api-02-swagger-platform.jpg)

## 3. Clients API

Gestion dans **Intégration → Clients API** (ADR 0019, voir aussi [T04 §7](T04-authentification-keycloak.md#7-clés-dapi-systèmes-tiers)) :

1. L'administrateur crée le client : identifiant, nom, **un** rôle, société (facultative), validité (≤ 365 j), quota.
2. La clé `dderp_…` est **affichée une seule fois** (copie immédiate) ; seule son empreinte est conservée.
3. Un **autre** administrateur (sécurité) active le client (SoD `INT_API_CLIENT`).
4. Le système appelle l'API avec `X-Api-Key` ; chaque appel est journalisé ; rotation et révocation motivées.

![Clé API affichée une seule fois](../img/demo/SCE-042-03-admin-cle-api-affichee.jpg)

## 4. Interfaces entrantes

Une interface est d'abord une **fiche** (Annexe B du cahier des charges) : systèmes source et cible, données, mode
(`API`, `FILE`, `SMTP`, `BATCH`, `EVENT`), sens, fréquence attendue, volume, sécurité, nombre de tentatives, délai de
reprise, rôle responsable, traitement (*handler*). Elle n'est **active** qu'après validation par un autre utilisateur
(SoD `INT_INTERFACE_CHANGE`) ; toute modification la repasse à valider.

```bash
curl -s -X POST "https://api.erp.example.dz/api/v1/integration/inbound/WMS_ARTICLES?companyId=$COMPANY" \
  -H "X-Api-Key: $KEY" -H "Idempotency-Key: WMS-ART-2026-12-07-001" -H "Content-Type: application/json" \
  -d '{"rows":[{"code":"ART-001","name_fr":"Article reçu","type":"CUT","stock_uom":"PCE"}]}'
```

| Réponse | Signification |
|---|---|
| 200 `status: PROCESSED` | traité ; `reference` désigne l'objet créé |
| 200 `duplicate: true` | même `Idempotency-Key` déjà reçue : renvoie le premier message sans retraitement |
| 401 | clé absente ou invalide |
| 409 | interface non active |
| 422 `status: FAILED` | traitement refusé (ligne invalide → **tout** le message est rejeté) ; conservé avec `last_error` pour correction et rejeu |

- Chaque message est journalisé (empreinte SHA-256, clé d'idempotence, statut, événements).
- Le traitement est un `InboundHandler` du module métier (ou un `ImportHandler`, exposé `import:<objectType>`) exécuté
  avec la permission qu'il exige, dans une transaction séparée.

## 5. Interfaces sortantes

- Un écouteur capte les **événements de domaine** publiés par les modules (`dz.dnd.erp.*`) ; chaque interface
  sortante active abonnée (`event_types` : `module.Evenement`, `module.*` ou `*`) reçoit un message.
- Livraison planifiée par HTTP POST vers l'URL de la fiche, avec les en-têtes :

| En-tête | Contenu |
|---|---|
| `X-DDERP-Event` | type d'événement (ex. `sales.InvoicePosted`) |
| `X-DDERP-Message-Id` | identifiant du message (idempotence côté destinataire) |
| `X-DDERP-Attempt` | numéro de tentative |
| `X-DDERP-Signature` | `sha256=<HMAC du corps>` si le secret est défini |

- Le secret de signature **n'est jamais stocké** : la fiche porte le **nom** d'une variable d'environnement
  (`secret_env`) lue au moment de l'envoi.
- Échec → nouvelles tentatives à délai croissant `retry_delay × 2^(n-1)` (plafonné à un jour) puis statut `DEAD`.

Vérification de la signature côté destinataire (exemple Python) :

```python
import hmac, hashlib
expected = "sha256=" + hmac.new(secret.encode(), body, hashlib.sha256).hexdigest()
assert hmac.compare_digest(expected, request.headers["X-DDERP-Signature"])
```

## 6. Supervision et console de rejeu

| Étape | Mécanisme |
|---|---|
| **Détecter** | échec de traitement, échec de livraison, message mort, message bloqué en `PROCESSING`, interface **silencieuse** au-delà de sa fréquence attendue — contrôle chaque minute |
| **Journaliser** | `integration.message_event` : réception, tentative, correction, rejeu, abandon (acteur, statut, détail) |
| **Alerter** | un incident par message et par type, notifié au rôle responsable de l'interface |
| **Rejouer** | rejeu unitaire ou groupé des messages `FAILED` / `DEAD` (`integration:message:validate` + permission du traitement) |
| **Corriger** | correction du contenu motivée (`INT_FIX_REASON_REQUIRED`), ancienne et nouvelle empreintes conservées, rejeu par un **autre** utilisateur (`INT_PAYLOAD_FIX`) |
| **Abandonner** | abandon motivé (`INT_DISCARD_REASON_REQUIRED`) |

Les incidents se résolvent d'eux-mêmes au traitement réussi, à l'abandon ou à la reprise du trafic. La santé horaire
de chaque interface est historisée.

![Supervision des interfaces](../img/ecrans/int-01-supervision.jpg)

![Message en échec, corrigé puis rejoué](../img/demo/SCE-042-07-ku-stocks-message-rejoue.jpg)

## 7. Flux Power BI et outils BI

API en lecture seule, paginée, avec un compte technique de permission `bi:feed:read` :

- `GET /api/v1/bi/feed/companies/{id}/kpis` — catalogue des indicateurs ;
- `GET /api/v1/bi/feed/companies/{id}/snapshots?since=<instant>` — instantanés mensuels (rafraîchissement
  incrémental) ;
- vues en étoile `bi.fact_kpi_snapshot`, `bi.dim_kpi`, `bi.dim_period` pour une connexion directe en lecture
  ([modèle BI](../../bi-data-model.md)).

Les indicateurs confidentiels (masse salariale) sont exclus du flux.

## 8. Webhooks de notification

Un abonnement webhook (`POST /api/v1/platform/webhooks`) reçoit les notifications de la plateforme (alertes,
incidents) en HTTP POST — à distinguer des interfaces sortantes qui transportent les événements métier.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
