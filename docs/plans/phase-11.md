# Phase 11 — Interfaces, console de rejeu, clients API, supervision, service IA

Exigences : DSI-164 (gestion des interfaces), DSI-165 (monitoring), DSI-166 (exports d'administration), EXT-0415 à
EXT-0420 (API, monitoring), SCE-042 (incident interface) ; §11 du cahier des charges (ERP ↔ WMS, BI, SIRH, messagerie,
MES, scanners, banque) et Annexe B (fiche interface) ; service IA de l'architecture (prévisions, anomalies, OCR —
propose, ne décide jamais).

## Architecture
- **Module `integration`** (schéma 67) :
  - `interface_def` = fiche interface de l'Annexe B (système source / cible, données, mode API / FICHIER / SMTP /
    BATCH, sens, fréquence attendue, volume, sécurité, gestion des erreurs — tentatives max, délai entre
    tentatives —, rôle responsable, actif) ; création et modification validées par un tiers (SoD
    `INT_INTERFACE_CHANGE`) ; un point de terminaison sortant est une URL, jamais un secret (référence à un secret
    d'environnement).
  - **Entrant** : `POST /api/v1/integration/inbound/{interface}` (JSON, clé d'idempotence `Idempotency-Key`), message
    journalisé puis traité par un `InboundHandler` (SPI plateforme) du module métier ; l'import générique
    (`ImportHandler`) est exposé automatiquement comme interface entrante (une ligne = un enregistrement) ; doublon
    d'idempotence ignoré et tracé.
  - **Sortant** : événements de domaine (facture validée, expédition, paie validée, alertes…) → message sortant livré
    au point de terminaison HTTP de l'interface (délai, nouvelles tentatives à intervalle croissant) ; le registre
    d'événements Spring Modulith garantit la livraison au journal.
  - `message` (+ `message_event` : historique de chaque tentative) : statut RECEIVED / PROCESSING / PROCESSED /
    FAILED / DEAD / DISCARDED, tentatives, dernière erreur, empreinte du contenu, corrélation.
  - **Console de rejeu (SCE-042)** : erreurs détectées (échec de traitement, livraison, message bloqué en cours,
    interface silencieuse au-delà de sa fréquence attendue) → alerte notifiée au rôle responsable ; rejeu unitaire ou
    groupé d'un message en erreur (droit `integration:message:validate`), correction du contenu tracée (motif,
    ancienne et nouvelle empreinte) et rejouée par un autre utilisateur que le correcteur (SoD `INT_PAYLOAD_FIX`),
    abandon motivé ; un message traité ne se rejoue pas (`INT_REPLAY_NOT_ALLOWED`).
  - **Clients API** (EXT-0415 à 0417) : comptes techniques avec rôle et société, clé générée affichée une seule fois
    (seule l'empreinte SHA-256 est stockée), expiration obligatoire (durée max paramétrée), activation validée par un
    tiers (SoD `INT_API_CLIENT`), rotation, révocation ; authentification `X-Api-Key` par le SPI plateforme
    `ApiKeyResolver` ; journal des appels (client, méthode, chemin, statut, durée) ; limitation de débit par client.
  - **Supervision** (DSI-165, EXT-0418 à 0420) : tableau de santé (base, registre d'événements en attente, interfaces :
    dernier message, erreurs 24 h, file d'attente, latence), contrôle planifié qui lève et clôt les alertes ; KPI DSI
    `INT_ERROR_RATE` (taux de messages en échec / morts) et `INT_MESSAGES` (volume) publiés au tableau de bord DSI (SPI `KpiProvider`).
- **Exports d'administration** (DSI-166, plateforme) : utilisateurs, rôles et permissions, matrice SoD, paramètres,
  règles de contrôle — CSV, droit `platform:console:read`, exports journalisés dans l'audit.
- **Service IA** (`ai/`, Python 3.12 FastAPI, conteneur) : `POST /forecast` (lissage exponentiel de Holt avec
  saisonnalité optionnelle, intervalle), `POST /anomalies` (écart robuste médiane / MAD), `POST /extract` (lecture
  d'une facture PDF : numéro, date, montants HT / TVA / TTC, NIF). Module Java `ai` : appels au service (URL
  paramétrée ; indisponible → fonctionnalité désactivée, jamais bloquante), **suggestions** stockées (`ai.suggestion`,
  PROPOSED / ACCEPTED / REJECTED) que l'utilisateur accepte ou refuse : prévision d'un KPI (historique mensuel des
  instantanés BI, API `BiKpis`) → demande de changement d'objectif du KPI validée par un autre utilisateur (quatre
  yeux BI), anomalie d'un KPI → analyse motivée obligatoire, extraction de facture → pré-remplissage de la saisie.
  Aucune écriture métier sans action humaine (ADR 0019).

## Contrôles (bloquants, test nominal + test de violation)
| Contrôle | Règle |
| --- | --- |
| Fiche interface validée par un tiers | SoD `INT_INTERFACE_CHANGE` |
| Message traité non rejouable, doublon ignoré | `INT_REPLAY_NOT_ALLOWED`, idempotence |
| Correction de contenu rejouée par un autre utilisateur | SoD `INT_PAYLOAD_FIX` |
| Abandon d'un message motivé | `INT_DISCARD_REASON_REQUIRED` |
| Client API : expiration obligatoire et bornée, activation par un tiers | `INT_API_CLIENT_EXPIRY`, SoD `INT_API_CLIENT` |
| Clé révoquée / expirée refusée | 401 |
| Suggestion IA appliquée uniquement par un utilisateur habilité | `AI_SUGGESTION_NOT_PROPOSED`, permissions métier |

## Tests
`IntegrationIT` (fiches, entrant idempotent, sortant avec échecs et tentatives, détection, alerte, rejeu, correction,
abandon, clients API et clés, supervision), `AiIT` (service simulé : suggestions, acceptation, indisponibilité),
tests Python du service IA (pytest) ; E2E `phase11-integration` : SCE-042, client API, supervision, assistant.

## Livré
- Écarts au plan : le KPI de file d'attente est publié comme volume (`INT_MESSAGES`), la file restant visible sur le
  tableau de santé ; la prévision acceptée alimente l'objectif du KPI (et non la planification, qui garde ses propres
  prévisions commerciales validées) — ADR 0019.
- Écrans : `integration` (supervision, fiches interfaces, messages et console de rejeu, incidents, clients API avec
  journal des appels), `ai` (assistant, propositions avec graphique historique / prévision / intervalle, champs lus),
  exports d'administration dans la console technique.
- Conteneur `ai` ajouté au `docker-compose` (réseau interne, sans port publié) ; le backend l'appelle par `ERP_AI_URL`.
