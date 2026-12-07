---
title: F02 — Données de base (référentiels)
version: 1.0
owner: Key users
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F02 — Données de base (référentiels)

Domaine **Socle → Référentiels** : onglets *Articles*, *Tiers*, *Organisation logistique*, *Qualité des données*.
L'organisation juridique (sociétés, sites, centres de coût, calendriers) relève de la plateforme
([T06](../technique/T06-plateforme.md)).

## 1. Principes de gouvernance

- Chaque objet de référence a un **propriétaire de la donnée** (rôle) qui valide les créations et les modifications
  sensibles : articles → key user stocks, tiers → key user finance, emplacements → key user stocks (paramétrable,
  onglet *Qualité des données*).
- Cycle : **Brouillon** → **En attente de validation** → **Actif** (→ **Bloqué**). Seul un objet actif est utilisable
  dans les flux (`ITEM_NOT_USABLE`, `PARTNER_NOT_USABLE`).
- Le créateur ne valide pas sa propre fiche (`MD_ITEM_VALIDATION`, `MD_PARTNER_VALIDATION`).
- **Détection des doublons** à la saisie (nom approchant, même RC ou NIF : `PARTNER_DUPLICATE_RC`,
  `PARTNER_DUPLICATE_NIF`).
- Libellés en **français, arabe et anglais**.

## 2. Articles

![Liste des articles](../img/ecrans/md-01-articles.jpg)

| Champ | Rôle |
|---|---|
| Code, désignations FR / AR / EN | identification (code unique par société) |
| Type | `RAW_MATERIAL`, `CARCASS`, `CUT`, `FINISHED`, `BY_PRODUCT`, `PACKAGING`, `SPARE_PART`, `SERVICE`, `LIVESTOCK`, `CONSUMABLE` |
| Unité de stock | pièce, colis, carton… (unité principale) |
| **Poids variable** | coché : l'article se gère en double unité, prix et valorisation au **poids réel** |
| Poids nominal (kg) et **tolérance (%)** | contrôle de cohérence pièces ↔ poids (`MD_DUAL_QTY_TOLERANCE`) |
| Conservation | frais, congelé, sec… (détermine les zones de rangement) |
| Durée de vie (jours) et type **DLC / DDM** | calcul de la péremption des lots ; obligatoire pour un article géré en lots |
| Règle de sortie | **FEFO** (premier périmé, premier sorti) ou FIFO |
| Famille, catégorie comptable, code TVA (`TVA19`, `TVA9`, `TVA0`) | analyses, comptabilisation, fiscalité |
| GTIN | code-barres GS1 de l'article (étiquettes) |

| Nouvel article | Fiche et contrôle double unité |
|---|---|
| ![Nouvel article](../img/ecrans/md-02-article-nouveau.jpg) | ![Fiche article](../img/ecrans/md-03-article-detail.jpg) |

**Contrôle double unité** (fiche article) : saisir des pièces et un poids ; l'ERP vérifie que le poids moyen reste
dans la tolérance autour du poids nominal. Exemple : 10 colis de 5 kg ± 10 % → 56 kg refusé (*hors tolérance*),
52 kg accepté. Ce même contrôle s'applique à toutes les saisies de flux (réception, préparation, production, caisse).

## 3. Tiers

![Liste des tiers](../img/ecrans/md-04-tiers.jpg)

- Un tiers unique peut cumuler plusieurs **rôles** : `CUSTOMER`, `SUPPLIER`, `BREEDER` (éleveur), `CARRIER`,
  `PROVIDER` (prestataire), `EMPLOYEE`, `PROSPECT`.
- Identifiants algériens contrôlés : **RC** (registre du commerce), **NIF** (15 chiffres), **NIS**, **AI** (article
  d'imposition) — format et clé (`PARTNER_RC_FORMAT`, `PARTNER_NIF_FORMAT`…) ; RC et NIF obligatoires pour une
  personne morale (`PARTNER_RC_REQUIRED`, `PARTNER_NIF_REQUIRED`) et pour facturer un client.
- Forme juridique, adresse (obligatoire pour certains rôles), conditions de paiement (délai en jours), **plafond
  d'encours** (contrôle crédit des ventes), groupe de prix.

| Nouveau tiers | Fiche tiers et RIB |
|---|---|
| ![Nouveau tiers](../img/ecrans/md-05-tiers-nouveau.jpg) | ![Fiche tiers](../img/ecrans/md-06-tiers-detail.jpg) |

### Coordonnées bancaires (anti-fraude)

1. Saisie du RIB (banque, RIB 20 chiffres avec clé contrôlée) : statut **En attente de contre-appel**.
2. Un **autre utilisateur** appelle le tiers sur un numéro connu et enregistre le résultat avec une note
   (`MD_BANK_CALLBACK`, `BANK_CALLBACK_NOTE_REQUIRED`).
3. Confirmé, le RIB devient **actif** et remplace le précédent ; seul un RIB actif est payable. Un RIB changé
   récemment déclenche une alerte au paiement (`TRS_RIB_RECENT_CHANGE`, voir [F03](F03-finance.md)).

## 4. Organisation logistique

![Organisation logistique](../img/ecrans/md-07-organisation-logistique.jpg)

Arborescence sans limite de profondeur : **entrepôt** (type central, magasin, frigorifique…) → **zones** (nature :
stockage, réception, expédition, **quarantaine**, **isolement NC**, congélation…) → **emplacements** (code, capacité,
condition de stockage, bloqué ou non). Les zones de quarantaine et d'isolement ne sont jamais proposées à
l'allocation FEFO. Exemple du jeu de démonstration : `CORSO-CF` (chambres froides), `CORSO-SEC` (stockage sec),
`MAG-CORSO` (magasin).

## 5. Qualité des données

![Qualité des données](../img/ecrans/md-08-gouvernance.jpg)

L'onglet présente, par type d'objet, le **propriétaire**, les **champs obligatoires** et la règle de gouvernance, puis
les indicateurs de complétude (nombre d'objets, actifs, en attente, taux de complétude, doublons suspects, RIB en
attente de contre-appel).

## 6. Import et reprise

Articles et tiers s'importent en masse par **Administration → Imports** (`masterdata.item`, `masterdata.partner`) :
modèle téléchargeable, simulation, rapport ligne à ligne ; les tiers importés suivent la gouvernance (validation par
le propriétaire). Un flux régulier depuis un autre système passe par une interface entrante `import:<type>`
([F12](F12-integration-ia.md)).

## 7. Démonstration

Scénario [D09 — sécurité, gouvernance et SoD](../demonstrations/D09-securite-gouvernance.md) : article créé par un
acheteur, doublon détecté, validé par le key user stocks, contrôle double unité.

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
