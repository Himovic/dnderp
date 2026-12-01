# Démonstration D03 — Traçabilité d'un lot

Objectif : partir d'un lot et retrouver son origine, ses mouvements, ses clients et les documents associés ;
montrer au passage les contrôles bloquants du stock (lot bloqué, double validation qualité, FEFO, contrôle
final avant expédition). Scénario automatisé : `e2e/tests/phase4-inventory.spec.ts` (`[D03]`).

Mot de passe des comptes de démonstration : `DemoErp2026!` (démo uniquement).

| # | Compte | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `ku-stocks` | Administration › Imports | Type `inventory.opening-stock`, simulation décochée, fichier CSV (article, lot, DLC, emplacement, pièces, poids, coût) | Reprise du stock initial comptabilisée (`INVENTORY_OPENING`), import idempotent |
| 2 | `ku-stocks` | Stocks › Péremption | Lots expirant sous 7 jours (paramètre `inventory.expiry-alert-days`) | SCE-016 |
| 3 | `ku-qualite` | Stocks › Lots › lot | Motif puis « Bloquer » ; tenter « Valider la libération » | SCE-015 ; refus `Q2R_ISOLATION_DECISION` |
| 4 | `resp-qualite` | même lot | « Valider la libération » deux fois | 1re validation enregistrée ; 2e refusée (`Q2R_RELEASE_DOUBLE_VALIDATION`) |
| 5 | `magasinier` | Entrepôt › Préparation | Liste FF-BOV × 2 ; scanner emplacement + lot bloqué, puis le lot alloué, quantité et poids | Lot bloqué jamais alloué ; `WMS_WRONG_LOT` ; SCE-018/019 |
| 6 | `chef-entrepot` | même liste | Contrôle à l'aveugle (quantités préparées masquées) avec un écart, puis juste ; CC `ADM` ; « Expédier » | `WMS_CONTROL_MISMATCH`, SoD `O2C_PICKING_CONTROL`, `GOODS_ISSUE` ; SCE-020 |
| 7 | `chef-entrepot` | Entrepôt › Étiquettes GS1 | Lot, pièces, poids net → « Imprimer », télécharger ZPL/PDF | SSCC GS1-128 |
| 8 | `resp-qualite` | Stocks › Lots › lot expédié | Origine, mouvements (réception, statut, sortie), documents aval (liste de préparation) | D03 |

Variante inventaire (SCE-014) : `magasinier` ouvre un inventaire tournant à l'aveugle (Stocks › Inventaires),
saisit les quantités comptées ; sa tentative de validation est refusée ; `cdg` voit les écarts et valide
(écriture `INVENTORY_ADJUSTMENT` sur le centre de coût). Terminal mobile : Entrepôt › Terminal mobile
(file d'attente hors ligne synchronisée au retour du réseau, SCE-022).
