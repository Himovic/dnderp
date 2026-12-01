# Démonstration D06 — OT préventif : réserver une pièce, intervenir, clôturer et analyser le coût

Scénario automatisé : `e2e/tests/phase8-maintenance.spec.ts` (`[D06]`, `[SCE-031]`). Mot de passe des comptes de
démonstration : `DemoErp2026!` (démo uniquement).

| # | Compte | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `ku-stocks` | Administration › Imports | Stock initial PDR-LAME (5 lames à 4 500 DA, SEC-R6-18) | Pièce de rechange en stock |
| 2 | `technicien` | Maintenance › Équipements › SCIE-01 | Relevé du compteur d'heures au-delà de 500 h | SCE-030 : OT préventif « Révision moteur » généré (une fois par échéance) |
| 3 | `resp-maintenance` | Maintenance › OT › OT créé | Pièce PDR-LAME × 1, technicien, « Planifier et réserver » ; permis PT-… + consignation | Réservation FEFO (SCE-032) ; PCI 2 (équipement critique A) |
| 4 | `technicien` | même OT | « Démarrer » ; tentative de sortie de la pièce | PCI 3 : pas de libre-service magasin |
| 5 | `magasinier` | même OT | Sortie de 1 pièce | Sortie sur OT valide, comptabilisée en 615 (centre de coût de l'équipement) |
| 6 | `technicien` | même OT | 3,5 h, compte rendu, « Soumettre » | PCI 4 ; valorisation figée : 3,5 × 1 200 + 4 500 = 8 700 DA |
| 7 | `chef-atelier` | même OT | Essais à vide et en charge, « Prononcer la recette » | PCI 5 : recette par la production, consignation levée |
| 8 | `ku-maintenance` | même OT | « Clôturer » | PCI 6 : clôture par l'administrateur GMAO |
| 9 | `cdg` | Maintenance › Tableau de bord | Coûts du mois par équipement, MTBF / MTTR | PCI 7 |

Variante corrective (SCE-031) : `chef-atelier` crée une DI « Arrêt production » sur COMP-CF02 (équipement à
l'arrêt) ; `resp-maintenance` la transforme en OT, diagnostique avec l'historique, planifie ; `technicien` répare et
soumet ; `chef-atelier` réceptionne : l'équipement repasse en service et le temps d'arrêt alimente le MTTR.
