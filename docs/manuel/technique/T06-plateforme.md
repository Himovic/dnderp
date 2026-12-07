---
title: T06 — Services de la plateforme
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# T06 — Services de la plateforme

Le module `platform` fournit à tous les modules métier les services transverses. Ils sont accessibles en Java par
l'interface nommée `api` et en REST sous `/api/v1/platform/**` ([annexe A9](../annexes/A9-api.md#platform)).

## 1. Organisation : sociétés, sites, calendrier

- **Société** (`platform.company`) : code, raison sociale, devise de référence (DZD), fuseau horaire
  (`Africa/Algiers`), jours de week-end (vendredi, samedi par défaut), mois de début d'exercice, pays. Nombre
  illimité ; chaque document métier porte la société (`CompanyScopedEntity`).
- **Sites** (`platform.site`) : usines, entrepôts, magasins d'une société ; utilisés comme périmètre d'affectation et
  dans la numérotation (`{SITE}`).
- **Jours fériés** (`platform.holiday`) par société : utilisés pour les jours ouvrés (congés, délais, échéances).
- La **société courante** se choisit dans la barre supérieure ; l'interface l'envoie à chaque appel.
- Les instants sont stockés en UTC ; les dates métier s'interprètent dans le fuseau de la société.

## 2. Paramètres (`Parameters`)

- 134 paramètres par défaut ([annexe A5](../annexes/A5-parametres.md)), déclarés par les modules
  (`ConfigurationCatalog.ParameterDefinition` : clé, type, valeur, description), créés au démarrage et **jamais
  écrasés** par une mise à jour.
- Types : `STRING` (y compris listes séparées par des virgules et JSON), `INTEGER`, `DECIMAL`, `BOOLEAN`. Chaque valeur est **datée** (`valid_from`) : une nouvelle
  valeur prend effet à sa date sans effacer l'historique (ex. un nouveau taux applicable au 1er janvier).
- Valeur globale (`company_id` vide) surchargée par société.
- API : `GET /api/v1/platform/parameters`, `PUT /api/v1/platform/parameters/{key}` (permission
  `platform:parameter:admin`, audité). Export CSV journalisé depuis **Administration → Console**.

## 3. Règles de contrôle (`ControlRules`)

