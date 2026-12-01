# ADR 0014 — Production, planification et bétail vif

- Statut : accepté (phase 6)

## Décisions
1. **Rôle « Chef d'atelier » (`PRODUCTION_LEAD`).** L'Annexe G ne prévoit pas de rôle qui lance les OF et déclare la
   production sans pouvoir créer l'OF ni valider la nomenclature. Le rôle est ajouté (migration plateforme V11, realm
   généré) ; le planificateur crée l'OF, le chef d'atelier le lance (`P2PR_ORDER_LAUNCH`, créateur ≠ lanceur), le
   magasinier sort les lots, le contrôle de gestion clôture (`production:costing:validate`).
2. **Nomenclatures de découpe (inversées).** Une nomenclature porte des lignes `INPUT`, `OUTPUT`, `BYPRODUCT` et
   `WASTE` avec un ratio de poids standard et une part de coût (coûts joints). Elle est validée par un autre
   utilisateur que son auteur (`P2PR_BOM_APPROVAL`) et figée sur l'OF à sa création : la production ne modifie pas les
   ratios (PCI 4). Le rendement standard est la somme des ratios des sorties valorisées.
3. **Lancement (PCI 2–3).** Le lancement réserve les composants en FEFO via `StockService.reserve` ; un manquant
   critique refuse le lancement (`PRD_MISSING_COMPONENTS`). La consommation se fait par lot et poids réel, débite le
   stock et crédite l'encours (`PRODUCTION_CONSUMPTION`, compte d'encours paramétré `production.wip-account`, 33 par
   défaut).
4. **Déclarations et coûts joints (PCI 4–5).** Chaque sortie crée un lot `QUARANTINE` (numéro `<OF>-<n>`) libéré par
   la qualité (double validation, phase 4). La valeur d'une sortie = valeur consommée × part de coût × poids déclaré /
   poids standard attendu (`PRODUCTION_OUTPUT`). La fin d'OF exige que la perte non déclarée (entrée − sorties −
   rebuts) reste sous la tolérance de la règle `PRD_UNDECLARED_LOSS` (2 % par défaut, paramétrable par société).
5. **Clôture financière (PCI 6).** Le contrôle de gestion clôture l'OF : rendement réel = poids sortis / poids entrés,
   écart = valeur consommée − valeur produite, comptabilisé (`PRODUCTION_VARIANCE`) avec le centre de coût de l'OF.
6. **Planification.** Le CBN est à un niveau (besoins nets = prévisions + demande ouverte des ventes − stock disponible
   − OF ouverts), proposant des ordres FAB (nomenclature active) ou ACHAT (notification des acheteurs). Le
   planificateur valide ; une charge au-delà de la capacité d'un poste refuse la validation sauf dérogation motivée
   (`PLN_CAPACITY_EXCEEDED`). Des prévisions plus anciennes que `planning.forecast-max-age-days` alertent
   (`PLN_FORECAST_STALE`, WARN). L'ordonnancement à capacité finie replanifie les OF via `ProductionPlans.reschedule`.
7. **Bétail vif.** Les animaux sont identifiés par boucle unique par société (`LIV_TAG_DUPLICATE`) ; l'achat exige un
   certificat sanitaire et alimente le compte de cheptel paramétré (`livestock.account`, 37 par défaut,
   `LIVESTOCK_PURCHASE`). L'abattage n'accepte que des animaux inspectés aptes depuis moins de
   `livestock.ante-mortem-hours` (`LIV_ANTE_MORTEM_REQUIRED`) ; il crée un lot de carcasses en quarantaine et transfère
   la valeur du cheptel au stock (`LIVESTOCK_TRANSFER`). Mortalité (`LIVESTOCK_LOSS`) et ventes de vif
   (`LIVESTOCK_SALE`, refusées pendant un délai d'attente de traitement) sont comptabilisées.

8. **CBN multi-niveaux.** Les articles sont planifiés par code de bas niveau (utilisation la plus profonde dans une
   nomenclature d'assemblage active) : la demande dépendante de tous les parents est connue avant de calculer le besoin
   net d'un composant. Pas de limite de profondeur ; une nomenclature cyclique est refusée (`PLN_BOM_CYCLE`).
9. **Sous-traitance (PRO-097).** Un OF de sous-traitance reprend la nomenclature figée et les contrôles d'un OF interne
   (lancement par un autre utilisateur, réservation FEFO) ; le sous-traitant est un fournisseur validé ; les
   composants lui sont sortis par lot ; la prestation convenue (prix × quantité planifiée) est constatée en encours
   au fil des retours (`PRODUCTION_SUBCONTRACT`, crédit du compte paramétré `production.subcontract-accrual-account`,
   408 par défaut, avec le tiers) et incorporée au coût des sorties. La facture du sous-traitant solde le 408.
10. **Balances connectées.** Une passerelle enregistre des pesées stables, dans la portée de la balance ; une pesée
   ne sert qu'une fois (consommation ou déclaration) et son poids net remplace le poids saisi. Une balance dont
   l'étalonnage est échu refuse les pesées (`PRD_SCALE_CALIBRATION_OVERDUE`, étalonnage enregistré par la qualité,
   Q2R PCI 0). La règle `PRD_SCALE_READING_REQUIRED` (OFF par défaut) interdit, par société, le poids saisi à la main.

## Conséquences
Toutes les écritures passent par des schémas paramétrés (migration finance V7) ; aucun compte n'est codé en dur.
L'API `ProductionPlans` (nomenclature active, OF ouverts, replanification, création depuis le plan) découple la
planification de la production ; `SalesOrders.openDemand` fournit la demande ferme.
