---
title: D04 — Démonstration Production (découpe)
version: 1.0
owner: Direction industrielle
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# D04 — Production : ordre de découpe, consommation par lot, rebut, quarantaine, rendement

| | |
|---|---|
| **Objectif** | dérouler un OF de découpe d'une carcasse bovine avec ses contrôles : séparation créateur / lanceur, consommation par lot en poids réel, déclaration des sorties en quarantaine, perte non déclarée refusée, clôture avec rendement et écart |
| **Exigences** | D04, SCE-023, SCE-024, SCE-026 ; PRO-087 et PRO-093 en [D12](D12-scenarios-complementaires.md) |
| **Acteurs** | `ku-finance`, `cdg`, `ku-stocks`, `planificateur`, `chef-atelier`, `magasinier`, `resp-qualite` |
| **Test automatisé** | `e2e/tests/phase6-production.spec.ts` — `[D04] … cutting order launched, consumed by lot, declared with scrap, in quarantine and closed with its yield` |
| **Mode d'emploi** | [F07](../fonctionnel/F07-production-planification-elevage.md) |

## Déroulé

| # | Acteur | Action | Résultat attendu / contrôle |
|---|---|---|---|
| 1–2 | `ku-finance`, `cdg` | pré-requis finance | — |
| 3 | `ku-stocks` | import d'un lot de carcasses `CARC-BOV` : 2 pièces, 560 kg | lot disponible |
| 4 | `planificateur` | OF depuis la nomenclature de découpe `DEC-CARC-BOV`, quantité 2, centre de coût `ADM` ; tente de le lancer | OF **Créé** ; lancement refusé (*« … ne peut pas le lancer »*, `P2PR_ORDER_LAUNCH`) |
| 5 | `chef-atelier` | lance l'OF | **Lancé**, composants réservés en FEFO |
| 6 | `magasinier` | consomme le lot (emplacement `CF01-A1-03-1`, 2 pièces, 560 kg) | **En cours** ; entrée 560 kg ; écriture `PRODUCTION_CONSUMPTION` |
| 7 | `chef-atelier` | déclare `FF-BOV` 78 pièces / 390 kg et `OS-BOV` 110 kg ; tente de terminer ; déclare un rebut de 55 kg « Gras et parures non valorisables » ; termine | fin refusée (*« PCI 4 »* : perte non déclarée au-delà de 2 %) puis **Terminé** |
| 8 | `resp-qualite` | recherche les lots de l'OF | lots de sortie en **Quarantaine** |
| 9 | `cdg` | clôture l'OF | **Clôturé** ; rendement **89,286 %** (standard 90 %) ; écart comptabilisé ; OF visible dans *Rendements* |

## Captures

| Étape 1 | Étape 2 | Étape 3 |
|---|---|---|
| ![Pré-requis](../img/demo/D04-01-ku-finance.jpg) | ![Centre de coût](../img/demo/D04-02-cdg.jpg) | ![Lot de carcasses](../img/demo/D04-03-ku-stocks.jpg) |

### Étape 4 — OF créé, lancement refusé à son créateur
![OF créé](../img/demo/D04-04-planificateur.jpg)

### Étape 5 — lancement par le chef d'atelier
![OF lancé](../img/demo/D04-05-chef-atelier.jpg)

### Étape 6 — consommation par lot
![OF en cours](../img/demo/D04-06-magasinier.jpg)

### Étape 7 — déclarations, rebut, fin
![OF terminé](../img/demo/D04-07-chef-atelier.jpg)

### Étape 8 — sorties en quarantaine
![Lots en quarantaine](../img/demo/D04-08-resp-qualite.jpg)

### Étape 9 — clôture et rendement
![OF clôturé](../img/demo/D04-09-cdg.jpg)

## Calcul du rendement

Rendement réel = poids des sorties valorisées / poids entré = (390 + 110) / 560 = **89,286 %** ; les 55 kg de rebut
sont déclarés et motivés ; les 5 kg restants (0,9 %) restent dans la tolérance de perte non déclarée (2 %). Les
coûts sont répartis sur les sorties selon les parts de coût de la nomenclature (coûts joints) ; l'écart au standard
est comptabilisé à la clôture (`PRODUCTION_VARIANCE`).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
