---
title: F01 — Administration, sécurité, GED et support
version: 1.0
owner: DSI
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F01 — Administration, sécurité, GED et support

Domaine **Socle → Administration** (onglets *Utilisateurs*, *Rôles*, *Séparation des tâches*, *Journal d'audit*,
*Sécurité*, *Exploitation*, *Imports*, *Console technique*), **GED** et **Support ERP**. Acteurs : administrateur
ERP (`admin`), administrateur sécurité (`secadmin`), key users (imports), auditeur (lecture).

Le fonctionnement technique (modèle RBAC, chaîne d'audit, Keycloak) est détaillé en
[T04](../technique/T04-authentification-keycloak.md), [T05](../technique/T05-autorisations-securite.md) et
[T06](../technique/T06-plateforme.md).

## 1. Utilisateurs

![Liste des utilisateurs](../img/ecrans/adm-01-utilisateurs.jpg)

- Les comptes sont créés dans Keycloak (annuaire) ; ils apparaissent dans l'ERP **à la première connexion**
  (provisionnement « juste à temps ») avec les rôles transmis par le jeton, après contrôle SoD.
- La liste affiche l'identifiant, le nom, la fin de validité, l'état actif et la dernière connexion ; la recherche
  filtre par identifiant ou nom.
- La fiche d'un utilisateur liste ses **affectations de rôles** : rôle, **portée** (`GLOBAL`, société, site,
  entrepôt, centre de coût, équipe commerciale), période de validité. Le bouton *Révoquer* met fin à une affectation
  (audité).

![Fiche utilisateur](../img/ecrans/adm-02-utilisateur-detail.jpg)

### Affecter un rôle

1. Choisir le rôle dans la liste *Rôle*.
2. L'ERP calcule immédiatement les conflits de séparation des tâches avec les rôles déjà détenus :
   - conflit **ALERT** (orange) : affectation possible, le conflit est tracé ;
   - conflit **BLOCK** (rouge) : le bouton *Affecter* est désactivé.
3. *Affecter*. L'affectation est journalisée (qui, quand, quelle portée).

![Conflit SoD bloquant : acheteur + magasinier](../img/ecrans/adm-10-conflit-sod-bloquant.jpg)

Exemple ci-dessus : l'acheteur ne peut pas devenir magasinier (`SOD_P2P_2`, l'acheteur ne réceptionne pas la
marchandise qu'il a commandée).

### Accès temporaires

**Administration → Sécurité → Demandes d'accès datées** : un utilisateur (ou son responsable) demande un rôle pour
une période et un motif ; la demande est validée par un autre utilisateur (`IAM_ACCESS_REQUEST`) ; le rôle expire
automatiquement à la date de fin.

## 2. Rôles et permissions

![Rôles](../img/ecrans/adm-03-roles.jpg)

- 32 rôles livrés (Annexe G du cahier des charges + rôles ajoutés par les ADR : trésorier, chef d'atelier,
  technicien CQ, responsable maintenance, gestionnaire de paie, salarié, portails, rôles techniques). La mention
  **MFA** signale les rôles qui exigent le second facteur.
- Un rôle est un ensemble de **motifs de permissions** `module:ressource:action` (jokers `*` admis, ex.
  `quality:*:*`) ; 978 permissions sont déclarées par les modules.
- Créer ou modifier un rôle : code, libellé, description, MFA requis, motifs. Toute modification est auditée et
  re-contrôlée contre la matrice SoD.
- Rôles et droits détaillés : [annexe A1](../annexes/A1-roles.md), [annexe A2](../annexes/A2-permissions.md).

## 3. Séparation des tâches (SoD)

![Matrice SoD](../img/ecrans/adm-04-sod.jpg)

Deux niveaux complémentaires :

| Niveau | Quand | Exemple |
|---|---|---|
| **Matrice de rôles** (37 règles) | à l'affectation d'un rôle | `SOD_P2P_2` acheteur × magasinier (BLOCK) |
| **Règles d'exécution** (70 règles) | à chaque action sur un document | `O2C_CREDITNOTE` : l'auteur d'un avoir ne le valide pas |

- Chaque règle a une sévérité `BLOCK` ou `ALERT` paramétrable.
- **Dérogations** : une dérogation motivée et datée peut être accordée à un utilisateur pour une règle (validation
  par un autre administrateur) ; elle apparaît dans la liste des dérogations et dans les revues.
- **Revue des droits** : la console exporte les affectations et les conflits (CSV) pour les campagnes de revue.
- La liste complète est en [annexe A3](../annexes/A3-separation-des-taches.md).

## 4. Journal d'audit

