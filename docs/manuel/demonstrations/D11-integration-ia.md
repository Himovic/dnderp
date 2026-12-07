---
title: D11 — Démonstration Interfaces et assistant IA
version: 1.0
owner: DSI INALCA
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D11 — Interfaces : flux entrant d'un client API, rejet, supervision, correction, rejeu, révocation ; assistant IA

| | |
|---|---|
| **Objectif** | un système partenaire (WMS) envoie des articles par API : fiche d'interface et client API validés à quatre yeux, clé affichée une fois, message rejeté détecté et alerté, corrigé par l'administrateur et rejoué par le key user du flux, client révoqué ; export de la console d'administration ; assistant IA (prévision, anomalies, lecture de facture) |
| **Exigences** | SCE-042 ; DSI-164, DSI-165, DSI-166, DSI-167, EXT-0415, EXT-0420 (partiels) |
| **Acteurs** | `admin`, `secadmin`, `ku-stocks`, `cdg`, `comptable`, système externe (clé API) |
| **Test automatisé** | `e2e/tests/phase11-integration.spec.ts` — `[SCE-042] … inbound flow from an API client …`, `[~DSI-166] …`, `[~DSI-165] AI assistant …` |
| **Mode d'emploi** | [F12](../fonctionnel/F12-integration-ia.md) ; technique : [T07](../technique/T07-api-integration.md) |

## 1. Flux entrant d'un client API (SCE-042)

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1 | `admin` | *Interfaces → Nouvelle interface* `E2E_ART_…` « Articles du WMS partenaire », entrant, mode API, source « WMS partenaire », traitement `import:masterdata.item`, responsable `KEY_USER_INVENTORY`, données « Fiches articles (code, désignation, type, unité, famille) » ; tente de la valider | fiche **À valider** ; auto-validation refusée (*« Séparation des tâches »*) |
| 2 | `secadmin` | filtre *À valider*, valide la fiche | **Active**, validée par `secadmin` |
| 3 | `admin` | *Clients API → Nouveau client* : identifiant `e2e-wms-…`, « WMS partenaire », rôle technique `BUYER`, société, validité 30 jours ; tente de l'activer | clé `dderp_…` affichée **une seule fois** ; activation refusée à son créateur |
| 4 | `secadmin` | active le client | client **Actif** |
| — | système externe | `POST /api/v1/integration/inbound/E2E_ART_…` sans clé, puis avec la clé et une famille inexistante | **401**, puis **422** : ligne rejetée (*« Famille inconnue »*) ; renvoi avec la même `Idempotency-Key` : **doublon** détecté, pas de retraitement |
| 5 | `secadmin` | *Supervision* | santé de l'interface **Incident**, compteur d'incidents ouverts > 0 |
| 6 | `admin` | ouvre le message **En échec** (*« Famille inconnue »*) ; corrige le contenu, motif « Famille inexistante chez nous : article importé sans famille » ; tente de rejouer | correction tracée (empreintes) ; rejeu refusé au correcteur (*« autre utilisateur »*, *« Séparation des tâches »*) |
| 7 | `ku-stocks` | voit l'incident « Message en échec », rejoue | message **Traité**, référence `masterdata.item` ; historique Réception, Échec, Doublon, Correction, Rejeu, Traitement ; incident **Résolu** |
| 8 | `admin` | journal des appels du client ; révocation « Fin du contrat de prestation WMS » | client **Révoqué** ; tout nouvel appel reçoit **401** |

### Étape 1 — fiche d'interface, auto-validation refusée
![Fiche d'interface](../img/demo/SCE-042-01-admin-fiche-interface-sod.jpg)

### Étape 2 — interface validée par la sécurité
![Interface validée](../img/demo/SCE-042-02-secadmin-interface-validee.jpg)

### Étape 3 — clé API affichée une seule fois
![Clé API](../img/demo/SCE-042-03-admin-cle-api-affichee.jpg)

### Étape 4 — client API activé par un tiers
![Client actif](../img/demo/SCE-042-04-secadmin-client-api-actif.jpg)

### Étape 5 — incident en supervision
![Supervision](../img/demo/SCE-042-05-secadmin-supervision-incident.jpg)

### Étape 6 — message en échec
![Message en échec](../img/demo/SCE-042-06-admin-message-en-echec.jpg)

### Étape 7 — message rejoué par le key user
![Message rejoué](../img/demo/SCE-042-07-ku-stocks-message-rejoue.jpg)

### Étape 8 — client révoqué
![Client révoqué](../img/demo/SCE-042-08-admin-client-revoque.jpg)

## 2. Exports de la console d'administration (DSI-166)

`admin` ouvre *Administration → Console* et télécharge l'export CSV des affectations de rôles (`admin-assignments.csv` :
utilisateur, rôle, périmètre, validité…) ; les exports de la console (utilisateurs, affectations…) sont journalisés.

![Console d'administration](../img/demo/DSI-166-01-admin-console-admin.jpg)

## 3. Assistant IA (DSI-165)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `cdg` | calcule les instantanés BI de plusieurs mois ; *Assistant* (service **disponible**) : indicateur `INV_STOCK_VALUE`, horizon 3 mois, *Prévoir* ; accepte avec « Objectif aligné sur la tendance du stock » | proposition **Proposée** puis **Acceptée** ; élément appliqué `BI-CHANGE:…` |
| 2 | `cdg` | *Pilotage & BI → Paramétrage des KPI* | la **demande de changement de cible** attend la validation d'un autre utilisateur |
| 3 | `cdg` | *Détecter les anomalies* sur `INV_STOCK_VALUE` ; rejette avec « Historique trop court pour conclure » | proposition **Rejetée** |
| 4 | `comptable` | dépose `facture-FA-2026-0042.pdf`, *Lire la facture* ; accepte avec « Champs repris dans la saisie de la facture » | n° `FA-2026-0042`, date 2026-11-03, NIF `000216001234567`, HT 100 000, TVA 19 000, TTC 119 000, confiance 100 % ; **Acceptée** |

| | |
|---|---|
| ![Prévision acceptée](../img/demo/DSI-165-01-cdg-prevision-acceptee.jpg) | ![Demande de changement](../img/demo/DSI-165-02-cdg-demande-changement-kpi.jpg) |
| ![Anomalies rejetées](../img/demo/DSI-165-03-cdg-anomalies-rejetees.jpg) | ![Lecture de facture](../img/demo/DSI-165-04-comptable-lecture-facture.jpg) |

L'assistant ne modifie rien par lui-même : la prévision devient une **demande** soumise à la validation à quatre
yeux de la BI, la lecture de facture alimente une saisie qui reste contrôlée par le rapprochement à trois voies.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
