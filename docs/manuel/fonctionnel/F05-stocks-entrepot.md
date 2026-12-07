---
title: F05 — Stocks, entrepôt (WMS), terminal mobile et étiquettes
version: 1.0
owner: Direction logistique
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F05 — Stocks, entrepôt (WMS), terminal mobile et étiquettes

Menus **Approvisionnement & stocks → Stocks** (onglets *Stock*, *Lots*, *Péremption*, *Transferts*, *Inventaires*,
*Valorisation*, *Réévaluations*) et **Entrepôt** (*Tâches*, *Préparation*, *Étiquettes GS1*, *Terminal mobile*).
Acteurs : magasinier (`magasinier`), chef d'équipe entrepôt (`chef-entrepot`), key user stocks (`ku-stocks`),
qualité (`ku-qualite`, `resp-qualite`), contrôle de gestion (`cdg`).

## 1. Principes

- **Grand livre de stock immuable** : toute variation est un mouvement daté (réception, sortie, transfert, ajustement,
  production…) jamais modifié ni supprimé ; une erreur se corrige par le mouvement inverse.
- Soldes en **double unité** par article × lot × emplacement : pièces, poids réel, quantité réservée.
- **Valorisation au CUMP** (coût unitaire moyen pondéré) par article et société, au poids réel pour les articles à
  poids variable ; chaque mouvement valorisé est **comptabilisé dans la même transaction** → stock et comptabilité
  sont toujours égaux (contrôle de clôture `INV_STOCK_EQUALS_LEDGER`).
- **Lots** : origine (réception, production, abattage, reprise), date de péremption (DLC / DDM), statut qualité
  **Disponible**, **Quarantaine**, **Bloqué**, **Non conforme**. Le statut est **réservé à la qualité**.
- **FEFO** : les sorties allouent d'abord les lots qui périment le plus tôt, hors lots non disponibles, zones de
  quarantaine / NC et emplacements bloqués, avec une durée de vie résiduelle minimale paramétrable.

## 2. Consulter le stock

| Stock par article, lot, emplacement | Lots et statuts |
|---|---|
| ![Stock](../img/ecrans/stk-01-stock.jpg) | ![Lots](../img/ecrans/stk-02-lots.jpg) |

**Fiche lot** (clic sur un lot) : article, origine, péremption, statut, stock par emplacement, **mouvements**
(date, type, sens, pièces, poids, montant, document source, auteur) et **documents aval** (préparations,
expéditions, OF…) — c'est la **traçabilité amont / aval** utilisée en cas de rappel.

![Fiche lot et traçabilité](../img/ecrans/stk-03-lot-detail.jpg)

Actions qualité sur la fiche lot (avec motif) : *Bloquer*, *Valider la libération*, *Non-conformité* :

- l'agent qui a isolé un lot n'en décide pas le sort (`Q2R_ISOLATION_DECISION`) ;
- la libération exige **deux validations qualité distinctes** (`Q2R_RELEASE_DOUBLE_VALIDATION`) : la première
  s'affiche en attente (*« en attente : resp-qualite »*), la seconde libère ;
- la libération est refusée tant qu'une inspection du lot n'est pas acceptée (voir [F08](F08-qualite-chaine-du-froid.md)).

## 3. Péremption

![Péremption](../img/ecrans/stk-04-peremption.jpg)

Lots dont la péremption tombe dans l'horizon choisi (jours restants, article, emplacement, quantité). Une alerte
planifiée prévient les rôles concernés ; la correction d'une date de péremption est à deux personnes
(`INV_EXPIRY_CHANGE`). Les règles de création de lot `INV_LOT_*` imposent une date de péremption pour un article géré
en lots avec durée de vie.

## 4. Transferts

![Transferts](../img/ecrans/stk-05-transferts.jpg)

Transfert entre emplacements ou entre sites : dépôt d'origine, emplacement de destination, article, lot, quantités,
véhicule ; statuts **Expédié** → **En transit** → **Reçu**. Les pertes en transit sont constatées et comptabilisées
(`INVENTORY_ADJUSTMENT`).

## 5. Inventaires

![Inventaires](../img/ecrans/stk-06-inventaires.jpg)

1. *Ouvrir l'inventaire* : dépôt, zone, type (**tournant** ou **annuel**), option **à l'aveugle** ; les quantités
   théoriques sont figées à l'ouverture.
2. Les compteurs saisissent les quantités comptées (écran ou terminal mobile) ; à l'aveugle, ils ne voient pas le
   théorique.
3. La **validation** est faite par un autre utilisateur que l'organisateur et les compteurs (`INV_ADJUSTMENT`) —
   au-delà du seuil de valeur `INV_ADJUSTMENT_VALUE`, par la direction ; le valideur voit théorique, compté et écart.
4. Les écarts sont ajustés et comptabilisés (`INVENTORY_ADJUSTMENT`, avec centre de coût). Un inventaire tournant peut
   laisser des lignes non comptées (non ajustées) ; l'annuel exige toutes les lignes.

