---
title: F12 — Interfaces et assistant IA
version: 1.0
owner: DSI INALCA
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F12 — Interfaces (intégration) et assistant IA

Menu **Pilotage & intégration → Interfaces** (onglets *Supervision*, *Interfaces*, *Messages*, *Incidents*,
*Clients API*) et **Assistant IA** (*Assistant*, *Propositions*). Acteurs : administrateur (`admin`, déclare les
interfaces et les clients API, corrige les contenus), administrateur sécurité (`secadmin`, valide et active), key
users des flux (`ku-stocks`, `ku-finance`… rejouent les messages de leurs flux), contrôle de gestion et comptabilité
(assistant IA). La mécanique technique (en-têtes, signature, tentatives) est en
[T07](../technique/T07-api-integration.md).

## 1. Supervision

![Supervision](../img/ecrans/int-01-supervision.jpg)

- Compteurs : **incidents ouverts**, messages **en attente**, **messages morts**, nombre d'**interfaces**.
- Tableau des interfaces : code, nom, sens, **santé** (Normal, Dégradé, Silencieux…), messages et **taux d'erreur**
  sur 24 h, messages en attente, **latence**, dernier message. *Contrôler maintenant* relance la détection.
- Tableau des clients API : identifiant, nom, statut, appels et erreurs sur 24 h, durée moyenne, expiration,
  dernier usage.
- La santé horaire de chaque interface est historisée (tableau de bord BI « DSI »).

## 2. Fiches d'interface

| Interfaces | Fiche d'interface |
|---|---|
| ![Interfaces](../img/ecrans/int-02-interfaces.jpg) | ![Fiche](../img/ecrans/int-03-interface-detail.jpg) |

1. *Nouvelle interface* (administrateur) : **code**, nom, **sens** (entrant / sortant), **mode** (API, fichier,
   SMTP, batch, événement), systèmes source et cible, **traitement métier** (entrant : `import:<objet>` ou un
   traitement dédié, ex. `import:masterdata.item`) ou **événements** abonnés (sortant : `module.Evenement`,
   `module.*`), point d'arrivée, fréquence attendue (« trafic attendu toutes les … min »), volume, **tentatives
   max**, **délai de reprise**, **rôle responsable**, société, données échangées, sécurité, gestion des erreurs.
2. La fiche est **Brouillon** ; elle n'est **active** qu'après validation par un **autre** utilisateur
   (administrateur sécurité, `INT_INTERFACE_CHANGE`). Toute modification la renvoie en validation.
3. Une interface désactivée refuse les messages (`INT_INTERFACE_INACTIVE`, 409).
4. Le **secret** de signature d'une interface sortante n'est jamais saisi : la fiche désigne une **variable
   d'environnement** (`secret_env`) ; une valeur qui ressemble à un secret est refusée
   (`INT_SECRET_REFERENCE_INVALID`).

## 3. Clients API (systèmes externes)

| Clients API | Client et journal des appels |
|---|---|
| ![Clients API](../img/ecrans/int-07-clients-api.jpg) | ![Client](../img/ecrans/int-08-client-api-detail.jpg) |

1. *Nouveau client API* (administrateur) : identifiant, nom, **un seul rôle technique** (les rôles d'administration
   sont interdits : `INT_API_CLIENT_ROLE_FORBIDDEN`), société, **expiration** (≤ 365 jours,
   `INT_API_CLIENT_EXPIRY`), **quota** (appels / minute).
2. La **clé** `dderp_…` est affichée **une seule fois** ; seule son empreinte est conservée (préfixe visible).
3. Le client est **activé par un autre utilisateur** (`INT_API_CLIENT`) ; avant activation la clé est refusée.
4. Chaque appel est journalisé (date, méthode, chemin, statut HTTP, durée) ; au-delà du quota : 429.
5. **Rotation** et **révocation** motivées ; une clé révoquée ou expirée reçoit 401.

## 4. Messages et console de rejeu

| Messages | Message corrigé puis rejoué |
|---|---|
| ![Messages](../img/ecrans/int-04-messages.jpg) | ![Message](../img/ecrans/int-05-message-detail.jpg) |

- Journal : reçu le, code, sens, **clé / événement** (clé d'idempotence), statut (*Reçu*, *En cours*, **Traité**,
  **En échec**, **Mort**, *Abandonné*), tentatives, dernière erreur, **référence** de l'objet créé.
