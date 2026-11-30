# D01 — Procure-to-Pay : DA, approbation, commande, réception, contrôle facture, comptabilisation

Exécutée automatiquement par `e2e/tests/phase3-purchasing.spec.ts` (`[D01]`, `[SCE-001]`, `[SCE-003]`,
`[SCE-004]`, et `[SCE-002]` pour la consultation). Données fictives : article `CRT-5KG` (emballage, compte
326), fournisseur `F-EMB-001` (accès portail `fournisseur-emb`), budget de référence de l'année, circuit
d'approbation N+1 / DFC ≥ 500 000 DA / DG ≥ 2 000 000 DA. Mot de passe des comptes de démo : `DemoErp2026!`.

| # | Acteur | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `planificateur` | Achats › Demandes › Nouvelle | DA 500 cartons à 40 DA, centre de coût ADM, justification, spécifications | PCI 0 : centre de coût existant, besoin justifié et spécifié |
| 2 | `planificateur` | Détail DA | Soumettre | Circuit selon le montant (paramètre) ; le demandeur n'approuve pas |
| 3 | `cdg` | À valider | Approuver | PCI 1 : engagement budgétaire à l'approbation (blocage si dépassement) |
| 4 | `acheteur` | Détail DA | Émettre le BC pour F-EMB-001 | PCI 3 : BC adossé à la DA approuvée, plafond DA + tolérance ; PCI 2 au-delà de 100 000 DA |
| 5 | `magasinier` | Détail BC | Réception de 300 (lot), puis de 200 | PCI 4 : réceptionnaire ≠ acheteur, délai de saisie, reliquat suivi, surlivraison refusée |
| 6 | `comptable` | Détail BC | Facture 500 × 40,80 | PCI 5 : rapprochement BC ↔ BR ↔ facture, écart 2 % > 1 % → « Écart » |
| 7 | `ku-finance` | Facture | Bon à payer → refusé ; accepter l'écart (motif) ; bon à payer | PCI 5 bloquant ; BAP par un autre utilisateur ; écriture 408 / 608 / 4456 / 401 |
| 8 | `fournisseur-emb` | Portail fournisseur | Consulter commandes et factures | Cloisonnement par tiers ; statut « approuvée, non payée » |
| 9 | `tresorier`, `direction`, `daf` | Trésorerie | Proposition, double signature, virement (voir D07) | PCI 6 : seules les factures BAP sont payables |
