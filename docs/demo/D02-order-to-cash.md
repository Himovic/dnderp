# Démonstration D02 — Order-to-Cash

Créer une commande, allouer, préparer, livrer, facturer et suivre l'encaissement. Scénario automatisé :
`e2e/tests/phase5-sales.spec.ts` (`[D02]`). Mot de passe des comptes de démonstration : `DemoErp2026!` (démo).

| # | Compte | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `commercial` | Ventes › Commandes › Nouveau | Client `C-GROS-001`, FF-BOV × 2, remise 10 % ; Enregistrer ; Soumettre | PCI 0 : prix du tarif, remise hors barème (8 %) → « Remise à valider » |
| 2 | `commercial` | même commande | Tenter « Valider la remise » | refus (droit réservé à la Direction commerciale) |
| 3 | `ku-commercial` | même commande | « Valider la remise » | encours contrôlé (PCI 1), allocation FEFO par le système (PCI 2) → « Confirmée » |
| 4 | `magasinier` | Entrepôt › Préparation | Scanner emplacement, lot, pièces, poids | lot FEFO imposé |
| 5 | `chef-entrepot` | même liste | Contrôle à l'aveugle, CC `ADM`, Expédier | PCI 3, `GOODS_ISSUE` |
| 6 | `chef-entrepot` | Logistique | Véhicule `FRIGO-01`, chauffeur, BL ; Planifier ; Départ ; relevé de température | tournée, chaîne du froid |
| 7 | `comptable` | Ventes › commande | « Facturer » avant émargement | refus PCI 4 |
| 8 | `magasinier` | Logistique › tournée | Signataire + scan du BL émargé | preuve de livraison |
| 9 | `comptable` | Ventes › commande | « Facturer » ; avoir d'un colis motivé | PCI 5 (facture = BL), PCI 6 |
| 10 | `daf` | Ventes › facture | Valider l'avoir | avoir validé par un autre utilisateur |
| 11 | `tresorier` | Ventes › facture | Encaissement du solde (virement, 512) | PCI 7 : facture réglée et lettrée |

Variantes : commande au-delà du plafond de crédit (« Bloquée (encours) », déblocage par `daf`) ; Recouvrement
(balance âgée, relances) ; CRM (`commercial`, pipeline et conversion en client) ; Caisse du magasin Corso
(`commercial` vend, `ku-commercial` valide le Z) ; Portail client (`client-gros`).