![Journal d'audit](../img/ecrans/adm-05-audit.jpg)

- Toute création, modification, validation, suppression, connexion et export est enregistrée : date, auteur, objet,
  action, valeurs **avant / après**, motif, société.
- Recherche par objet, auteur, période ; export CSV (lui-même journalisé).
- **Vérifier la chaîne** : chaque ligne contient l'empreinte de la précédente ; le bouton recalcule toute la chaîne
  et signale la première ligne altérée. Une vérification automatique tourne chaque nuit.
- Le journal est en lecture seule pour tous, y compris les administrateurs (la base refuse modification et
  suppression).

## 5. Sécurité, exploitation, imports et console

| Onglet | Usage | Capture |
|---|---|---|
| **Sécurité** | demandes d'accès datées, historique des connexions (succès, échecs, refus MFA, adresse, client) | ![Sécurité](../img/ecrans/adm-06-securite.jpg) |
| **Exploitation** | sauvegardes déclarées (chiffrement, empreinte, vérification), exercices PRA (RTO / RPO mesurés, validation), journal des déploiements (version, environnement, migrations) | ![Exploitation](../img/ecrans/adm-07-exploitation.jpg) |
| **Imports** | import CSV / XLSX d'un type d'objet : télécharger le modèle, cocher *Simulation* pour contrôler sans enregistrer, déposer le fichier, lire le rapport (créés, modifiés, inchangés, rejetés avec motif ligne par ligne). Types livrés : `masterdata.item`, `masterdata.partner`, `inventory.opening-stock`. Un import est idempotent (clé naturelle : relancer le même fichier ne crée pas de doublon). | ![Imports](../img/ecrans/adm-08-imports.jpg) |
| **Console technique** | état des tâches planifiées, publications d'événements en attente (bouton *Relancer les événements*), vérification d'audit, escalade des workflows, SLA support ; **exports d'administration** (affectations, règles de contrôle, exécutions, paramètres, permissions, règles SoD, utilisateurs) en CSV journalisés | ![Console](../img/ecrans/adm-09-console.jpg) |

### Paramètres et règles de contrôle

Les 134 paramètres (seuils, comptes, délais, formats…) et les 81 règles de contrôle (PCI, mode `BLOCK` / `WARN` /
`OFF`, seuil, surcharge par société) sont administrés par l'API (`/api/v1/platform/parameters`,
`/api/v1/platform/control-rules`, permission `platform:parameter:admin`) ou transportés d'un environnement à l'autre
par un paquet de transport signé (voir [T02](../technique/T02-environnements.md)). Toute modification est motivée,
auditée et prend effet immédiatement. Listes complètes : [annexe A4](../annexes/A4-regles-de-controle.md) et
[annexe A5](../annexes/A5-parametres.md).

## 6. GED et support

### GED (registre des documents)

![Registre GED](../img/ecrans/plt-01-ged.jpg)

- Le registre liste tous les documents déposés pour la **société courante**, du plus récent au plus ancien :
  justificatifs de notes de frais, feuilles d'émargement, preuves d'audit, BL émargés, factures déposées par les
  fournisseurs, rapports qualité…
- Filtres : recherche (titre, nom de fichier, texte), *Objet rattaché* (ex. `Delivery`, `ExpenseLine`,
  `QualityAudit`), *Type de document* (ex. `POD`, `RECEIPT`, `AUDIT_EVIDENCE`).
- Un clic affiche le détail : objet, type, fichier, version courante, **empreinte SHA-256**, déposant, date et
  **conservation légale** (10 ans par défaut, paramètre ; suppression impossible avant échéance ou sous gel
  juridique) ; *Télécharger* vérifie l'empreinte avant de restituer le fichier.
- Les documents se déposent depuis l'écran du document métier (BL, note de frais, audit, session de formation…) ;
  une nouvelle version conserve les précédentes.

![Détail d'un document](../img/ecrans/plt-03-ged-detail.jpg)

### Support ERP

![Support ERP](../img/ecrans/plt-02-assistance.jpg)

Tout utilisateur ouvre un ticket (titre, priorité P1 à P4, description) ; l'équipe support l'affecte et le résout.
Le délai de traitement (SLA) dépend de la priorité ; un ticket en retard est escaladé automatiquement et compté dans
le tableau de bord BI « DSI ».

## 7. Règles de contrôle du domaine

| Code | Règle |
|---|---|
| `SOD_*` | 37 conflits de rôles contrôlés à l'affectation |
| `IAM_ACCESS_REQUEST` | une demande d'accès daté est validée par un autre utilisateur |
| `MFA_REQUIRED` | un rôle MFA est refusé par l'API sans second facteur |
| `OPS_DR_VALIDATION`, `OPS_REVERSIBILITY_EXPORT` | exercices PRA et exports de réversibilité validés par un autre utilisateur |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
