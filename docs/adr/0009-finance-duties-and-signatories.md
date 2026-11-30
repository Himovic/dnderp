# ADR 0009 — Rôles financiers : trésorier, signataires et règles d'exécution

- Statut : accepté (phase 2)

## Contexte
L'Annexe G ne contient pas de rôle « Trésorier ». Or la matrice SoD (§5) interdit au comptable, qui
saisit les RIB, de signer les virements (SOD_P2P_6) et au rapprocheur bancaire de modifier les RIB
(SOD_O2C_7) : aucun rôle livré ne pouvait préparer les paiements et rapprocher la banque sans conflit.

## Décision
- Ajout du rôle système `TREASURER` (migration plateforme V7, utilisateur de démo `tresorier`) :
  comptes, relevés, rapprochement, propositions et exécution des virements, chèques, prévisions ;
  lecture de la comptabilité et des tiers. Il **prépare mais ne signe pas** (`SOD_TRS_1`).
- Signataires : `EXECUTIVE` et `KEY_USER_FINANCE` reçoivent `treasury:payment:validate`. La capacité
  réelle de signer est donnée par un **mandat** par compte bancaire, plafonné et daté
  (`signatory_mandate`), attribué par un key user finance qui ne peut pas se l'attribuer
  (`TRS_MANDATE_SELF_GRANT`).
- Règles d'exécution ajoutées : `TRS_RIB_ENTRY_SIGNATURE` (le saisisseur d'un RIB ne signe pas l'ordre
  qui le contient), `TRS_PAYMENT_DOUBLE_SIGNATURE` (deux signataires distincts),
  `ASSET_VALIDATION`, `ASSET_DISPOSAL`, `BUDGET_VALIDATION`, `BUDGET_OVERRIDE` (préparateur ≠ valideur).
- Anti-fraude RIB : seul un RIB **ACTIVE confirmé par contre-appel** est payable ; un RIB modifié
  depuis moins de `treasury.rib.recent-change-days` jours déclenche la règle `TRS_RIB_RECENT_CHANGE`
  (WARN par défaut, BLOCK paramétrable par société) ; à l'exécution, le RIB doit être identique à
  celui signé (`TRS_RIB_CHANGED_SINCE_SIGNATURE`).
- Le dépassement budgétaire est autorisé par `EXECUTIVE` (`budget:override:validate`) ; la Direction
  valide aussi les sorties d'immobilisations (`assets:disposal:validate`).

## Conséquences
Tout reste modifiable dans l'administration des rôles. Le test de non-régression « aucun rôle livré
n'est en conflit bloquant à lui seul » couvre le nouveau rôle.
