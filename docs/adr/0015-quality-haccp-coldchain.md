# ADR 0015 — Qualité (Q2R), HACCP et chaîne du froid

- Statut : accepté (phase 7)

## Décisions
1. **Rôle « Technicien contrôle qualité » (`QUALITY_TECHNICIAN`).** L'Annexe G ne distingue pas le technicien CQ du
   responsable qualité, alors que le §8.5 sépare prélèvement / analyse (technicien) et dérogation / libération (AQ).
   Le rôle est ajouté (plateforme V13, realm généré, utilisateur `technicien-cq`) : il prélève, mesure, déclare les
   NC et exécute les actions CAPA ; il ne déroge pas et ne libère pas (règle de rôle `SOD_Q2R_1` et règle
   d'exécution `Q2R_DEROGATION`).
2. **Plans de contrôle et lots d'inspection.** Un plan (article ou générique, déclencheur réception / production /
   stockage) est versionné et activé par un autre utilisateur que son auteur (`QUA_PLAN_APPROVAL`). Un nouveau lot
   (événement `InventoryEvents.LotCreated`) d'un article sous plan actif ouvre une inspection ; un plan générique
   sert aux contrôles manuels. La conformité est calculée par le système contre les tolérances de la version figée
   du plan (PCI 1) ; une caractéristique peut exiger un instrument étalonné (`QUA_INSTRUMENT_CALIBRATION_OVERDUE`)
   et un lot de réactif (PCI 0).
3. **Garde de libération (PCI 2).** L'inventaire publie le SPI `LotReleaseGuard`, appelé avant toute libération
   (libération à double validation et acceptation qualité d'une réception d'achat) ; la qualité refuse tant qu'une
   inspection du lot n'est pas acceptée ou dérogée (`QUA_INSPECTION_NOT_ACCEPTED`). Le module inventaire ne dépend
   pas du module qualité.
4. **API `LotQuality`.** Les workflows qualité bloquent, isolent (zone NC), remettent en quarantaine et détruisent
   des lots sans détenir les permissions d'inventaire correspondantes : ils appliquent leurs propres
   responsabilités, plus strictes (déclarant ≠ décideur `Q2R_ISOLATION_DECISION`, validation financière par
   `inventory:valuation:validate`, Direction par `inventory:scrap:admin` au-delà du seuil `QUA_NC_SCRAP_EXECUTIVE`
   de 5 000 000 DA — PCI 4). Ces permissions sont volontairement hors des jokers `quality:*` du responsable qualité.
   La libération, elle, garde les permissions et la double validation de l'inventaire.
5. **Non-conformités.** Une NC sur lot isole immédiatement le lot ; la décision (rebut, retouche, déclassement,
   retour, utilisation en l'état) est prise par un autre utilisateur ; hors rebut, le lot revient en quarantaine et
   suit la libération normale. Une NC majeure ou critique ne se clôture pas sans CAPA (`QUA_NC_CAPA_REQUIRED`). Les
   autres modules ouvrent des NC par l'API `NonConformities` (chaîne du froid).
6. **CAPA (PCI 5/6).** Méthode structurée obligatoire (5 pourquoi, Ishikawa, 8D) et cause racine ; plan validé par
   un autre utilisateur que le responsable (`Q2R_CAPA_PLAN`) ; actions avec preuve ; efficacité vérifiable à partir
   de réalisation + `quality.capa-effectiveness-months` (3 par défaut), jamais par le responsable ni un exécutant
   (`Q2R_CAPA_EFFECTIVENESS`). Audits : constats, CAPA automatique pour les écarts, preuve jointe obligatoire et
   clôture seulement quand chaque écart a un plan validé.
7. **HACCP.** CCP avec limites critiques validées par un autre utilisateur (`HACCP_PLAN_APPROVAL`) ; un relevé hors
   limites exige l'action corrective et ouvre une NC ; les relevés sont vérifiés par la qualité, jamais par
   l'opérateur (`HACCP_VERIFICATION`) ; les retards de surveillance (fréquence × `quality.haccp-alert-factor`) sont
   alertés. Documents qualité versionnés, approuvés par un autre utilisateur (`QUA_DOCUMENT_APPROVAL`), dont la
   version précédente devient obsolète, avec date de révision.
8. **Chaîne du froid.** Un capteur couvre des emplacements ; une lecture hors plage ouvre une excursion, confirmée
   au-delà de `coldchain.excursion-tolerance-minutes` (30) : alerte qualité, NC (source `COLDCHAIN`) et, si la règle
   `COLD_EXCURSION_AUTO_BLOCK` est BLOCK (défaut), blocage des lots stockés. Une excursion brève se clôt seule. La
   qualité acquitte une excursion terminée avec une décision motivée ; les lots bloqués suivent la libération
   normale. Capteurs muets alertés ; registre journalier min / max / moyenne (preuve HACCP).

## Conséquences
Le contrôle qualité est intégré au stock sans couplage du module inventaire ; les règles PCI sont paramétrables par
société (seuil DG, blocage automatique, délai d'efficacité, tolérance d'excursion).
