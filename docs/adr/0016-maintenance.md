# ADR 0016 — Maintenance (GMAO)

- Statut : accepté (phase 8)

## Décisions
1. **Rôle « Responsable maintenance » (`MAINTENANCE_MANAGER`).** L'Annexe G ne prévoit que le key user et le
   technicien ; le §8.4 confie la validation (DI → OT, diagnostic, permis HSE, bons des prestataires) à un responsable
   distinct. Rôle ajouté (plateforme V14, realm, utilisateur `resp-maintenance`). Le key user maintenance
   (administrateur GMAO) clôture la valorisation ; la recette appartient à la production (`chef-atelier`).
2. **Arborescence et compteurs.** Équipements en arbre sans limite de profondeur (requête récursive), criticité
   A/B/C historisée dans la piste d'audit ; relevés de compteur monotones (`MNT_COUNTER_DECREASING`).
3. **Préventif.** Plans calendaires (OT générés par une tâche planifiée et à la demande dans l'horizon
   `maintenance.preventive-horizon-days`) ou par compteur (OT généré au relevé qui atteint le seuil). Unicité par
   échéance (`plan_id`, `due_key`) : une échéance ne produit jamais deux OT ; l'échéance suivante est calculée sur le
   calendrier, pas sur la date de réalisation.
4. **Correctif (PCI 0).** DI qualifiée (description, criticité SÉCURITÉ / ARRÊT / DÉGRADÉ, arrêt de l'équipement qui
   démarre le temps d'arrêt) ; transformation en OT par un autre utilisateur que le demandeur
   (`MNT_REQUEST_TO_WORKORDER`), priorité déduite de la criticité.
5. **Permis et consignation (PCI 2).** Obligatoires avant démarrage pour un équipement de criticité A ou marqué
   (`MNT_PERMIT_REQUIRED`) ; le valideur du permis ne peut pas être le seul exécutant (`MNT_PERMIT`).
6. **Pièces de rechange (PCI 3).** Réservées en FEFO à la planification (allocations conservées), sorties uniquement
   par le magasin (`maintenance:issue:create`) contre un OT planifié ou en cours, comptabilisées
   (`MAINTENANCE_CONSUMPTION` : compte paramétré `maintenance.expense-account`, 615, analytique = centre de coût de
   l'équipement). Sous le point de commande, une demande d'achat est proposée via l'API `PurchaseRequisitions`
   (brouillon soumis au workflow achats, une seule ouverte à la fois).
7. **Prestations externes (PCI 1/4).** Au-delà du seuil d'engagement (`MNT_SUBCONTRACT_THRESHOLD`, 500 000 DA),
   une demande d'achat approuvée est obligatoire ; le bon du prestataire est validé par le responsable maintenance,
   jamais par celui qui l'a saisi (`MNT_CONTRACTOR_REPORT`).
8. **Soumission, recette et clôture (PCI 4 à 6).** Heures réelles, compte rendu et pièces soldées obligatoires
   (`MNT_REPORT_INCOMPLETE`) ; la valorisation (heures × `maintenance.labour-rate` + pièces + prestations) est
   figée à la soumission ; recette (essai à vide puis en charge) par la production, jamais par un exécutant
   (`MNT_ACCEPTANCE`), qui remet l'équipement en service et clôt le temps d'arrêt ; clôture avec prestations
   validées (`MNT_VALUATION_INCOMPLETE`) par un autre utilisateur que les exécutants (`MNT_CLOSING`).
9. **Indicateurs (PCI 7).** MTBF, MTTR et disponibilité par équipement à partir des OT correctifs avec arrêt ; %
   préventif réalisé à l'échéance ; coûts par équipement et centre de coût ; charge des techniciens par jour.

## Conséquences
La maintenance n'accède ni aux tables des stocks ni à celles des achats : elle passe par `StockService`, `Ledger` et
`PurchaseRequisitions`. Les seuils (permis, sous-traitance) et taux sont des paramètres par société.
