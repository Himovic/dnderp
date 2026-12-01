# Démonstration D05 — Bloquer un lot, contrôler, NC, CAPA et libérer

Objectif : dérouler le cycle Q2R complet sur un lot de viande fraîche, en montrant les contrôles bloquants (PCI 0 à 6).
Scénario automatisé : `e2e/tests/phase7-quality.spec.ts` (`[D05]`).

Mot de passe des comptes de démonstration : `DemoErp2026!` (démo uniquement).

| # | Compte | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `ku-stocks` | Administration › Imports | Stock initial FF-BOV (lot, DLC, CF01-A1-05-1) | Lot disponible |
| 2 | `ku-qualite` | Stocks › Lots › lot | Motif puis « Bloquer » | Lot retiré des allocations |
| 3 | `technicien-cq` | Qualité › Inspections | Lot + plan PC-LIB-01, « Nouveau », « Prélever » | Prélèvement par la qualité uniquement (PCI 0) |
| 4 | `technicien-cq` | même inspection | Température 6,5 (SONDE-01), pH 5,8 (PH-01, réactif), aspect OK | Instrument étalonné, réactif tracé ; conformité calculée : **Non** (PCI 1) |
| 5 | `technicien-cq` | même inspection | « Dérogation » refusée ; « Déclarer une NC » | Pas d'auto-dérogation ; lot isolé en zone NC (PCI 3) |
| 6 | `resp-qualite` | Qualité › NC | Décision « Retouche » motivée ; nouvelle CAPA (responsable `technicien-cq`) | Décision par un autre utilisateur ; lot remis en quarantaine |
| 7 | `technicien-cq` | Qualité › CAPA | Méthode 5 pourquoi, cause racine, action ; « Valider le plan » refusé | Analyse structurée ; SoD `Q2R_CAPA_PLAN` (PCI 5) |
| 8 | `resp-qualite` | même CAPA | « Valider le plan » | Plan validé |
| 9 | `technicien-cq` | CAPA puis inspection | Action réalisée avec preuve ; recontrôle 3,1 °C | CAPA réalisée, efficacité à N+3 mois (PCI 6) |
| 10 | `resp-qualite` | Inspection puis lot | « Accepter » ; « Libérer » (1re validation) | Garde de libération (PCI 2) |
| 11 | `ku-qualite` | Stocks › Lots › lot | « Libérer » (2e validation) | Double validation AQ : lot **Disponible** |
| 12 | `resp-qualite` | Qualité › NC | « Clôturer » ; Qualité › Tableau de bord | NC majeure clôturée avec CAPA ; indicateurs |

Variantes : rebut — décision « Rebut » → validation financière par `cdg` (centre de coût), puis par `direction`
au-delà de 5 000 000 DA, destruction comptabilisée ; audit HACCP (SCE-029) ; écart CCP saisi par `chef-atelier` ;
excursion de température sur le capteur TS-CF02 (Chaîne du froid › Capteurs) qui bloque les lots de la chambre 2.
