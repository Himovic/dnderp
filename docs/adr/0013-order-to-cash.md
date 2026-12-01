# ADR 0013 — Order-to-cash, CRM, logistique, points de vente et portail client

- Statut : accepté (phase 5)

## Décisions
1. **Prix (PCI 0).** Le prix d'une ligne est toujours celui du tarif en vigueur (client, puis groupe de prix, puis
   tarif général, dates de validité) ; un prix saisi différent est refusé (`O2C_PCI_0_PRICE_OVERRIDE`). Un tarif est
   préparé puis activé par un autre utilisateur (`O2C_PRICELIST_APPROVAL`). Une remise au-delà du barème (règle la plus
   spécifique : article et/ou groupe de prix) met la commande en `DISCOUNT_PENDING` jusqu'à la validation de la
   Direction commerciale (`sales:discount:validate`, jamais l'auteur : `O2C_DISCOUNT_APPROVAL`). Les promotions
   datées s'ajoutent à la remise.
2. **Encours (PCI 1).** À la soumission, l'encours = solde client (comptes 411) + commandes confirmées non facturées +
   la commande ; au-delà du plafond, ou en présence d'échus au-delà de la tolérance paramétrée, la commande passe en
   `CREDIT_BLOCKED` (blocage automatique, pas une erreur). Seul le crédit (`sales:credit:validate`, DFC) débloque, avec
   motif, et jamais l'auteur (`O2C_CREDIT_RELEASE` ; SoD de rôle `SOD_O2C_1`).
3. **Allocation (PCI 2).** L'allocation est faite par le système à la confirmation via `WarehouseOrders` (FEFO, lots
   disponibles uniquement), à hauteur du stock libre ; le reste est un reliquat alloué plus tard (`/allocate`). L'API
   `WarehouseOrders` ne contrôle pas de permission : personne ne réserve à la main.
4. **Livraison (PCI 4).** Le BL naît de l'expédition WMS (`WarehouseEvents.Shipped`) ; il est soldé par la preuve de
   livraison (nom du signataire + scan du BL émargé dans la GED, obligatoire par défaut), saisie au retour de tournée
   par la logistique (`logistics:delivery:update`). La facturation sans BL émargé est refusée
   (`O2C_PCI_4_POD_REQUIRED`).
5. **Facturation (PCI 5).** La facture n'est construite qu'à partir des lignes de BL émargés (quantités et poids
   livrés, prix et remise de la commande) : le rapprochement commande ↔ BL ↔ facture est garanti par construction.
   RC et NIF du client sont obligatoires (`O2C_PCI_5_CUSTOMER_ID`). Compte de ventes par catégorie comptable
   (paramètre `sales.revenue-accounts`), TVA datée par `TaxEngine`, échéance selon les conditions du client. Le coût
   des marchandises est déjà comptabilisé à l'expédition (`GOODS_ISSUE`, ADR 0012).
6. **Avoirs et recouvrement (PCI 6).** Un avoir est motivé, limité aux quantités facturées restantes, et validé par un
   autre utilisateur que son auteur (`O2C_CREDITNOTE`), jamais par le recouvrement (`SOD_O2C_6`). Balance âgée par
   tranches ; relances préventive et curatives par niveaux paramétrés, chacune envoyée une seule fois.
7. **Encaissement (PCI 7).** L'encaissement (trésorier, `treasury:receipt:create` — SoD `SOD_O2C_5` avec la
   facturation) solde les factures choisies dans l'ordre des échéances et lettre la facture, ses avoirs et le
   règlement quand le solde est nul.
8. **CRM.** Les probabilités par étape sont un paramètre ; la qualification exige une note ; la conversion crée le
   client en brouillon via `PartnerOnboarding` (validé par le propriétaire de la donnée avant toute commande).
9. **Logistique.** Une tournée regroupe des BL expédiés ; les relevés de température hors plage d'un véhicule
   frigorifique alertent la qualité et bloquent la clôture tant que la qualité ne les a pas acquittés
   (`LOG_TEMPERATURE_EXCURSION`, `logistics:trip:validate`). Le chef d'équipe entrepôt perd le joker
   `logistics:*:*` hérité de la phase 0 (moindre privilège).
10. **Points de vente.** Le caissier vend au tarif du client comptoir de la caisse ; la sortie de stock est FEFO sur
    l'emplacement du magasin (réservation puis sortie) ; les tickets sont idempotents (`clientRef`, terminaux hors
    ligne). Le Z est validé par un autre utilisateur (`POS_SESSION_CLOSE`) ; un écart au-delà du seuil
    `POS_CASH_VARIANCE` exige une justification ; ventes, coût et écart sont comptabilisés (`POS_DAILY_SALES`,
    `GOODS_ISSUE`, `POS_CASH_VARIANCE`).
11. **Portail client.** Même principe que le portail fournisseur (ADR 0011) : rôle externe `CUSTOMER_PORTAL` sans droit
    interne, compte relié explicitement à un client, toute commande du portail passe par les mêmes contrôles (prix du
    tarif uniquement, encours).
