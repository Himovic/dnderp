---
title: D12 — Démonstrations complémentaires
version: 1.0
owner: Direction de projet ERP
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D12 — Scénarios complémentaires : CRM, caisse, portail client, planification, bétail vif, valorisation

| Scénario | Domaine | Test automatisé |
|---|---|---|
| SCE-012 | CRM : opportunité qualifiée, travaillée, convertie | `e2e/tests/phase5-sales.spec.ts` |
| VEN-037 | point de vente : vente pesée, comptage, Z | `e2e/tests/phase5-sales.spec.ts` |
| VEN-030 | portail client | `e2e/tests/phase5-sales.spec.ts` |
| PRO-087 | prévisions et calcul des besoins | `e2e/tests/phase6-production.spec.ts` |
| PRO-093 / SCE-025 | bétail vif : achat, ante-mortem, abattage | `e2e/tests/phase6-production.spec.ts` |
| EXT-0170 | valorisation datée du stock rapprochée des comptes | `e2e/tests/phase12-hardening.spec.ts` |

## 1. CRM — de la piste au client (SCE-012)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `commercial` | opportunité « Approvisionnement cantines … », prospect « Collectivité Est … (démo) », 1 800 000 DA | étape **Piste** |
| 2 | `commercial` | *Qualifiée* sans note | refusé : *« La qualification exige une note (besoin, budget, décideur, délai) »* |
| 3 | `commercial` | note « Besoin 2 t/mois, budget voté, décideur rencontré » | **Qualifiée** |
| 4 | `commercial` | planifie l'activité *Appel* « Visite de la cuisine centrale » ; passe en **Proposition** | activité planifiée |
| 5 | `commercial` | conversion : code `C-E2E-…`, RC, NIF | **Gagnée** ; client créé en **Brouillon** (validation par le propriétaire de la donnée avant toute commande) |

![Opportunité gagnée et client créé](../img/demo/SCE-012-01-commercial.jpg)

## 2. Point de vente — vente pesée et Z de caisse (VEN-037)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1–3 | `ku-finance`, `cdg`, `ku-stocks` | pré-requis finance ; stock du magasin | — |
| 4 | `commercial` (caissier) | ouvre la caisse (fond 0) → **Ouverte** ; vend 1 `HACHE-BOV` de 5,02 kg ; encaisse ; saisit le montant compté | ticket **7 735,00** DA (6 500 + TVA 19 %) ; session **Comptée** |
| 5 | `ku-commercial` (responsable magasin) | valide le Z, justification « Fond de caisse remis au coffre à part » | **Validée (Z)** ; écritures du journal des ventes `VTE` |

| | |
|---|---|
| ![Pré-requis](../img/demo/VEN-037-01-ku-finance.jpg) | ![Centre de coût](../img/demo/VEN-037-02-cdg.jpg) |
| ![Stock magasin](../img/demo/VEN-037-03-ku-stocks.jpg) | ![Session comptée](../img/demo/VEN-037-04-commercial.jpg) |

![Z validé](../img/demo/VEN-037-05-ku-commercial.jpg)

## 3. Portail client (VEN-030, VEN-038)

`client-gros` (compte externe lié à `C-GROS-001`) voit le **catalogue à ses prix** (ex. `PP-1KG` à 180,00 DA /
pièce), commande 10 colis avec la référence `PORTAIL-…` → commande **Confirmée** ; il ne voit que **ses** commandes
et factures.

![Portail client](../img/demo/VEN-030-01-client-gros.jpg)

## 4. Prévisions et calcul des besoins (PRO-087)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `commercial` | prévision de ventes `HACHE-BOV` : 12 | prévision enregistrée |
| 2 | `planificateur` | *Calculer les besoins* → plan **Proposé** ; valide en dérogation de capacité, motif « Heures supplémentaires validées par la direction » | plan **Validé**, OF créés |

| | |
|---|---|
| ![Prévision](../img/demo/PRO-087-01-commercial.jpg) | ![CBN](../img/demo/PRO-087-02-planificateur.jpg) |

## 5. Bétail vif : achat, inspection, abattage (PRO-093, SCE-025)

| # | Acteur | Action | Résultat |
|---|---|---|---|
| 1 | `acheteur` | achat de 2 bovins bouclés (`DZ…A` 470 kg, `DZ…B` 505 kg), certificat sanitaire `CS-…`, 600 DA / kg vif | animaux en cheptel, écriture `LIVESTOCK_PURCHASE` |
| 2 | `resp-qualite` | inspection ante-mortem | chaque animal **FIT** (apte) |
| 3 | `chef-atelier` | abattage : poids carcasse 262 et 281 kg, article `CARC-BOV` | lot de carcasses en quarantaine ; rendement carcasse **55,692 %** ((262 + 281) / 975) ; traçabilité carcasse → boucle |

| Achat | Inspection | Abattage |
|---|---|---|
| ![Achat](../img/demo/PRO-093-01-acheteur.jpg) | ![Inspection](../img/demo/PRO-093-02-resp-qualite.jpg) | ![Abattage](../img/demo/PRO-093-03-chef-atelier.jpg) |

## 6. Valorisation datée du stock (EXT-0170)

`cdg` ouvre *Stocks → Réévaluations* : les réévaluations de CUMP sont des demandes motivées validées par un autre
utilisateur ; *Valoriser le stock* produit une **valorisation datée** (`STOCK_VALUATION-…`) qui compare la valeur
des lots au solde des comptes de stock (écart affiché) et se valide (`INV_VALUATION_RECONCILED`).

![Valorisation datée](../img/demo/EXT-0170-01-cdg-valorisation.jpg)

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
