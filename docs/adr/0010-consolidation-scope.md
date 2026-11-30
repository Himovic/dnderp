# ADR 0010 — Consolidation : méthodes, conversion et éliminations

- Statut : accepté (phase 2)

## Décision
- Périmètres illimités ; chaque membre a une méthode `FULL` (intégration globale, intérêts
  minoritaires calculés sur capitaux propres + résultat), `PROPORTIONAL` (quote-part appliquée à tous
  les soldes) ou `EXCLUDED`. La mise en équivalence n'est pas demandée par le cahier des charges : elle
  pourra être ajoutée comme nouvelle méthode sans changer le modèle.
- Le plan groupe passe par `finance.account.group_account` (à défaut : le numéro SCF).
- Conversion : classes 1-5 au cours de clôture, classes 6-7 au cours moyen (`finance.exchange_rate`,
  types CLOSING / AVERAGE), via le DZD ; l'écart de conversion d'une société est porté sur le compte
  groupe paramétré `consolidation.translation-account`.
- Éliminations intra-groupe : tiers représentant les sociétés sœurs déclarés par société ; sont
  éliminés, sur les écritures qui les mouvementent, les soldes des préfixes de comptes paramétrés
  (`elimination_rule`, ex. 411/401/70/60). Le reliquat (soldes réciproques non concordants) est
  mesuré et soumis à la règle `CONSO_IC_MISMATCH` (WARN, seuil 1 en devise de présentation).
- Chaque exécution est stockée (lignes par compte groupe × société × nature) et exportable en CSV ;
  une nouvelle exécution ne remplace jamais la précédente.
- Hypothèse : les résultats des exercices antérieurs sont soldés en classe 1 par la clôture annuelle
  (sinon ils apparaîtraient en écart de conversion).
