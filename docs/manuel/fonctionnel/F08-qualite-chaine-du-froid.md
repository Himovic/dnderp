---
title: F08 — Qualité (HACCP) et chaîne du froid
version: 1.0
owner: Direction qualité
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F08 — Qualité (HACCP) et chaîne du froid

Menu **Opérations → Qualité & HACCP** (onglets *Tableau de bord*, *Inspections*, *Non-conformités*, *CAPA*,
*Audits*, *HACCP*, *Plans de contrôle*, *Documents*) et **Chaîne du froid** (*Capteurs*, *Excursions*). Acteurs :
technicien CQ (`technicien-cq`), responsable qualité (`resp-qualite`), key user qualité (`ku-qualite`), chef
d'atelier (relevés CCP), contrôle de gestion / direction (rebuts).

## 1. Tableau de bord qualité

![Tableau de bord qualité](../img/ecrans/qua-01-tableau-de-bord.jpg)

Indicateurs des 30 derniers jours : taux de conformité des inspections, inspections en cours, NC ouvertes, CAPA
ouvertes, efficacités à vérifier, constats d'audit ouverts, écarts HACCP, CCP en retard de surveillance.

## 2. Plans de contrôle et instruments

![Plans de contrôle et instruments](../img/ecrans/qua-11-plans-controle.jpg)

- **Plan de contrôle** : code, nom, article (ou générique), **déclencheur** (réception, production, stockage),
  taille d'échantillon, **caractéristiques** (mesure avec tolérance min / max et unité, ou attribut OK / NOK ;
  instrument exigé ; réactif). Le plan est **versionné** et activé par un autre utilisateur (`QUA_PLAN_APPROVAL`).
- **Instruments de mesure** (sondes, pH-mètres…) avec date d'échéance d'étalonnage : un instrument échu ne peut pas
  servir (`QUA_INSTRUMENT_CALIBRATION_OVERDUE`) ; *Étalonné ce jour* enregistre l'étalonnage.

## 3. Inspections (lots de contrôle)

| Inspections | Inspection acceptée |
|---|---|
| ![Inspections](../img/ecrans/qua-02-controles.jpg) | ![Inspection](../img/ecrans/qua-03-controle-detail.jpg) |

1. Une inspection s'ouvre **automatiquement** à la création d'un lot d'un article sous plan actif (réception,
   production), ou manuellement (lot + plan générique).
2. *Prélever* (technicien) → **Prélevée**.
3. Saisir les résultats (valeur, instrument, lot de réactif) → **Mesurée** ; la **conformité est calculée par le
   système** contre les tolérances de la version figée du plan.
4. **Décision d'usage** par le responsable qualité : *Accepter* (commentaire) ou **dérogation** motivée — le
   technicien ne peut pas déroger (`Q2R_DEROGATION`, `SOD_Q2R_1`) ; ou déclarer une **non-conformité**.
5. Tant qu'aucune inspection du lot n'est acceptée ou dérogée, la libération du lot est refusée
   (`QUA_INSPECTION_NOT_ACCEPTED`).

## 4. Non-conformités (NC)

| Non-conformités | NC issue d'un écart HACCP |
|---|---|
| ![NC](../img/ecrans/qua-04-non-conformites.jpg) | ![Détail NC](../img/ecrans/qua-05-nc-detail.jpg) |

- Origines : inspection, HACCP, chaîne du froid, réclamation, audit, déclaration manuelle (*Déclarer une NC* :
  intitulé, lot, gravité mineure / majeure / critique).
