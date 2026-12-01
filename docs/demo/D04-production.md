# Démonstration D04 — OF de découpe, du lancement à la clôture

Objectif : dérouler un ordre de découpe d'une carcasse bovine (nomenclature inversée), du lancement contrôlé à la
clôture financière avec rendement et écart, en montrant les contrôles P2Pr bloquants. Scénario automatisé :
`e2e/tests/phase6-production.spec.ts` (`[D04]`).

Mot de passe des comptes de démonstration : `DemoErp2026!` (démo uniquement).

| # | Compte | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `ku-stocks` | Administration › Imports | `inventory.opening-stock` : CARC-BOV, 2 carcasses, 560 kg, CF01-A1-03-1 | Stock disponible pour l'OF |
| 2 | `planificateur` | Production › Ordres | Nomenclature `DEC-CARC-BOV`, quantité 2, centre de coût `ADM`, « Nouveau » ; tenter « Lancer » | SCE-023 ; refus SoD `P2PR_ORDER_LAUNCH` (créateur ≠ lanceur) |
| 3 | `chef-atelier` | même OF | « Lancer » | Réservation FEFO des carcasses ; `PRD_MISSING_COMPONENTS` si manquant (PCI 2) |
| 4 | `magasinier` | même OF | Lot, emplacement, 2 pièces, 560 kg → « Consommer » | Sortie par lot pesée (PCI 3), encours `PRODUCTION_CONSUMPTION` |
| 5 | `chef-atelier` | même OF | Déclarer FF-BOV 78 / 390 kg, OS-BOV 110 kg ; « Terminer » | Refus `PRD_UNDECLARED_LOSS` (PCI 4) tant que le rebut n'est pas déclaré |
| 6 | `chef-atelier` | même OF | Rebut 55 kg motivé ; « Terminer » | SCE-024 ; perte résiduelle 5 kg (< 2 %) |
| 7 | `resp-qualite` | Stocks › Lots | Recherche du numéro d'OF | Lots produits en quarantaine (PCI 5), libération à double validation |
| 8 | `cdg` | même OF › « Clôturer » ; Production › Rendements | Rendement 89,286 % vs standard 90 %, écart comptabilisé | SCE-026 ; `PRODUCTION_VARIANCE` (PCI 6) |
| 9 | `resp-qualite` | Stocks › Lots › lot produit | Origine : lot de carcasses consommé (généalogie) | Traçabilité amont/aval |

Variantes : planification (`commercial` saisit une prévision HACHE-BOV, `planificateur` lance le CBN, valide avec une
dérogation motivée si la charge dépasse la capacité) ; bétail vif (`acheteur` achète des animaux bouclés avec
certificat sanitaire, `resp-qualite` les déclare aptes, `chef-atelier` les abat en un lot de carcasses avec le
rendement carcasse — un animal non inspecté est refusé, `LIV_ANTE_MORTEM_REQUIRED`).
