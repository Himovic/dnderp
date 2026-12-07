# ADR 0019 — Interfaces, console de rejeu, clients API et assistant IA

- Statut : accepté (phase 11)

## Décisions
1. **Une interface = une fiche de l'Annexe B, validée par un tiers.** `integration.interface_def` porte les systèmes
   source et cible, les données échangées, le mode (API / FILE / SMTP / BATCH / EVENT), le sens, la fréquence
   attendue, le volume, la sécurité, la gestion des erreurs (tentatives max., délai de reprise) et le rôle
   responsable. Toute création ou modification repasse à l'état `PENDING` et n'est active qu'après validation par
   un autre utilisateur (SoD `INT_INTERFACE_CHANGE`) ; le trafic d'une interface non active est refusé (409). Un point
   de terminaison sortant est une URL ; le secret de signature est le **nom** d'une variable d'environnement
   (`secret_env`), jamais une valeur stockée.
2. **Entrant par SPI, pas par accès aux tables.** `POST /api/v1/integration/inbound/{code}` journalise le message
   (empreinte SHA-256, clé `Idempotency-Key`) puis le confie à un `InboundHandler` (SPI plateforme `api`) du module
   métier, avec la permission que ce traitement exige. Tout `ImportHandler` est automatiquement une interface
   entrante (clé `import:<objectType>`, contenu `{"rows": [...]}`, message atomique : une ligne rejetée rejette le
   message). Un doublon de clé d'idempotence renvoie le premier message (`duplicate: true`) sans retraitement. Le
   traitement s'exécute dans une transaction séparée : son échec est conservé (`FAILED`, 422 à l'appelant).
3. **Sortant par capture des événements de domaine.** Un écouteur capte les événements `dz.dnd.erp.*` publiés par les
   modules (hors `integration`) ; chaque interface sortante active abonnée (`event_types` : type exact
   `module.Evenement`, `module.*` ou `*`) reçoit un message. La livraison planifiée (`FOR UPDATE SKIP LOCKED`) poste
   en HTTP avec `X-DDERP-Event`, `X-DDERP-Message-Id`, `X-DDERP-Attempt` et, si le secret est défini,
   `X-DDERP-Signature: sha256=<HMAC>` ; nouvelles tentatives à délai croissant (`retry_delay × 2^(n-1)`, plafonné à
   un jour) puis `DEAD` au-delà du maximum.
4. **Console de rejeu (SCE-042).** Détecter : échec de traitement, échec de livraison, message mort, message bloqué en
   `PROCESSING`, interface silencieuse au-delà de sa fréquence attendue. Journaliser : `message_event` trace chaque
   réception, tentative, correction, rejeu et abandon (acteur, statut, détail). Alerter : un incident par message et
   par type, notifié au rôle responsable de l'interface. Rejouer : rejeu unitaire ou groupé des messages `FAILED` /
   `DEAD` (droit `integration:message:validate`, plus la permission du traitement métier) ; une correction de
   contenu est motivée (`INT_FIX_REASON_REQUIRED`), garde l'ancienne et la nouvelle empreinte, et doit être rejouée
   par un autre utilisateur (SoD `INT_PAYLOAD_FIX`) ; un abandon est motivé (`INT_DISCARD_REASON_REQUIRED`). Les
   incidents se résolvent au traitement réussi, à l'abandon ou à la reprise du trafic.
5. **Clients API.** Un client est un compte technique (`api-<clientId>`) avec **un** rôle, une société optionnelle,
   une expiration obligatoire et bornée (`integration.api.max-validity-days`), un quota par minute. Les rôles
   d'administration sont interdits (`integration.api.forbidden-roles`, défaut `ERP_ADMIN,SECURITY_ADMIN`). La clé
   (`dderp_` + 32 octets aléatoires) est affichée **une seule fois** ; seule son empreinte SHA-256 est stockée.
   Activation par un autre utilisateur que le créateur (SoD `INT_API_CLIENT`), rotation (l'ancienne clé cesse
   immédiatement), révocation motivée. L'authentification `X-Api-Key` passe par le SPI plateforme `ApiKeyResolver` ;
   chaque appel est journalisé (`api_call` : méthode, chemin, statut, durée) ; dépassement de quota → 429.
6. **Supervision.** Tableau de santé (par interface : statut, messages et erreurs sur 24 h, file d'attente, latence
   moyenne, dernier message, incidents ouverts ; par client API : appels, erreurs, durée moyenne, expiration) ;
   contrôle planifié et à la demande ; KPI DSI `INT_ERROR_RATE` et `INT_MESSAGES` publiés au tableau de bord DSI par
   le SPI `KpiProvider`.
7. **Exports d'administration (DSI-166).** Utilisateurs, affectations de rôles, permissions, règles SoD, paramètres,
   règles de contrôle, exécutions des traitements : CSV via `ExportService`, donc journalisés dans
   `platform.export_log` avec l'utilisateur.
8. **L'IA propose, l'utilisateur décide.** Le service `ai` (Python FastAPI, conteneur interne sans port publié,
   utilisateur non root) calcule prévisions (Holt avec saisonnalité si au moins deux saisons d'historique, intervalle
   à 95 %), anomalies (score robuste médiane / MAD, seuil paramétré `ai.anomaly-threshold`) et lecture des champs d'une
   facture PDF (numéro, date, NIF, HT, TVA, TTC, confiance réduite si HT + TVA ≠ TTC). Le module Java `ai` stocke
   chaque résultat comme **proposition** (`ai.suggestion`) ; seule une décision d'un utilisateur habilité
   (`ai:suggestion:validate`) l'applique, et une proposition décidée ne l'est pas deux fois
   (`AI_SUGGESTION_NOT_PROPOSED`). Prévision acceptée → **demande** de changement d'objectif du KPI via l'API
   `BiKpis.proposeTarget`, appliquée seulement après la validation à quatre yeux du module BI ; anomalie acceptée →
   analyse d'au moins 10 caractères (`AI_ANALYSIS_REQUIRED`) ; extraction → pré-saisie, la facture restant saisie et
   contrôlée par la comptabilité. Service indisponible → 503 `AI_UNAVAILABLE`, rien n'est stocké, le reste de l'ERP
   n'est pas affecté.
9. **Historique pour l'IA sans lecture de tables étrangères.** Le module `ai` lit l'historique mensuel par l'API
   publique `BiKpis.history` (instantanés BI) ; il ne lit aucune table métier.

## Conséquences
- Nouvelle interface métier = un `InboundHandler` (ou un `ImportHandler`) dans le module propriétaire, puis une fiche
  validée : aucun code dans `integration`.
- Les secrets de signature et les clés ne sont jamais en base ni dans le code ; une clé perdue se remplace par
  rotation.
- Les prévisions commerciales de la planification (phase 6) restent saisies et validées par les commerciaux ; l'IA ne
  les remplace pas.