- Un message entrant est **idempotent** : la même `Idempotency-Key` renvoie le premier résultat sans retraitement
  (historique « Doublon »).
- Une ligne invalide rejette **tout** le message (`INT_ROW_REJECTED`, ex. *« Famille inconnue »*) : il est conservé
  avec son contenu et son erreur.
- **Corriger** (administrateur) : nouveau contenu + motif (`INT_FIX_REASON_REQUIRED`) ; les empreintes avant / après
  sont conservées ; le correcteur **ne peut pas rejouer** sa propre correction (`INT_PAYLOAD_FIX`).
- **Rejouer** (key user du flux, qui détient aussi la permission du traitement métier) : unitaire ou *Rejouer les
  messages en échec* ; **Abandonner** avec motif (`INT_DISCARD_REASON_REQUIRED`).
- **Historique** du message : Réception, Échec, Doublon, Correction, Rejeu, Traitement — acteur, statut, détail.
- Sortant : livraison HTTP POST signée (`X-DDERP-Signature: sha256=…`), tentatives à délai croissant puis *Mort*.

## 5. Incidents

![Incidents](../img/ecrans/int-06-incidents.jpg)

Détection chaque minute : échec de traitement ou de livraison, message mort, message bloqué, **interface
silencieuse** au-delà de sa fréquence attendue. Un incident par message et par type, notifié au rôle responsable ;
résolution automatique au traitement réussi, à l'abandon ou à la reprise du trafic (filtre *Ouvert* / *Résolu*).

## 6. Assistant IA

![Assistant](../img/ecrans/ia-01-assistant.jpg)

L'assistant **ne fait que proposer** : aucune donnée n'est modifiée sans décision d'un utilisateur. Le bandeau
indique l'état du service (*Service IA disponible*) ; s'il est indisponible, l'assistant affiche un message
(`AI_UNAVAILABLE`) et **aucun processus métier n'est bloqué**.

| Fonction | Usage | Décision |
|---|---|---|
| **Prévision** d'un indicateur (contrôle de gestion) | choisir l'indicateur et l'horizon (mois) → *Prévoir* : valeurs prévues et intervalle de confiance à partir de l'historique mensuel (au moins quelques mois, `AI_HISTORY_TOO_SHORT`) | *Accepter* → **demande de changement de cible** du KPI (`BI-CHANGE-…`), validée à quatre yeux dans la BI |
| **Détection d'anomalies** | *Détecter les anomalies* sur le même historique | accepter avec une **analyse** (`AI_ANALYSIS_REQUIRED`) ou rejeter avec commentaire |
| **Lecture de facture fournisseur** (comptable, key user finance) | déposer un PDF → *Lire la facture* : n° de facture, date, NIF, HT, TVA, TTC et **confiance** (réduite si HT + TVA ≠ TTC) | *Accepter* → champs repris dans la saisie ; la facture reste saisie et contrôlée (rapprochement à trois voies) |

| Propositions | Lecture de facture acceptée |
|---|---|
| ![Propositions](../img/ecrans/ia-02-suggestions.jpg) | ![Proposition](../img/ecrans/ia-03-suggestion-detail.jpg) |

L'onglet *Propositions* liste chaque proposition (date, type, objet, demandée par, statut *Proposée* / *Acceptée* /
*Rejetée*, décidée par, commentaire, élément appliqué) ; une proposition décidée ne l'est pas deux fois
(`AI_SUGGESTION_NOT_PROPOSED`).

## 7. Contrôles du domaine

| Code | Contrôle |
|---|---|
| `INT_INTERFACE_CHANGE` | interface activée par un autre utilisateur |
| `INT_API_CLIENT`, `INT_API_CLIENT_ROLE_FORBIDDEN`, `INT_API_CLIENT_EXPIRY` | client API activé par un tiers, rôle technique unique, validité bornée |
| `INT_PAYLOAD_FIX`, `INT_FIX_REASON_REQUIRED` | contenu corrigé motivé, rejoué par un autre utilisateur |
| `INT_DISCARD_REASON_REQUIRED` | abandon motivé |
| `INT_SECRET_REFERENCE_INVALID` | aucun secret stocké sur une interface |
| `AI_ANALYSIS_REQUIRED`, `AI_SUGGESTION_NOT_PROPOSED` | décisions IA motivées et uniques |

Démonstration : [D11 — intégration et IA](../demonstrations/D11-integration-ia.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
