# D07 — Finance : facture, règlement, rapprochement, analytique et reporting

Démonstration exécutée automatiquement par `e2e/tests/phase2-finance.spec.ts` (`[D07]`).
Données fictives : société `INALCA-DZ`, fournisseur `F-EMB-001` (RIB confirmé par contre-appel),
compte bancaire `BNA-CORSO` (compte 512), mandats de signature `direction` (50 M DA) et `daf` (10 M DA).
Mot de passe des comptes de démonstration : `DemoErp2026!`.

| # | Acteur | Écran | Action | Contrôle démontré |
| --- | --- | --- | --- | --- |
| 1 | `ku-finance` | Comptabilité › Paramétrage | Initialiser (plan SCF, journaux, exercice), créer le centre de coût `ADM` | Paramétrage sans code |
| 2 | `comptable` | Comptabilité › Écritures › Nouvelle | Facture fournisseur au journal ACH : 613 (CC `ADM`) + 4456 / 401 `F-EMB-001` | Équilibre, analytique obligatoire en classe 6, tiers obligatoire sur 401 |
| 3 | `comptable` | Détail de l'écriture | Valider | Refusé : le saisisseur ne valide pas (SoD `FIN_JOURNAL_VALIDATION`) |
| 4 | `chef-comptable` | Détail de l'écriture | Valider | Numéro sans trou attribué, écriture immuable |
| 5 | `tresorier` | Trésorerie › Paiements | Proposer les paiements | Seuls les RIB confirmés sont payables ; contrôle « RIB récent » |
| 6 | `tresorier` | Ordre de virement | Signer | Refusé : le préparateur ne signe pas |
| 7 | `direction` | Ordre de virement | Signer, puis signer à nouveau | 2ᵉ signature par la même personne refusée |
| 8 | `daf` | Ordre de virement | Signer | Ordre approuvé (deux mandataires distincts, plafonds) |
| 9 | `tresorier` | Ordre de virement | Exécuter | Fichier de virement, écriture de règlement lettrée avec la facture |
| 10 | `tresorier` | Trésorerie › Rapprochement | Importer le relevé CSV | Virement rapproché automatiquement (montant, date ± N jours, référence) |
| 11 | `tresorier` | Rapprochement | Comptabiliser la commission en frais (CC `ADM`) | Exception traitée, état « Rapproché » ; la clôture contrôle l'absence d'opérations non rapprochées |
| 12 | `chef-comptable` | Comptabilité › États | Balance générale | 613, 627 et 512 présents ; balance âgée, bilan, compte de résultat disponibles |