![Inventaire validé avec écart](../img/ecrans/stk-07-inventaire-detail.jpg)

## 6. Valorisation et réévaluations

| Valorisation | Réévaluations et valorisations datées |
|---|---|
| ![Valorisation](../img/ecrans/stk-08-valorisation.jpg) | ![Réévaluations](../img/ecrans/stk-09-reevaluations.jpg) |

- *Valorisation* : valeur totale du stock, comparaison avec les comptes de stock (écart), détail par article
  (pièces, poids, base de valorisation, CUMP, montant) ; chaque changement de CUMP est historisé.
- *Réévaluations* : demande motivée de nouveau coût unitaire, validée par un autre utilisateur
  (`INV_REVALUATION`, écart comptabilisé `INV_REVALUATION_VARIANCE`) ; **valorisation datée** rapprochée des comptes
  de stock (`INV_VALUATION_RECONCILED`).
- Le rebut au-delà du seuil `INV_SCRAP_THRESHOLD` est réservé à la direction.

## 7. Entrepôt (WMS)

### 7.1 Tâches

![Tâches de rangement et de préparation](../img/ecrans/wms-01-taches.jpg)

Les réceptions génèrent des **tâches de rangement** selon des règles paramétrables (condition de stockage → zones) ;
le magasinier scanne l'emplacement de destination et *Confirme*. Les tâches de préparation suivent la même logique.

### 7.2 Préparation guidée par scan

![Listes de préparation](../img/ecrans/wms-02-preparations.jpg)

1. Une liste de préparation naît d'une commande client confirmée (ou manuellement : client / destination, article,
   quantité, quai) ; l'**allocation FEFO** est faite par le système (personne ne choisit le lot).
2. Pour chaque ligne, le magasinier **scanne l'emplacement et le lot**, saisit pièces et poids réel, puis *Prélever* :
   un lot différent du lot alloué est refusé (*« Mauvais lot »*, `WMS_WRONG_LOT`) ; un lot bloqué n'est jamais
   alloué. Statut **Préparée**.
3. **Contrôle final à l'aveugle** par le chef d'équipe : les quantités préparées sont masquées (`•••`), il recompte ;
   un écart bloque (*« Contrôle final »*), le bon comptage passe → **Contrôlée**.
4. *Expédier* (centre de coût) → **Expédiée** : sortie de stock et écriture `GOODS_ISSUE` au CUMP ; le bon de
   livraison est créé côté ventes. Le cross-docking (réception directement vers le quai d'expédition) est supporté.

![Préparation : scan des lots alloués](../img/ecrans/wms-03-preparation-detail.jpg)

### 7.3 Étiquettes GS1-128

![Étiquettes GS1](../img/ecrans/wms-04-etiquettes.jpg)

Lot, pièces, poids net → *Imprimer* : numéro **SSCC** (18 chiffres, clé modulo 10, préfixe entreprise GS1
paramétré) et chaîne GS1-128 : (00) SSCC, (17) péremption, (3103) poids net en kg à 3 décimales, (240) code article,
(10) lot. Sorties **ZPL** (imprimantes thermiques Zebra) et **PDF**.

### 7.4 Terminal mobile

<img src="../img/ecrans/wms-05-mobile.jpg" alt="Terminal mobile" width="300" />

Écran **Entrepôt → Terminal mobile** (PWA, téléphone ou terminal durci) : modes *Inventaire* et *Rangement*, champs
« Scanner l'emplacement » / « Scanner le lot » (douchette en émulation clavier ou **caméra**), pièces et poids réel.
**Hors ligne**, les opérations sont mises en file locale (« n opération(s) en attente ») et *Synchronisées* au retour
du réseau ; l'API les applique une seule fois (référence client unique).

## 8. Reprise du stock initial

**Administration → Imports**, type `inventory.opening-stock` (key user stocks) : colonnes `item_code`,
`lot_number`, `expiry_date`, `location_code`, `qty_primary`, `qty_secondary`, `unit_cost`. Simulation, puis import :
mouvements de reprise et écriture `INVENTORY_OPENING` contre le compte paramétré.

## 9. Contrôles du domaine

| Code | Contrôle |
|---|---|
| `INV_FEFO_OVERRIDE` | sortie d'un lot alors qu'un lot plus ancien est disponible (hors réservation) |
| `WMS_WRONG_LOT` | lot scanné différent du lot alloué |
| `Q2R_RELEASE_DOUBLE_VALIDATION`, `Q2R_ISOLATION_DECISION` | libération à deux, l'isolateur ne décide pas |
| `INV_ADJUSTMENT`, `INV_ADJUSTMENT_VALUE` | validation des écarts d'inventaire par un tiers, seuil direction |
| `INV_STOCK_EQUALS_LEDGER` | stock valorisé = comptes de stock à la clôture |
| `INV_EXPIRY_CHANGE`, `INV_REVALUATION` | changement de péremption et réévaluation à deux personnes |

Démonstration pas à pas : [D03 — stocks et traçabilité](../demonstrations/D03-stocks-tracabilite.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
