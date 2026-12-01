# Phase 8 — Maintenance (GMAO)

Référence : cahier des charges §8.4 (maintenance, PCI 0 à 7), exigences MAI-110 à MAI-121, EXT-0268 à EXT-0312,
scénarios SCE-030 à SCE-032, démonstration D06.

## Module `maintenance`
| Objet | Contenu |
| --- | --- |
| Équipements | Référentiel arborescent sans limite de profondeur (site › ligne › équipement › organe), criticité paramétrée (A/B/C), centre de coût, poste de charge et emplacement, fournisseur et garantie, historique complet |
| Compteurs | Compteurs par équipement (heures, cycles, km), relevés monotones (un relevé inférieur est refusé), déclenchement des plans au seuil |
| Préventif | Plans par calendrier (tous les N jours) ou par compteur (tous les N unités), gamme d'opérations et pièces prévues ; génération automatique (planifiée) des OT à échéance, une seule fois par échéance |
| Correctif | Demande d'intervention (DI) qualifiée (anomalie, criticité SÉCURITÉ / ARRÊT PRODUCTION / DÉGRADÉ, arrêt de l'équipement) ; transformation en OT par un autre utilisateur que le demandeur |
| OT | Diagnostic rapproché de l'historique de l'équipement, permis de travail HSE et consignation obligatoires avant démarrage, techniciens affectés, pièces réservées puis sorties par le magasin sur numéro d'OT, heures réelles, compte rendu, prestations externes, recette par la production, valorisation et clôture |
| Pièces de rechange | Articles de stock (catégorie pièce) réservés sur l'OT, sortis par le magasinier, valorisés et comptabilisés (`MAINTENANCE_CONSUMPTION`), réapprovisionnement par demande d'achat au point de commande |
| Planning | Charge des techniciens par jour (heures planifiées vs capacité) |
| Indicateurs | MTBF, MTTR, disponibilité, % préventif réalisé à l'échéance, coûts par équipement / centre de coût (main-d'œuvre, pièces, prestations) |

## Contrôles M2R (bloquants, test nominal + test de violation)
| PCI | Règle | Mise en œuvre |
| --- | --- | --- |
| PCI 0 | DI qualifiée avec criticité ; le demandeur ne transforme pas sa DI en OT | description et criticité obligatoires ; SoD `MNT_REQUEST_TO_WORKORDER` |
| PCI 1 | Diagnostic avec l'historique ; sous-traitance dans les seuils d'engagement ; le diagnostiqueur n'émet pas de commande | historique joint au diagnostic ; prestation externe au-delà du seuil `MNT_SUBCONTRACT_THRESHOLD` → demande d'achat (workflow achats) ; SoD de rôle `SOD_MNT_1` |
| PCI 2 | Permis de travail HSE et consignation avant exécution ; le valideur du permis n'est pas le seul exécutant | `MNT_PERMIT_REQUIRED` ; SoD `MNT_PERMIT` |
| PCI 3 | Aucune pièce sans numéro d'OT valide ; pas de libre-service | sortie de pièce uniquement sur OT lancé, par le magasin (`maintenance:part:issue`) ; techniciens sans droit de sortie |
| PCI 4 | Heures réelles, compte rendu et pièces obligatoires ; un sous-traitant ne valide pas son bon | `MNT_REPORT_INCOMPLETE` ; SoD `MNT_CONTRACTOR_REPORT` |
| PCI 5 | Recette par la production, pas par la maintenance ; levée de consignation conjointe | recette `maintenance:acceptance:validate` (chef d'atelier) ; SoD `MNT_ACCEPTANCE` |
| PCI 6 | Valorisation complète avant clôture ; l'exécutant ne modifie pas la valorisation soumise | valorisation figée à la soumission ; `MNT_VALUATION_INCOMPLETE` ; SoD `MNT_CLOSING` |
| PCI 7 | Analyse des dérives et MTBF/MTTR par le contrôle de gestion | rapport coûts / indicateurs (`maintenance:costing:read`) |

Nouveau rôle : **Responsable maintenance** (`MAINTENANCE_MANAGER`, utilisateur `resp-maintenance`).

## Tests
`MaintenanceIT` (équipements et compteurs, préventif calendrier et compteur, correctif DI → OT, permis, pièces,
recette, valorisation, clôture, indicateurs) ; E2E `phase8-maintenance` : D06, SCE-030 à SCE-032.

## Critères d'acceptation
D06 et SCE-030 à SCE-032 verts ; chaque PCI maintenance avec test nominal et test de violation.