- Une NC sur lot **isole immédiatement** le lot (statut NC, zone d'isolement).
- **Décision de sort** par un autre utilisateur que le déclarant : rebut, **retouche**, déclassement, retour
  fournisseur, utilisation en l'état. Hors rebut, le lot repasse en **quarantaine** et suit la libération normale ;
  un rebut au-delà de 5 000 000 DA exige la direction (`QUA_NC_SCRAP_EXECUTIVE`), la valorisation est validée par la
  finance.
- Une NC majeure ou critique ne se **clôture** pas sans CAPA (`QUA_NC_CAPA_REQUIRED`).

## 5. CAPA (actions correctives et préventives)

| CAPA | Plan validé (Ishikawa) |
|---|---|
| ![CAPA](../img/ecrans/qua-06-capa.jpg) | ![Détail CAPA](../img/ecrans/qua-07-capa-detail.jpg) |

1. Création depuis une NC ou un constat d'audit : titre, **responsable**.
2. Analyse par le responsable : **méthode structurée** obligatoire (5 pourquoi, Ishikawa, 8D), **cause racine**,
   actions (libellé | responsable | échéance).
3. **Validation du plan** par un autre utilisateur que le responsable (`Q2R_CAPA_PLAN`) → **Plan validé**.
4. Chaque action est réalisée avec une **preuve** → **Réalisée**.
5. **Vérification d'efficacité** à partir de la date de réalisation + 3 mois (paramètre), jamais par le responsable
   ni un exécutant (`Q2R_CAPA_EFFECTIVENESS`).

## 6. Audits

| Audits | Audit clôturé (constat, CAPA, preuve) |
|---|---|
| ![Audits](../img/ecrans/qua-08-audits.jpg) | ![Audit](../img/ecrans/qua-09-audit-detail.jpg) |

Planifier (type interne, fournisseur, HACCP, certification ; périmètre ; date) ; ajouter les **constats** (gravité,
description, responsable) — chaque écart crée une **CAPA** ; émettre le **rapport** ; joindre les **preuves**
(GED) ; la clôture n'est possible que lorsque chaque écart a un plan validé.

## 7. HACCP

![HACCP](../img/ecrans/qua-10-haccp.jpg)

- **CCP** (points critiques) par étape avec **limites critiques**, fréquence de surveillance, validés par un autre
  utilisateur (`HACCP_PLAN_APPROVAL`).
- **Relevé** par l'opérateur : une valeur hors limites exige l'**action corrective** (*« action corrective
  obligatoire »*) puis ouvre automatiquement une **NC** (*« non-conformité ouverte »*).
- Les relevés sont **vérifiés** par la qualité, jamais par l'opérateur (`HACCP_VERIFICATION`) ; les retards de
  surveillance (fréquence × facteur d'alerte) sont alertés.

## 8. Documents qualité

![Documents qualité](../img/ecrans/qua-12-documents.jpg)

Procédures, instructions et fiches techniques **versionnées** : chaque version est approuvée par un autre
utilisateur (`QUA_DOCUMENT_APPROVAL`), la précédente devient obsolète ; date de révision suivie.

## 9. Chaîne du froid

| Capteurs | Excursions |
|---|---|
| ![Capteurs](../img/ecrans/frd-01-capteurs.jpg) | ![Excursions](../img/ecrans/frd-02-excursions.jpg) |

- **Capteurs** (chambres froides, quais, véhicules) avec plage (ex. 0 / 4 °C) et emplacements couverts ; lecture en
  temps réel (passerelle IoT ou saisie), état **Normal** / hors plage, **registre journalier** (min / max / moyenne,
  preuve HACCP).
- Une lecture hors plage ouvre une **excursion** ; au-delà de la tolérance (30 min par défaut) elle est **confirmée** :
  alerte qualité, NC (origine `COLDCHAIN`) et, si la règle `COLD_EXCURSION_AUTO_BLOCK` est en BLOCK (défaut),
  **blocage des lots** de l'emplacement. Une excursion brève se clôt seule.
- La qualité **acquitte** une excursion terminée avec une décision motivée ; les lots bloqués suivent la libération
  normale. Les capteurs muets sont alertés.

## 10. Contrôles du domaine (Q2R)

| PCI | Contrôle | Code |
|---|---|---|
| 0 | instruments étalonnés, réactifs tracés | `QUA_INSTRUMENT_CALIBRATION_OVERDUE` |
| 1 | conformité calculée sur plan figé et approuvé | `QUA_PLAN_APPROVAL` |
| 2 | libération après inspection acceptée, à deux | `QUA_INSPECTION_NOT_ACCEPTED`, `Q2R_RELEASE_DOUBLE_VALIDATION` |
| 3 | décision de sort par un autre que le déclarant | `Q2R_ISOLATION_DECISION` |
| 4 | rebut important validé par la direction | `QUA_NC_SCRAP_EXECUTIVE` |
| 5 / 6 | CAPA structurée, plan validé, efficacité vérifiée par un tiers | `Q2R_CAPA_PLAN`, `Q2R_CAPA_EFFECTIVENESS` |

Démonstration : [D05 — qualité](../demonstrations/D05-qualite.md).

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
