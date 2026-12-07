---
title: F11 — Pilotage et BI
version: 1.0
owner: Contrôle de gestion
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F11 — Pilotage et BI (tableaux de bord, indicateurs, alertes, exports)

Menu **Pilotage & intégration → Pilotage & BI** : onglets *Tableaux de bord*, *Alertes*, *Paramétrage des KPI*,
*Exports*. Acteurs : direction générale (`direction`), contrôle de gestion (`cdg`, administrateur des KPI), DAF /
key user finance (`daf`, `ku-finance`, valideurs des changements), responsables de domaine (destinataires des
alertes). L'architecture (calcul par les modules, instantanés, flux Power BI) est décrite en
[T09](../technique/T09-bi-ia.md) ; le catalogue complet des indicateurs est en [annexe A7](../annexes/A7-indicateurs.md).

## 1. Tableaux de bord

![Tableaux de bord](../img/ecrans/bi-01-tableaux-de-bord.jpg)

- En tête : **Mois** analysé (sélecteur), *Recalculer le mois* et *Figer le mois* (contrôle de gestion).
- Une puce par tableau de bord **autorisé** pour l'utilisateur : *Direction générale*, *Finance*, *Commercial*,
  *Achats*, *Stocks et entrepôt*, *Production*, *Qualité*, *Maintenance*, *Ressources humaines*, *DSI*. Chaque tableau
  exige son propre droit (`bi:dg:read`, `bi:finance:read`…) : un utilisateur ne voit que les tableaux de son métier.
- Chaque **carte** affiche : libellé, valeur du mois dans son unité (DZD, %, jours, heures, nombre, kg), **tendance
  sur 12 mois** (courbe), niveau (**Conforme** en vert, **Vigilance** en orange, **Alerte** en rouge, *Non calculé*
  quand la source n'a pas encore de données), seuils de vigilance et d'alerte.
- Un clic sur la carte ouvre l'**analyse** de l'indicateur (§ 3).

## 2. Tableaux par domaine

| Tableau | Exemples d'indicateurs | Capture |
|---|---|---|
| Direction générale | chiffre d'affaires net, taux de marge, valeur du stock, taux de service, trésorerie disponible, rendement matière, NC déclarées, préventif à l'échéance, effectif | ![DG](../img/ecrans/bi-02-tdb-dg.jpg) |
| Finance | trésorerie disponible, DSO, encours clients échu, délai de clôture mensuelle, marge brute | ![Finance](../img/ecrans/bi-03-tdb-finance.jpg) |
| Commercial | chiffre d'affaires, marge brute, taux de marge, taux de service, délai commande → livraison, encours échu | ![Commercial](../img/ecrans/bi-04-tdb-sales.jpg) |
| Achats | délai demande d'achat → commande, ponctualité des fournisseurs, achats facturés | ![Achats](../img/ecrans/bi-05-tdb-purchasing.jpg) |
| Stocks et entrepôt | valeur du stock, couverture (rotation), stock proche DLC, exactitude d'inventaire, écarts d'inventaire valorisés, lignes préparées par heure, préparations expédiées à l'heure | ![WMS](../img/ecrans/bi-06-tdb-wms.jpg) |
| Production | rendement réel, écart de rendement, arrêts, OF | ![Production](../img/ecrans/bi-07-tdb-production.jpg) |
| Qualité | taux de conformité, NC ouvertes, CAPA, écarts HACCP | ![Qualité](../img/ecrans/bi-08-tdb-quality.jpg) |
| Maintenance | préventif à l'échéance, MTTR, MTBF, disponibilité, coûts | ![Maintenance](../img/ecrans/bi-09-tdb-maintenance.jpg) |
| Ressources humaines | effectif, absentéisme, turnover, écarts de compétences, réalisation du plan de formation ; masse salariale (**confidentielle**) | ![RH](../img/ecrans/bi-10-tdb-hr.jpg) |
| DSI | incidents P1/P2 déclarés, délai de résolution, taux d'erreur des interfaces, messages échangés | ![DSI](../img/ecrans/bi-11-tdb-dsi.jpg) |

La composition d'un tableau (indicateurs, ordre, axe d'analyse par défaut) est paramétrable par le contrôle de
gestion (`PUT /api/v1/bi/dashboards/{code}/cards`, motivé et audité).

## 3. Analyse d'un indicateur et forage jusqu'au document

