---
title: F07 — Production, planification et bétail vif
version: 1.0
owner: Direction industrielle
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F07 — Production, planification et bétail vif

Groupe **Opérations** : *Production* (onglets *Ordres de fabrication*, *Nomenclatures*, *Rendements*, *Balances*),
*Planification*, et **Commerce → Bétail vif**. Acteurs : planificateur (`planificateur`), chef d'atelier
(`chef-atelier`), magasinier (`magasinier`), qualité (`resp-qualite`), contrôle de gestion (`cdg`), acheteur
(`acheteur`), commercial (prévisions).

## 1. Nomenclatures de découpe

![Nomenclatures](../img/ecrans/pro-03-nomenclatures.jpg)

- Une nomenclature de **découpe (inversée)** part d'une entrée (ex. carcasse bovine `CARC-BOV`) et décrit les
  sorties : lignes `INPUT`, `OUTPUT` (découpes), `BYPRODUCT` (os, abats), `WASTE`, chacune avec un **ratio de poids
  standard** et une **part de coût** (coûts joints). Le rendement standard = somme des ratios des sorties valorisées.
- Les nomenclatures d'**assemblage** (composants → produit) sont gérées de la même façon, sans limite de niveaux ;
  une nomenclature cyclique est refusée (`PLN_BOM_CYCLE`).
- Une nomenclature est validée par un **autre utilisateur** que son auteur (`P2PR_BOM_APPROVAL`) ; elle est figée sur
  l'OF à sa création (la production ne modifie pas les ratios).

## 2. Ordres de fabrication (OF)

![Ordres de fabrication](../img/ecrans/pro-01-ordres.jpg)

| Étape | Acteur | Ce que fait l'ERP |
|---|---|---|
| **Créer** (nomenclature validée, quantité, centre de coût, sous-traitant éventuel) | planificateur | OF **Créé**, nomenclature figée |
| **Lancer** | chef d'atelier (jamais le créateur : `P2PR_ORDER_LAUNCH`) | réservation FEFO des composants ; manquant critique → refus (`PRD_MISSING_COMPONENTS`) ; OF **Lancé** |
| **Consommer** (lot, emplacement, pièces, poids réel) | magasinier | sortie de stock, débit de l'encours (`PRODUCTION_CONSUMPTION`) ; OF **En cours** |
| **Déclarer** (article de sortie, pièces, poids ; rebut avec motif) | chef d'atelier | lot de sortie `<OF>-<n>` créé en **quarantaine**, valorisé par coûts joints (`PRODUCTION_OUTPUT`) |
| **Terminer** | chef d'atelier | refus si la perte non déclarée dépasse la tolérance (`PRD_UNDECLARED_LOSS`, 2 %) : *« PCI 4 »* |
| **Clôturer** | contrôle de gestion | rendement réel = poids sortis / poids entrés ; écart de coût comptabilisé (`PRODUCTION_VARIANCE`) ; OF **Clôturé** |

![OF clôturé : entrées, sorties, rebuts, rendement 89,286 % / 90 %, écart](../img/ecrans/pro-02-ordre-detail.jpg)

Le bandeau de l'OF résume **entrée**, **sorties**, **rebuts**, **rendement réel / standard** et **écart** ; les
tableaux détaillent composants et sorties (prévu, ratio, réalisé, montant), consommations par lot et déclarations.
Les sorties restent en quarantaine jusqu'à leur **libération qualité** (double validation, [F08](F08-qualite-chaine-du-froid.md)).

**Sous-traitance** : un OF peut désigner un sous-traitant (fournisseur validé) : mêmes contrôles, composants sortis
vers le sous-traitant, prestation constatée en encours (`PRODUCTION_SUBCONTRACT`, 408) au fil des retours.

## 3. Rendements

![Rendements](../img/ecrans/pro-04-rendements.jpg)

Rendement réel contre standard par OF clôturé (entrées, sorties, rendement, standard, écart en points, écart de
coût) ; alimenté dans le tableau de bord BI « Production » (`PRD_YIELD`, `PRD_YIELD_GAP`).

## 4. Balances connectées

![Balances](../img/ecrans/pro-05-balances.jpg)

Balances déclarées (code, portée en kg, date d'étalonnage, passerelle) ; les pesées stables reçues de la passerelle
s'utilisent une seule fois dans une consommation ou une déclaration (le poids net remplace la saisie). Une balance
dont l'étalonnage est échu refuse les pesées (`PRD_SCALE_CALIBRATION_OVERDUE`) ; la règle
`PRD_SCALE_READING_REQUIRED` (désactivée par défaut) peut interdire la saisie manuelle du poids.

## 5. Planification (PDP / CBN)

![Planification](../img/ecrans/pla-01-planification.jpg)

1. **Prévisions de ventes** par article et mois (commerciaux) ; des prévisions trop anciennes alertent
   (`PLN_FORECAST_STALE`).
2. *Calculer les besoins* (planificateur) : besoins nets = prévisions + **demande ferme** des commandes clients −
   stock disponible − OF ouverts, niveau par niveau (code de bas niveau) ; propositions d'ordres **FAB** (nomenclature
   active) ou **ACHAT** (notification des acheteurs). Statut **Proposé**.
3. **Charge / capacité** par poste de charge et par jour ; une surcharge refuse la validation sauf **dérogation
   motivée** (`PLN_CAPACITY_EXCEEDED`).
4. *Valider* → OF créés depuis le plan ; *Ordonnancement* à capacité finie replanifie les OF.

## 6. Bétail vif et abattage

![Bétail vif](../img/ecrans/elv-01-elevage.jpg)

1. **Achat** (acheteur) : fournisseur / éleveur, **certificat sanitaire** (obligatoire), prix au kg vif, boucles et
   poids vifs (`DZ…A:470, DZ…B:505`). Chaque boucle est unique par société (`LIV_TAG_DUPLICATE`) ; valeur portée au
   compte de cheptel (`LIVESTOCK_PURCHASE`).
2. **Inspection ante-mortem** (vétérinaire / qualité) : *Apte* ou inapte par animal.
3. **Abattage** (chef d'atelier) : sélectionner les animaux aptes inspectés depuis moins du délai paramétré
   (`LIV_ANTE_MORTEM_REQUIRED`), saisir les poids carcasse, article carcasse → **lot de carcasses** en quarantaine,
   **rendement carcasse** (ex. 55,692 %), transfert de valeur du cheptel au stock (`LIVESTOCK_TRANSFER`). Chaque
   carcasse reste traçable jusqu'à la boucle de l'animal.
4. Mortalité (`LIVESTOCK_LOSS`) et ventes de vif (`LIVESTOCK_SALE`, refusées pendant un délai d'attente après
   traitement) sont comptabilisées.

## 7. Contrôles du domaine

| Code | Contrôle |
|---|---|
| `P2PR_BOM_APPROVAL` | nomenclature validée par un autre utilisateur |
| `P2PR_ORDER_LAUNCH` | le créateur de l'OF ne le lance pas |
| `PRD_MISSING_COMPONENTS` | lancement refusé si composant critique manquant |
| `PRD_UNDECLARED_LOSS` | fin d'OF refusée au-delà de la perte tolérée |
| `PLN_CAPACITY_EXCEEDED` | surcharge refusée sans dérogation motivée |
| `LIV_ANTE_MORTEM_REQUIRED`, `LIV_TAG_DUPLICATE` | abattage d'animaux inspectés aptes, boucle unique |

Démonstrations : [D04 — production](../demonstrations/D04-production.md) et
[D12](../demonstrations/D12-scenarios-complementaires.md) (CBN, abattage).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
