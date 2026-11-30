# Phase 3 — Achats (P2P), import/transit, portail fournisseur

## Critères d'acceptation (§11)
Cycle Procure-to-Pay complet avec PCI 0 à 6 bloquants (chacun : test nominal + test « violation
refusée »), réception partielle et reliquat, rapprochement tripartite avec écart toléré paramétrable,
dossier d'import avec coûts d'approche répartis, portail fournisseur cloisonné par tiers, D01 et
SCE-001 à SCE-004 verts.

## Modules
| Module | Contenu | API publique |
| --- | --- | --- |
| `purchasing` | demandes d'achat (centre de coût, spécifications, pièces jointes), approbation par circuit à seuils (`WorkflowService`, N+1 / DFC / DG) avec contrôle budgétaire (`BudgetControl.commit`), consultations (nombre minimal de devis par tranche de montant, déclaration d'absence de conflit d'intérêts), comparatif et décision motivée, contrats et conditions (prix datés, remises, validité), bons de commande adossés obligatoirement à une DA approuvée, réceptions quantitatives/qualitatives en double unité (quarantaine qualité, réception partielle, reliquat, délai de saisie), factures fournisseurs avec rapprochement BC ↔ BR ↔ facture et tolérance, bon à payer par un autre utilisateur, avoirs, historique des prix, évaluation fournisseurs, alertes (échéances de contrats, retards de livraison, BR non saisis) | `PurchasingEvents` (réception validée, facture validée) |
| `importtransit` | dossiers d'importation liés aux commandes (incoterm, devise, domiciliation bancaire, mode de paiement : crédit documentaire / remise documentaire / transfert libre), expéditions et documents (connaissement, facture, certificat sanitaire/halal), dédouanement (déclaration, droits, TVA import, frais de transit), répartition des coûts d'approche sur les lignes reçues (clé valeur / poids / quantité), coût de revient d'import | — |
| `supplierportal` | accès des fournisseurs (rôle `SUPPLIER_PORTAL`, cloisonnement par tiers), consultation de leurs commandes, confirmation de livraison, dépôt de factures (GED), suivi des paiements | — |

## Contrôles internes (section 8.1)
| PCI | Règle système | Paramètres |
| --- | --- | --- |
| PCI 0 | DA : centre de coût et spécifications obligatoires ; le demandeur n'approuve pas sa DA (`P2P_REQUISITION_APPROVAL`, workflow) | — |
| PCI 1 | Approbation par seuils (circuit `PURCHASE_REQUISITION`) ; engagement budgétaire à l'approbation (`BUDGET_EXCEEDED`) | seuils du circuit |
| PCI 2 | Nombre minimal de devis selon la tranche de montant (`PCI_P2P_2_MIN_QUOTES`), déclaration d'absence de conflit d'intérêts | `purchasing.quotes.min` (tranches) |
| PCI 3 | BC uniquement à partir d'une DA approuvée, montant ≤ DA + tolérance (`PCI_P2P_3_PO_WITHOUT_REQUISITION`, `PCI_P2P_3_PO_EXCEEDS_REQUISITION`) | `purchasing.po.tolerance-pct` |
| PCI 4 | Réception par un utilisateur distinct de l'acheteur (SoD P2P_2) ; BR saisi sous N heures (`PCI_P2P_4_LATE_RECEIPT`, WARN) ; réception qualité en quarantaine pour les articles concernés | `purchasing.receipt.max-delay-hours` |
| PCI 5 | Rapprochement BC ↔ BR ↔ facture : quantité facturée ≤ reçue, écart prix ≤ seuil (`PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED`, BLOCK, seuil 1 %) ; BAP par un autre utilisateur (`P2P_INVOICE_BAP`) | seuil de la règle |
| PCI 6 | Paiement : RIB confirmé, double signature (phase 2, `treasury`) ; seules les factures BAP sont proposées | — |

## Décisions
- Valorisation : la réception est comptabilisée au prix de commande (`GOODS_RECEIPT` : stock ou charge
  selon la détermination de comptes paramétrable par type d'article / famille, contrepartie 408) ; la
  facture solde le 408 (`SUPPLIER_INVOICE_MATCHED`) et l'écart de prix toléré va en compte d'écart
  paramétré. Les mouvements physiques de stock (lots, emplacements) sont créés par le module
  `inventory` (phase 4) à partir de l'événement de réception.
- Le BC est un document immuable une fois émis : modifications par avenant (nouvelle version tracée).
- Le portail fournisseur réutilise l'API (mêmes services) avec un périmètre « tiers » imposé par le
  serveur à partir du compte du fournisseur ; aucun accès aux données d'un autre tiers.

## Tests d'acceptation
| Critère | Tests |
| --- | --- |
| PCI 0 (DA justifiée, spécifiée, centre de coût valide) | `ProcureToPayIT.pci0…` (violations) + cycle nominal |
| PCI 1 (circuit à seuils, engagement budgétaire bloquant) | `ProcureToPayIT.pci1…`, E2E D01 |
| PCI 2 (3 devis au-delà du seuil, déclaration de conflit, décision motivée) | `ProcureToPayIT.pci2…`, E2E `[SCE-002]` |
| PCI 3 (BC adossé à une DA approuvée, plafond) | `ProcureToPayIT.pci3…`, cycle nominal |
| PCI 4 (réceptionnaire ≠ acheteur, délai, surlivraison, quarantaine qualité) | `ProcureToPayIT` (cycle, qualité), E2E `[SCE-003]` |
| PCI 5 (rapprochement tripartite, acceptation motivée ou avoir, BAP ≠ saisisseur) | `ProcureToPayIT.pci5…` (2 tests), E2E `[SCE-004]` |
| Contrats, évaluation fournisseurs, historique des prix, alertes | `SupplierManagementIT` |
| Import (domiciliation, documents, dédouanement, frais d'approche) | `ImportFileIT` |
| Portail fournisseur (cloisonnement, confirmation, dépôt, statut de paiement) | `SupplierPortalIT`, E2E D01 |
| D01 de bout en bout | E2E `phase3-purchasing` |