![Analyse d'un KPI](../img/ecrans/bi-12-kpi-detail.jpg)

1. **Période** : du / au (par défaut le mois choisi) ; **axe d'analyse** propre à l'indicateur (client, canal,
   famille, site, fournisseur, équipement, unité…) — un axe inconnu est refusé (`BI_DIMENSION_UNKNOWN`).
2. La page présente la valeur, la courbe des 12 derniers mois, la **ventilation** par l'axe choisi (barres) et la
   **liste paginée des documents sources** (factures, BL, OF, inventaires…).
3. Un clic sur une barre filtre les documents ; un clic sur un document ouvre la pièce dans son module.
4. *Exporter* produit un **CSV filigrané** (utilisateur, date, empreinte) ; pour un indicateur confidentiel, le
   **motif** est obligatoire (`BI_EXPORT_PURPOSE_REQUIRED`). Chaque export est journalisé (§ 6).

## 4. Historisation mensuelle

- Les valeurs sont calculées **chaque jour** pour le mois courant (et le mois précédent pendant les 5 premiers jours)
  et stockées en **instantanés** (valeur, niveau, seuils appliqués, durée, empreinte). *Recalculer le mois* relance
  le calcul à la demande.
- *Figer le mois* (contrôle de gestion) verrouille les instantanés d'un mois **terminé** : ils ne sont plus
  recalculés (`BI_SNAPSHOT_FROZEN`, `BI_MONTH_NOT_ENDED`). La vérification des empreintes prouve qu'aucun instantané
  figé n'a été modifié.
- Les analyses de ventes sont **rapprochées** de la classe 70 avant le gel (`SAL_ANALYSIS_RECONCILED`).

## 5. Alertes

![Alertes](../img/ecrans/bi-13-alertes.jpg)

- Un franchissement du seuil d'alerte crée **une** alerte par indicateur et par période (indicateur, période, niveau,
  valeur, seuil, date de levée), notifiée au **rôle responsable** avec un lien vers l'analyse.
- *Acquitter* exige une **analyse et des actions** d'au moins 10 caractères (`BI_ALERT_COMMENT_REQUIRED`) ; l'alerte
  se **clôt automatiquement** au retour à la normale. Filtre : ouvertes, acquittées, clôturées.

## 6. Paramétrage des KPI (quatre yeux)

![Paramétrage des KPI](../img/ecrans/bi-14-parametres.jpg)

- Tableau des indicateurs de la société : code, libellé, domaine, **vigilance**, **alerte**, **cible**, **rôle
  responsable**, **actif**, **confidentiel**.
- Le crayon ouvre une **demande de changement** (nouvelles valeurs + **motif** obligatoire,
  `BI_CHANGE_REASON_REQUIRED`) ; la demande n'est appliquée qu'après **validation par un autre utilisateur**
  (direction ou key user finance) — l'auteur ne peut pas valider sa propre demande (`BI_KPI_CHANGE`). Les demandes
  apparaissent aussi dans *À valider*.
- Les propositions de cible de l'assistant IA (prévisions acceptées) passent par la même demande
  ([F12](F12-integration-ia.md)).

## 7. Exports et confidentialité

![Journal des exports](../img/ecrans/bi-15-exports.jpg)

- Journal : exporté le, par, indicateur, contenu (valeurs, ventilation, documents sources), filtres, nombre de
  lignes, confidentiel, motif, **empreinte** du fichier.
- Les indicateurs **confidentiels** (masse salariale) exigent le droit `bi:confidential:admin`, qui n'est **pas**
  accordé par un droit global de lecture ; sans lui la carte est masquée et l'analyse refusée. Ils sont exclus du
  flux Power BI.

## 8. Outils BI externes (Power BI)

Un compte technique (client API de permission `bi:feed:read`) lit le catalogue et les instantanés
(`/api/v1/bi/feed/...`, rafraîchissement incrémental `since=`) ou les vues en étoile `bi.fact_kpi_snapshot`,
`bi.dim_kpi`, `bi.dim_period` ([modèle de données BI](../../bi-data-model.md)).

## 9. Contrôles du domaine

| Code | Contrôle |
|---|---|
| `BI_KPI_CHANGE` | seuils, cible, responsable, confidentialité modifiés à quatre yeux |
| `BI_ALERT_COMMENT_REQUIRED` | acquittement d'une alerte motivé |
| `BI_EXPORT_PURPOSE_REQUIRED` | export d'un indicateur confidentiel motivé |
| `BI_SNAPSHOT_FROZEN`, `BI_MONTH_NOT_ENDED` | mois figés intangibles, gel d'un mois terminé seulement |
| `BI_KPI_SLOW` | calcul lent signalé (performance) |

Démonstration : [D08 — pilotage et BI](../demonstrations/D08-pilotage-bi.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
