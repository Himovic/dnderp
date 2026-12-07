# Phase 10 — BI, KPI, alertes, connecteur Power BI

Exigences : BI-137 à BI-148, EXT-0355 à EXT-0399 (DG, finance, commercial, production, WMS, qualité, maintenance, RH,
drill-down, alertes, exports, historisation, sécurité, modèle de données, performance), SCE-036 à SCE-039, D08.
Catalogue de KPI : Annexe H et §4.3 du cahier des charges.

## Architecture
- **SPI plateforme `KpiProvider`** : chaque module métier publie ses KPI (définition par défaut : code, domaine,
  unité, sens, seuils, dimensions, confidentialité) et les calcule sur **ses propres tables** (`value`, `breakdown`
  par dimension, `details` paginés pour le drill-down jusqu'au document). Le module `bi` n'accède à aucune table
  métier : il orchestre, historise, alerte, sécurise et exporte.
- **Module `bi`** (schéma `bi`) :
  - `kpi` : paramétrage par société (seuils d'alerte et de vigilance, cible, fréquence, confidentialité, actif),
    créé depuis les définitions des fournisseurs, jamais écrasé ;
  - `kpi_change` : toute modification de paramétrage est une demande validée par un autre utilisateur (SoD
    `BI_KPI_CHANGE`) ;
  - `dashboard` / `dashboard_kpi` : tableaux de bord paramétrables (DG, finance, commercial, achats, production,
    entrepôt, qualité, maintenance, RH, DSI), droit de lecture par tableau ;
  - `snapshot` : historisation mensuelle (tâche planifiée quotidienne + calcul à la demande), durée de calcul,
    empreinte SHA-256 ; un mois **figé** par le contrôle de gestion n'est plus recalculable (`BI_SNAPSHOT_FROZEN`) ;
  - `alert` : franchissement de seuil → alerte notifiée au rôle responsable, acquittement commenté
    (`BI_ALERT_COMMENT_REQUIRED`), clôture automatique au retour à la normale, historique ;
  - `export_log` : exports contrôlés (droit `bi:export:create`, KPI confidentiels réservés à
    `bi:confidential:admin` avec motif obligatoire `BI_EXPORT_PURPOSE_REQUIRED`), filigrane, empreinte, journal.
- **Connecteur BI / Power BI** : API REST paginée en lecture seule (`/api/v1/bi/feed/...` : KPI, instantanés,
  dimensions ; JSON et CSV), droit `bi:feed:read`, documentée OpenAPI ; vues en étoile `bi.fact_kpi_snapshot`,
  `bi.dim_kpi`, `bi.dim_period` décrites dans `docs/bi-data-model.md`.
- **Performance** : tableaux de bord servis depuis les instantanés (indexés), calcul « live » à la demande ; durée
  de calcul mesurée et historisée, règle `BI_KPI_SLOW` (WARN, seuil paramétré `bi.max-compute-ms`).

## KPI livrés (Annexe H)
| Domaine | KPI |
| --- | --- |
| DG / commercial | CA (client, canal, article, commercial), marge et taux de marge, taux de service, délai commande → livraison, DSO, encours échu par tranche |
| Finance | Trésorerie disponible, délai de clôture |
| Achats | Délai DA → commande, ponctualité fournisseurs |
| Stocks / entrepôt | Valeur du stock, couverture (rotation), stock proche DLC, exactitude d'inventaire, écarts d'inventaire, lignes préparées par heure, préparation à l'heure |
| Production | Volume produit, rendement réel, écart au standard, taux et valeur de rebut, heures d'arrêt |
| Qualité | Nombre et coût des NC, délai de libération des lots |
| Maintenance | % préventif à l'échéance, MTTR, MTBF, disponibilité, coût par équipement |
| RH / paie | Effectif, absentéisme, turnover, réalisation du plan de formation, écarts de compétences, masse salariale (confidentiel) |
| DSI | Tickets P1/P2 ouverts, délai de résolution |

## Contrôles (bloquants, test nominal + test de violation)
| Contrôle | Règle |
| --- | --- |
| Paramétrage des KPI validé par un tiers | SoD `BI_KPI_CHANGE` |
| Historique figé non modifiable | `BI_SNAPSHOT_FROZEN` |
| Acquittement d'alerte justifié | `BI_ALERT_COMMENT_REQUIRED` |
| Export confidentiel motivé et réservé | `BI_EXPORT_PURPOSE_REQUIRED`, permission `bi:confidential:admin` |
| Lecture d'un tableau de bord selon le droit du tableau | permission du tableau (`ACCESS_DENIED`) |

## Tests
`BiIT` (fournisseur de test : paramétrage et validation, instantanés et gel, alertes, exports, flux, performance),
`BiProvidersIT` (app : tous les KPI de tous les modules calculés, ventilés et détaillés sur les données de démo) ; E2E
`phase10-bi` : D08, SCE-036 à SCE-039.
