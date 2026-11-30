# ADR 0011 — Achats : comptabilisation, import et portail fournisseur

- Statut : accepté (phase 3)

## Décisions
1. **Valorisation des réceptions.** La réception est comptabilisée au prix de commande
   (`PURCHASE_RECEIPT` : compte de stock ou de charge / 408). Le compte est déterminé par paramétrage
   (`purchasing.account_determination` : catégorie comptable de l'article, puis type d'article, puis
   `DEFAULT`). La facture rapprochée solde le 408 (`SUPPLIER_INVOICE_MATCHED`) ; l'écart de prix toléré
   ou accepté va au compte paramétré `purchasing.price-variance-account`. Les mouvements physiques
   (lots, emplacements) seront créés par `inventory` (phase 4) à partir de `PurchasingEvents.GoodsReceived`.
2. **Prix des articles à poids variable.** Le prix porte sur le poids réel (unité secondaire) pour les
   articles `catchWeight`, sur la quantité principale sinon (`po_line.price_basis`), de la DA à la facture.
3. **Contrôles.** PCI 0 à 5 sont des règles système : seuils et modes dans `ControlRules`
   (`PCI_P2P_2_MIN_QUOTES`, `PCI_P2P_3_PO_EXCEEDS_REQUISITION`, `PCI_P2P_4_LATE_RECEIPT` en alerte,
   `PCI_P2P_5_THREE_WAY_MATCH_EXCEEDED` seuil 1 %, `PCI_P2P_5_QTY_NOT_RECEIVED`) ; l'adossement BC/DA
   approuvée est un invariant non désactivable. Un écart de rapprochement se traite soit par une
   acceptation motivée d'un autre utilisateur, soit par un avoir qui ramène la facture dans la tolérance.
4. **Codes TVA.** Les articles référencent la TVA par son code français (`TVA19`, `TVA9`, `TVA0`) ; la
   migration fiscale V2 crée ces codes (mêmes taux datés), `VAT*` restent des alias.
5. **Import.** Le dossier d'import est adossé à un BC ; domiciliation bancaire et documents obligatoires
   (paramètre) sont contrôlés avant dédouanement (`IMP_DOCUMENTS_MISSING`). Droits et taxes deviennent
   des frais d'approche ; la TVA import est déductible (`IMPORT_VAT`). À la clôture, chaque frais est
   réparti sur les lignes reçues par valeur, poids ou quantité et incorporé au stock (`LANDED_COST`) ;
   les coûts unitaires rendus sont publiés (`ImportEvents.LandedCostsAllocated`).
6. **Portail fournisseur.** Un compte externe (rôle `SUPPLIER_PORTAL`) n'a aucun droit sur les modules
   internes ; il est relié explicitement à un tiers (`supplierportal.portal_account`, accordé et révoqué
   par les achats, audité). Chaque appel du portail résout le tiers côté serveur ; un identifiant d'un
   autre tiers répond « introuvable ». Le rôle n'a que l'écriture GED (`platform:dms:create`) pour
   déposer les factures, sans lecture.
