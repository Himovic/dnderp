# Phase 7 — Qualité (Q2R), HACCP, chaîne du froid

Référence : cahier des charges §8.5 (Q2R, PCI 0 à 6), exigences QUA-101 à QUA-109, EXT-0226 à EXT-0267,
scénarios SCE-027 à SCE-029, démonstration D05.

## Modules
| Module | Contenu |
| --- | --- |
| `quality` | Instruments de mesure et étalonnage ; plans de contrôle par article et déclencheur (réception, production, stockage) avec caractéristiques, tolérances et taille d'échantillon, validés par un autre utilisateur ; lots d'inspection créés automatiquement à la création d'un lot ; résultats comparés aux tolérances ; décision d'usage, dérogation ; non-conformités (blocage, isolement, décision de sort, impact financier) ; CAPA (analyse de cause structurée, plan validé, efficacité vérifiée à N+x mois) ; audits (constats, actions, preuves) ; HACCP (CCP, limites critiques, surveillance, écart → NC automatique, vérification) ; documents qualité versionnés et approuvés ; indicateurs |
| `coldchain` | Capteurs de température (chambres froides, quais, véhicules) avec plage ; relevés (passerelle IoT) ; excursion confirmée au-delà d'une durée tolérée → alerte qualité, NC, blocage automatique des lots de l'emplacement (paramétrable) ; capteurs muets ; acquittement motivé par la qualité ; registre journalier (min / max / moyenne) |

## Contrôles Q2R (bloquants, test nominal + test de violation)
| PCI | Règle | Mise en œuvre |
| --- | --- | --- |
| PCI 0 | Échantillonnage par la qualité, instruments étalonnés, réactifs tracés | `quality:sample:create` (technicien CQ, jamais la production) ; `QUA_INSTRUMENT_CALIBRATION_OVERDUE` ; lot de réactif obligatoire si la caractéristique l'exige |
| PCI 1 | Résultats rapprochés des tolérances de la fiche validée ; pas d'auto-dérogation | conformité calculée par le système ; dérogation motivée par un autre utilisateur que l'auteur des résultats (`Q2R_DEROGATION`, `SOD_Q2R_1`) |
| PCI 2 | Libération après revue du dossier de lot, double validation AQ ; la production / logistique n'ont aucun droit | garde de libération de l'inventaire : refus si une inspection du lot n'est pas acceptée (`QUA_INSPECTION_NOT_ACCEPTED`) ; double validation (phase 4) |
| PCI 3 | Blocage automatique et isolement ; l'agent qui isole ne décide pas du sort | NC → lot bloqué et déplacé en zone NC ; décision par un autre utilisateur (`Q2R_ISOLATION_DECISION`) |
| PCI 4 | Impact financier ; rebut validé avec le contrôle de gestion ; DG au-delà de 5 M DA | décision REBUT → validation contrôle de gestion (`quality:nonconformity:validate`) puis Direction au-delà du seuil `QUA_NC_SCRAP_EXECUTIVE` (5 000 000 DA) ; rebut exécuté et comptabilisé |
| PCI 5 | Analyse de cause structurée ; le responsable ne valide pas seul son plan | méthode obligatoire (5 pourquoi, Ishikawa, 8D) et cause racine ; SoD `Q2R_CAPA_PLAN` |
| PCI 6 | Efficacité vérifiée à N+x mois par l'AQ, pas par l'exécutant | date d'efficacité = réalisation + `quality.capa-effectiveness-months` ; clôture refusée avant (`QUA_CAPA_EFFECTIVENESS_TOO_EARLY`) ; SoD `Q2R_CAPA_EFFECTIVENESS` |
| HACCP | Valeur hors limite critique → NC et action corrective ; enregistrements vérifiés | NC automatique, alerte qualité ; vérification par un autre utilisateur que l'opérateur (`HACCP_VERIFICATION`) |
| FROID | Excursion confirmée → alerte, NC, blocage des lots ; acquittement motivé par la qualité | `COLD_EXCURSION_AUTO_BLOCK` (BLOCK = blocage automatique), `coldchain:excursion:validate` |

Nouveau rôle : **Technicien contrôle qualité** (`QUALITY_TECHNICIAN`) — prélève, mesure, déclare les NC ; ne déroge
pas, ne libère pas.

## Tests
`InspectionIT` (plan, échantillonnage, instrument, tolérances, dérogation, garde de libération), `NonConformityIT`
(isolement, décision, rebut et seuils), `CapaAuditIT` (CAPA, efficacité, audit), `HaccpIT`, `ColdChainIT` ; E2E
`phase7-quality` : D05, SCE-027 à SCE-029.

## Critères d'acceptation
D05 et SCE-027 à SCE-029 verts ; chaque PCI Q2R avec test nominal et test de violation.
