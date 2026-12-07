# ADR 0020 — Sécurité, exploitation, réversibilité et compléments fonctionnels de la phase 12

- Statut : accepté (phase 12)

## Décisions
1. **MFA par rôle, contrôlé aussi par l'API.** Keycloak exige l'OTP (flux « conditional OTP ») pour les rôles marqués
   `mfa_required` (composite `MFA_REQUIRED`) ; l'API vérifie en plus la claim `amr` / `acr` (paramètres
   `security.mfa.methods`, `security.mfa.acr-values`) et refuse un jeton sans second facteur (`MFA_REQUIRED`, règle
   `SEC_MFA_REQUIRED`, journal `MFA_REFUSED`). Les sujets `api:*` (clés API) ne sont pas concernés.
2. **Accès temporaires par demande validée.** Un rôle daté n'existe qu'après validation par un autre utilisateur
   (`IAM_ACCESS_REQUEST`), avec une durée maximale paramétrée ; l'expiration est un traitement planifié tracé.
3. **Exploitation déclarée dans l'ERP.** Les sauvegardes sont produites hors de l'application (`deploy/backup/`) et
   déclarées par un client API du rôle technique `BACKUP_AGENT` ; chiffrement et RPO sont des règles bloquantes
   (`OPS_BACKUP_ENCRYPTED`, `OPS_BACKUP_RPO`). Un exercice PRA s'appuie sur une sauvegarde vérifiée, mesure RTO / RPO
   contre des cibles paramétrées et est validé par un tiers (`OPS_DR_TARGETS`, `OPS_DR_VALIDATION`). Chaque démarrage
   est journalisé avec les niveaux de migration ; une version antérieure est refusée (`OPS_DEPLOY_DOWNGRADE`).
4. **Réversibilité : exception technique contrôlée.** L'export de réversibilité lit toutes les tables des schémas
   métier (seule exception à « pas d'accès aux tables d'un autre module »), restreintes à la société par `company_id`
   ou par la chaîne de clés étrangères ; demande et validation par deux utilisateurs distincts, manifeste d'empreintes,
   téléchargements journalisés.
5. **Analyses rapprochées de la comptabilité.** Une analyse des ventes ou une valorisation du stock est conservée avec
   ses lignes et leur empreinte, rapprochée des comptes (70 / comptes de stock) et figée par un autre utilisateur
   seulement si elle est rapprochée (`SAL_ANALYSIS_RECONCILED`, `INV_VALUATION_RECONCILED`).
6. **Coût moyen sous contrôle.** Toute variation du CUMP est historisée (`cost_history`) ; une réévaluation manuelle
   est motivée, validée par un autre utilisateur (`INV_REVALUATION`), réservée à la Direction au-delà d'un écart
   paramétré (`INV_REVALUATION_VARIANCE`) et comptabilisée (schéma `INVENTORY_ADJUSTMENT`). Le contrôle de gestion ne
   détient plus `inventory:valuation:*` mais des droits explicites (pas de `admin`).
7. **Lots et péremption.** Contrôles à la création d'un lot (format paramétré, dates cohérentes, date de péremption
   exigée, lot périmé refusé, durée de vie résiduelle minimale, même lot avec une autre date refusé) ; correction de
   date motivée, bornée par la durée de vie et validée par un autre qualiticien (`INV_EXPIRY_CHANGE`) ; alertes,
   péremptions et blocages automatiques enregistrés une fois par lot et par date.
8. **Tableaux de bord paramétrables.** La composition d'un tableau de bord (indicateurs, ordre, axe d'analyse) est
   modifiable par le contrôle de gestion, motivée et auditée ; les seuils restent soumis à validation (ADR 0018).
9. **Documentation versionnée et contrôlée.** En-tête obligatoire (version, propriétaire, auteur ≠ relecteur, date de
   relecture), section « Historique », liens internes valides, statut de chaque ADR et journal des modifications par
   version, vérifiés par un test automatisé.

## Conséquences
- Les exigences d'exploitation sont prouvées par des tests d'intégration (vraie sauvegarde / restauration
  PostgreSQL, refus des cas hors règles) ; le déploiement de production fournit la clé API du rôle `BACKUP_AGENT`.
- Les nouvelles règles de lot s'appliquent à tous les flux de réception (achats, production, retours, reprise).
