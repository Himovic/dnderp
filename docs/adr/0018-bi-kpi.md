# ADR 0018 — BI, KPI, alertes et connecteur Power BI

- Statut : accepté (phase 10)

## Décisions
1. **SPI `KpiProvider` (plateforme `api`).** Chaque module métier publie ses indicateurs (code, domaine, unité, sens,
   seuils par défaut, axes d'analyse, confidentialité, libellés FR/EN/AR) et les calcule sur **ses propres tables** :
   `value` (période + filtre d'axe), `breakdown` (ventilation par axe) et `details` (documents sources paginés avec une
   colonne `link` qui ouvre le document dans l'interface). Le module `bi` n'accède à aucune table métier : il
   orchestre, historise, alerte, sécurise et exporte. Ajouter un KPI = ajouter une définition dans le module
   propriétaire ; aucun code BI à modifier. Les fournisseurs n'appellent pas `AccessControl` (calcul planifié sans
   utilisateur) : le module BI contrôle les droits.
2. **Paramétrage par société, jamais écrasé.** Les définitions sont copiées dans `bi.kpi` à la première utilisation
   (seuils de vigilance et d'alerte, cible, rôle responsable, actif, confidentiel) ; seules les dimensions suivent le
   code. Toute modification est une **demande** (`bi.kpi_change`, motif obligatoire) appliquée seulement après
   validation par un autre utilisateur (SoD `BI_KPI_CHANGE` : contrôle de gestion ↔ direction / key user finance).
3. **Historisation mensuelle.** Tâche planifiée quotidienne (`erp.bi.snapshot-cron`, mois courant et mois précédent
   les cinq premiers jours) et calcul à la demande ; chaque KPI est calculé dans sa propre transaction (l'échec d'un
   indicateur n'interrompt pas les autres). L'instantané porte la valeur, le niveau (OK / WARN / ALERT / NONE), les
   seuils appliqués, la durée de calcul et une empreinte SHA-256 vérifiable. Un mois **figé** par le contrôle de
   gestion n'est plus recalculable (`BI_SNAPSHOT_FROZEN`) ; un mois non terminé ne peut pas être figé.
4. **Alertes.** Un franchissement de seuil lève une alerte (une par KPI et période), notifiée au rôle responsable du
   KPI (par défaut le contrôle de gestion) avec un lien vers l'analyse ; l'acquittement exige une analyse d'au moins
   10 caractères (`BI_ALERT_COMMENT_REQUIRED`) ; l'alerte se clôture automatiquement au retour à la normale.
5. **Tableaux de bord paramétrables.** `bi.dashboard` / `bi.dashboard_kpi` (DG, finance, commercial, achats, stocks,
   production, qualité, maintenance, RH, DSI), chacun protégé par sa permission de lecture (`bi:<domaine>:read`).
   Un KPI est lisible via un tableau qui le contient ou via `bi:kpi:read`. Les cartes sont servies depuis les
   instantanés (calcul à la volée si le mois n'en a pas encore) ; l'analyse détaillée est calculée en direct.
6. **Confidentialité.** Les KPI confidentiels (masse salariale) exigent `bi:confidential:admin` — action `admin`
   délibérément choisie pour que le joker `*:*:read` de l'administrateur et de l'auditeur ne l'accorde pas. Sans ce
   droit, la carte est masquée (ni valeur ni tendance) et l'analyse est refusée ; le flux BI les exclut.
7. **Exports contrôlés.** Droit `bi:export:create` ; CSV (séparateur `;`, guillemets) avec filigrane (utilisateur,
   date, filtres, mention CONFIDENTIEL, empreinte) ; motif obligatoire pour un KPI confidentiel
   (`BI_EXPORT_PURPOSE_REQUIRED`) ; chaque export est journalisé (`bi.export_log`) et audité.
8. **Connecteur Power BI.** API REST en lecture seule et paginée (`/api/v1/bi/feed/companies/{id}/kpis` et
   `/snapshots?since=` pour un rafraîchissement incrémental), droit `bi:feed:read` (compte technique), documentée dans
   OpenAPI ; vues en étoile `bi.fact_kpi_snapshot`, `bi.dim_kpi`, `bi.dim_period` (voir `docs/bi-data-model.md`).
9. **Performance.** Durée de chaque calcul mesurée et historisée ; règle `BI_KPI_SLOW` (WARN par défaut, seuil
   2000 ms paramétrable) ; index sur (société, KPI, période) et sur les alertes ; tableaux servis depuis les
   instantanés.

## Conséquences
- Les modules ajoutés en phase 11 (interfaces) publient leurs KPI DSI par le même SPI.
- La qualité d'un KPI dépend du module propriétaire : `BiProvidersIT` exécute tous les KPI, axes, filtres et détails de
  tous les modules sur les schémas réels.