Voir [T05 §3](T05-autorisations-securite.md#3-contrôle-interne-pci--règles-de-contrôle) et
[annexe A4](../annexes/A4-regles-de-controle.md). API : `GET /control-rules`, `PUT /control-rules/{id}`,
`POST /control-rules/{code}/company-override`.

## 4. Numérotation (`NumberingService`)

- Format par société et type de document (`platform.numbering_format`), avec jetons : `{YYYY}`, `{YY}`, `{MM}`,
  `{SITE}`, `{TYPE}`, `{SEQ:n}` (séquence sur n chiffres). Exemple : `FA-{YYYY}-{SEQ:6}` → `FA-2026-000042`.
- Remise à zéro : `NEVER`, `YEARLY`, `MONTHLY` ; séquence par site en option.
- **Sans trou** : le numéro est pris par un `UPDATE … SET next_value = next_value + 1 RETURNING` sur
  `platform.number_sequence` (ligne verrouillée jusqu'à la fin de la transaction du document) : si le document est
  annulé (rollback), le numéro n'est pas consommé.
- Sans format défini, un format par défaut du module s'applique. API :
  `GET /companies/{id}/numbering`, `PUT /companies/{id}/numbering/{documentType}`.

## 5. Circuits de validation (`WorkflowService`)

```mermaid
stateDiagram-v2
  [*] --> EnCours: start(document, montant, attributs)
  EnCours --> EnCours: étape approuvée (étape suivante)
  EnCours --> Approuve: dernière étape approuvée
  EnCours --> Rejete: une étape rejetée (motif)
  Approuve --> [*]: événement WorkflowCompleted(APPROVED)
  Rejete --> [*]: événement WorkflowCompleted(REJECTED)
```

- Une **définition** par type de document (et société) : étapes ordonnées, chacune avec le **rôle approbateur**, une
  plage de montant (`min_amount` / `max_amount`), une condition sur un attribut du document (ex. famille, centre de
  coût), un délai d'escalade et le rôle d'escalade.
- Au démarrage, seules les étapes dont les conditions sont remplies sont retenues (ex. au-delà de 1 000 000 DA, la
  Direction est ajoutée).
- **Tâches** dans la boîte « À valider » de chaque utilisateur du rôle (`GET /workflow/inbox`) ; approbation ou rejet
  motivé (`POST /workflow/tasks/{id}/approve|reject`).
- **Signature électronique simple** : identité + horodatage + empreinte SHA-256 du document approuvé.
- **Pas d'auto-approbation** : l'initiateur ne peut pas approuver sa propre demande (SoD).
- **Délégations datées** (`/workflow/delegations`) : un approbateur délègue ses tâches pendant une absence.
- **Escalade** des tâches en retard (`erp.workflow.escalation-interval`).
- Le module métier écoute `WorkflowCompleted` pour faire avancer son document (ex. DA approuvée → convertible en BC).

![Boîte « À valider » unifiée](../img/ecrans/acc-03-a-valider.jpg)

## 6. Journal d'audit (`AuditTrail`)

Voir [T05 §4](T05-autorisations-securite.md#4-journal-daudit-chaîné). API : `GET /audit` (filtres), `POST /audit/verify`,
`GET /audit/export`.

## 7. GED et pièces jointes (`DocumentStore`)

- Documents rattachés à un objet métier (type, identifiant) ou classés librement, avec **versions**
  (`platform.document_version`), empreinte SHA-256, type MIME, taille (≤ 100 Mo), auteur.
- Stockage binaire : système de fichiers ou S3 / MinIO ([T02 §3.3](T02-environnements.md#33-stockage-des-documents)) ;
  métadonnées en base.
- **Registre de la société** (écran **GED**, `GET /dms/register?companyId=&q=&entityType=&docType=&page=&size=`) :
  liste paginée, la plus récente d'abord, recherche plein texte (titre, nom de fichier, texte extrait), filtres par
  objet rattaché et type de document ; détail (version, empreinte, déposant, conservation) et téléchargement.
- Recherche plein texte (`GET /dms/search`), liste des pièces d'un objet (`GET /dms/documents?entityType=&entityId=`),
  nouvelle version (`POST /dms/documents/{id}/versions`), contenu (`GET /dms/documents/{id}/content`, empreinte
  recontrôlée à chaque lecture : `DOCUMENT_INTEGRITY_VIOLATION` si le fichier a été altéré).
- Droits : `platform:dms:read` (registre, lecture, téléchargement — permission sensible, à réserver aux rôles qui
  en ont besoin : qualité, RH, audit), `platform:dms:create` (dépôt : magasin, chef d'équipe, portail fournisseur…),
  `platform:dms:update` (versions), `platform:dms:admin` (suppression, refusée pendant la conservation légale ou sous
  gel juridique : `DOCUMENT_UNDER_RETENTION`).
- Utilisé pour : preuves de livraison émargées, relevés bancaires, justificatifs de notes de frais, factures
  fournisseurs déposées par le portail, documents qualité, archives de réversibilité.

![Registre GED](../img/ecrans/plt-01-ged.jpg)

![Détail d'un document](../img/ecrans/plt-03-ged-detail.jpg)

## 8. Notifications (`Notifications`)

- Destinataires : un utilisateur, **tous les titulaires d'un rôle**, ou un **webhook** (abonnement
  `platform.webhook_subscription`).
- Canal application (cloche / boîte de réception, compteur non lu) et e-mail si `ERP_MAIL_ENABLED=true`.
- Exemples : alerte KPI au rôle responsable, incident d'interface, excursion de température à la qualité, conflit SoD
  à la sécurité, DA proposée par la maintenance aux acheteurs.

## 9. Imports CSV / XLSX

- Assistant générique : **Administration → Imports** (`POST /platform/imports/{objectType}`), modèle Excel des
  colonnes attendues (`GET /imports/types/{objectType}/template`).
- **Simulation** (`simulation=true`) : valide tout sans rien enregistrer et liste les rejets ligne par ligne.
- **Idempotent** sur une clé naturelle (ex. code article) : relancer le même fichier ne crée pas de doublon.
- Rejets conservés (`platform.import_rejection`) et téléchargeables.
- Types livrés : `masterdata.item` (articles), `masterdata.partner` (tiers), `inventory.opening-stock` (reprise du stock
  initial par lot et emplacement, comptabilisée `INVENTORY_OPENING`).
- Tout type d'import est aussi une **interface entrante** `import:<objectType>` ([T07 §4](T07-api-integration.md#4-interfaces-entrantes)).

![Imports](../img/ecrans/adm-08-imports.jpg)

## 10. Recherche globale, vues et favoris

- Barre de recherche de l'en-tête : chaque module publie un `SearchProvider` (articles, tiers, documents…) ; résultats
  filtrés par les droits (`GET /platform/search?q=`), index trigrammes pour la recherche par sous-chaîne.
- **Vues enregistrées** (filtres et tris d'une liste, `platform.saved_view`) et **favoris** par utilisateur.

![Recherche globale](../img/ecrans/acc-04-recherche.jpg)

## 11. Assistance (helpdesk)

Tickets d'assistance (`/platform/helpdesk/tickets`) : création par tout utilisateur, affectation, résolution,
commentaires, SLA contrôlé (`erp.helpdesk.sla-check-interval`), statistiques et indicateur au tableau de bord DSI.

![Assistance](../img/ecrans/plt-02-assistance.jpg)

## 12. Console d'administration

**Administration → Console** :

- état technique (version, environnement, base, événements en attente dans l'outbox) ;
- **tâches planifiées** : dernières exécutions (durée, statut, message), relance manuelle
  (`POST /console/jobs/{name}/run`) ;
- **républication** des événements de domaine non traités (`POST /console/events/republish`) ;
- **exports CSV** journalisés : utilisateurs, affectations, permissions, règles SoD, paramètres, règles de contrôle,
  exécutions des tâches.

![Console d'administration](../img/ecrans/adm-09-console.jpg)

## 13. Exploitation

Sauvegardes déclarées, exercices PRA, journal des déploiements, export de réversibilité : voir
[T10 — Exploitation](T10-exploitation.md).

## 14. Internationalisation

- Libellés de l'interface : `frontend/public/i18n/{fr,ar,en}.json` (mêmes clés, test `translations.spec.ts`).
- Messages d'erreur métier : `i18n/<module>_messages_{fr,ar,en}.properties` ; la langue est celle de l'en-tête
  `Accept-Language` (envoyé par l'interface selon la langue choisie).
- Libellés de données (rôles, KPI, tableaux de bord, comptes) stockés en trois langues (`label_fr`, `label_ar`,
  `label_en`).
- Arabe : `<html dir="rtl" lang="ar">`, menu à droite, mise en page miroir.

![Interface en arabe (droite à gauche)](../img/demo/DSI-163-01-auditeur-arabe.jpg)

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
