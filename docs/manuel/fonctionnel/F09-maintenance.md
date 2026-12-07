---
title: F09 — Maintenance (GMAO)
version: 1.0
owner: Direction technique
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F09 — Maintenance (GMAO)

Menu **Opérations → Maintenance** : onglets *Tableau de bord*, *Demandes d'intervention*, *Ordres de travail*,
*Équipements*, *Préventif*, *Contrats*, *Arrêts*. Acteurs : demandeurs (`chef-atelier`, tout service), responsable
maintenance (`resp-maintenance`), technicien (`technicien`), magasinier (`magasinier`), key user maintenance
(`ku-maintenance`), contrôle de gestion (`cdg`).

## 1. Tableau de bord

![Tableau de bord maintenance](../img/ecrans/mnt-01-tableau-de-bord.jpg)

% de préventif réalisé à l'échéance, OT en cours, DI à traiter, équipements à l'arrêt, retards, OT à clôturer ;
**fiabilité** sur 90 jours par équipement (criticité, pannes, arrêt total, MTTR, MTBF, disponibilité) ; **coûts**
par équipement et centre de coût (OT, heures, main-d'œuvre, pièces, prestations).

## 2. Équipements et compteurs

![Équipements](../img/ecrans/mnt-05-equipements.jpg)

- **Arborescence** sans limite de profondeur : site → ligne → équipement → organe (ex. `USINE-BMD` → `LIGNE-DEC` →
  `SCIE-01` → `SCIE-01-MOT`).
- Fiche : code, nom, type, **criticité A / B / C** (historisée), centre de coût, statut (en service, à l'arrêt),
  **permis obligatoire**, historique des interventions.
- **Compteurs** (heures, cycles…) : relevés monotones (`MNT_COUNTER_DECREASING`) ; un relevé qui atteint le seuil d'un
  plan génère l'OT préventif.

## 3. Préventif

![Plans préventifs](../img/ecrans/mnt-06-plans-preventifs.jpg)

Plans **calendaires** (OT générés dans l'horizon paramétré, *Générer le préventif*) ou **par compteur** (ex. révision
moteur toutes les 500 h) avec pièces prévues et durée ; une échéance ne produit jamais deux OT ; l'échéance suivante
se calcule sur le calendrier. **Planning des techniciens** : charge par jour (heures planifiées / capacité).

## 4. Correctif : demande d'intervention (DI)

![Demandes d'intervention](../img/ecrans/mnt-02-demandes.jpg)

1. Le demandeur choisit l'équipement, la **criticité** (*Sécurité*, *Arrêt production*, *Dégradé*), décrit
   l'anomalie et coche *Équipement à l'arrêt* si c'est le cas (démarre le temps d'arrêt) → *Créer la DI*.
2. Le responsable maintenance **transforme** la DI en OT — jamais le demandeur (`MNT_REQUEST_TO_WORKORDER`) ;
   priorité déduite de la criticité.

## 5. Ordres de travail (OT)

![Ordres de travail](../img/ecrans/mnt-03-ordres-travail.jpg)

| Étape | Acteur | Règles |
|---|---|---|
| **Diagnostic** | responsable maintenance | texte du diagnostic tracé |
| **Planifier** : pièces (réservées en FEFO), technicien, date | responsable | statut **Planifié** |
| **Permis de travail et consignation** | responsable (valideur ≠ seul exécutant : `MNT_PERMIT`) | obligatoire avant démarrage pour un équipement critique A ou marqué (`MNT_PERMIT_REQUIRED`) |
| **Démarrer** | technicien | **En cours** |
| **Sortie des pièces** | **magasinier uniquement** (`maintenance:issue:create`) | le technicien est refusé ; écriture `MAINTENANCE_CONSUMPTION` (615, centre de coût de l'équipement) |
| **Heures et compte rendu**, *Soumettre* | technicien | heures, compte rendu et pièces soldées obligatoires (`MNT_REPORT_INCOMPLETE`) ; valorisation figée (heures × taux + pièces + prestations) ; **Soumis** |
| **Recette** (essai à vide puis en charge) | production (`chef-atelier`), jamais un exécutant (`MNT_ACCEPTANCE`) | remise en service, fin du temps d'arrêt ; **Réceptionné** |
| **Clôturer** | key user maintenance, autre que les exécutants (`MNT_CLOSING`) | prestations validées (`MNT_VALUATION_INCOMPLETE`) ; **Clôturé** |

![OT correctif réceptionné](../img/ecrans/mnt-04-ordre-detail.jpg)

Sous le **point de commande** d'une pièce de rechange, une demande d'achat est proposée automatiquement (brouillon
soumis au circuit achats).

## 6. Contrats et prestations externes

![Contrats](../img/ecrans/mnt-07-contrats.jpg)

Contrats prestataires (fournisseur, type, période, plafond, délai d'intervention, équipements couverts) ; au-delà du
seuil d'engagement (500 000 DA, `MNT_SUBCONTRACT_THRESHOLD`) une demande d'achat approuvée est obligatoire ; le bon
du prestataire est validé par le responsable, jamais par celui qui l'a saisi (`MNT_CONTRACTOR_REPORT`).

## 7. Arrêts

![Arrêts](../img/ecrans/mnt-08-arrets.jpg)

Arrêts **programmés** approuvés par la production (équipement, motif, période) et **registre des arrêts** du mois
(pannes et arrêts programmés, heures) — base du MTBF, du MTTR, de la disponibilité et de l'indicateur BI
`PRD_DOWNTIME`.

## 8. Contrôles du domaine

| PCI | Contrôle | Code |
|---|---|---|
| 0 | DI transformée par un autre que le demandeur | `MNT_REQUEST_TO_WORKORDER` |
| 1 / 4 | prestation au-delà du seuil adossée à une DA ; bon validé par un tiers | `MNT_SUBCONTRACT_THRESHOLD`, `MNT_CONTRACTOR_REPORT` |
| 2 | permis et consignation | `MNT_PERMIT_REQUIRED`, `MNT_PERMIT` |
| 3 | pièces sorties par le magasin contre OT | `maintenance:issue:create` |
| 4 | compte rendu complet, valorisation figée | `MNT_REPORT_INCOMPLETE` |
| 5 | recette par la production | `MNT_ACCEPTANCE` |
| 6 | clôture par un tiers | `MNT_CLOSING`, `MNT_VALUATION_INCOMPLETE` |

Démonstration : [D06 — maintenance](../demonstrations/D06-maintenance.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
