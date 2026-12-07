---
title: F00 — Prise en main de D&D ERP
version: 1.0
owner: Chef de projet D&D
author: D&D Data&Development
reviewer: DSI INALCA
reviewed: 2026-12-07
---
# F00 — Prise en main de D&D ERP

Ce chapitre s'adresse à tous les utilisateurs : connexion, navigation, écrans communs, langues et règles générales
de fonctionnement. Les chapitres F01 à F12 décrivent ensuite chaque domaine métier.

## 1. Se connecter

1. Ouvrir l'adresse de l'ERP (DEV : `http://localhost:8081`, recette et production : l'adresse publiée par la DSI).
2. L'ERP redirige vers la page de connexion unique (Keycloak, royaume `dd-erp`). Saisir l'identifiant et le mot de
   passe.
3. Pour les rôles sensibles (finance, administration, sécurité, paie, direction…), Keycloak demande ensuite un
   **code à usage unique** (application d'authentification : Google Authenticator, FreeOTP, Microsoft
   Authenticator…). À la première connexion, Keycloak affiche le QR code à scanner.
4. Après connexion, l'ERP ouvre le tableau de bord personnel.

| Page de connexion | Second facteur (code OTP) |
|---|---|
| ![Connexion Keycloak](../img/ecrans/auth-01-keycloak-connexion.jpg) | ![Code à usage unique](../img/ecrans/auth-02-keycloak-otp.jpg) |

Un mot de passe erroné ou un code faux est refusé ; après plusieurs échecs le compte est temporairement verrouillé
(protection contre la force brute, voir [T04](../technique/T04-authentification-keycloak.md)).

| Mot de passe refusé | Code OTP refusé |
|---|---|
| ![Mot de passe refusé](../img/demo/wrong-password-is-refused-02-anonyme-mot-de-passe-refuse.jpg) | ![Code refusé](../img/demo/EXT-0409-02-anonyme-code-otp-refuse.jpg) |

**Se déconnecter** : menu utilisateur (initiales en haut à droite) → *Se déconnecter*. La session unique est fermée
pour toutes les applications du royaume.

![Menu utilisateur](../img/demo/sign-out-ends-the-01-direction-menu-utilisateur.jpg)

### Comptes de démonstration (DEV et recette uniquement)

Mot de passe commun : `DemoErp2026!` ; secret OTP partagé des rôles MFA : `DemoErpOtpSecret2026` (base32
`IRSW232FOJYE65DQKNSWG4TFOQZDAMRW`). Ces comptes ne sont jamais créés en production.

| Utilisateur | Rôle | Utilisation type |
|---|---|---|
| `admin` | Administrateur ERP | paramétrage, interfaces, console |
| `secadmin` | Administrateur sécurité | droits, SoD, validation des interfaces et clients API |
| `direction` | Direction générale | tableaux de bord, signatures, dépassements |
| `daf` | Key user finance (DAF) | signatures, avoirs, déblocage crédit, validation KPI |
| `ku-finance`, `comptable`, `chef-comptable` | Finance | paramétrage, saisie, validation |
| `tresorier` | Trésorier | paiements, rapprochement, encaissements |
| `cdg` | Contrôle de gestion | analytique, inventaires, clôture OF, KPI |
| `acheteur`, `fournisseur-emb` | Achats, portail fournisseur | commandes, consultation |
| `magasinier`, `chef-entrepot`, `ku-stocks` | Stocks et entrepôt | réception, préparation, expédition, reprise de stock |
| `commercial`, `ku-commercial`, `client-gros` | Ventes, portail client | commandes, remises, caisse, portail |
| `planificateur`, `chef-atelier` | Production | OF, CBN, lancement, déclarations |
| `technicien-cq`, `resp-qualite`, `ku-qualite` | Qualité | contrôles, NC, CAPA, libération |
| `resp-maintenance`, `technicien`, `ku-maintenance` | Maintenance | DI, OT, permis, clôture |
| `ku-rh`, `manager-rh`, `gest-paie`, `salarie` | RH et paie | dossiers, paie, libre-service |
| `auditeur` | Auditeur (lecture seule) | consultation, journal d'audit |

La liste complète des 32 rôles et de leurs droits est en [annexe A1](../annexes/A1-roles.md) et
[A2](../annexes/A2-permissions.md).

## 2. L'écran d'accueil

![Accueil du contrôle de gestion](../img/ecrans/acc-02-accueil-cdg.jpg)

| Zone | Contenu |
|---|---|
| Menu latéral (gauche, à droite en arabe) | *Tableau de bord*, *À valider* (compteur), puis les domaines regroupés : **Socle** (Référentiels, Administration, GED, Support ERP), **Finance**, **Approvisionnement & stocks**, **Commerce**, **Opérations**, **Personnel**, **Pilotage & intégration**. Seuls les domaines autorisés par les rôles de l'utilisateur sont utilisables. Le bouton en haut de la barre réduit le menu en icônes. |
| Barre supérieure | recherche globale, **sélecteur de société**, notifications (cloche), thème clair / sombre, langue, menu utilisateur |
| Tableau de bord | indicateurs personnels (tâches à valider, notifications non lues, documents en cours, alertes), accès rapide aux domaines, rappel de la session (utilisateur, rôles) |
| Pied de page | version de l'ERP et environnement (`DEV`, `RECETTE` ; rien en `PROD`) |

Le contenu du tableau de bord dépend du rôle :

| Administrateur | Magasinier | Direction |
|---|---|---|
| ![Accueil admin](../img/ecrans/acc-01-accueil-admin.jpg) | ![Accueil magasinier](../img/ecrans/acc-08-accueil-magasinier.jpg) | ![Accueil direction](../img/ecrans/acc-09-accueil-direction.jpg) |

## 3. Écrans et comportements communs

### 3.1 « À valider » (boîte de travail)

Toutes les étapes de workflow assignées à l'utilisateur ou à l'un de ses rôles (approbation d'une demande d'achat,
d'un tarif, d'une nomenclature…) apparaissent dans **À valider**. Chaque ligne permet d'ajouter un commentaire puis
d'**Approuver** ou de **Rejeter** ; le document passe à l'étape suivante du circuit ou à son statut final.

![À valider](../img/ecrans/acc-03-a-valider.jpg)

### 3.2 Recherche globale

La zone *Rechercher un article, un tiers, un document…* interroge tous les modules autorisés dès 2 caractères
(articles, tiers, commandes, factures, lots…) ; un clic ouvre la fiche.

![Recherche globale](../img/ecrans/acc-04-recherche.jpg)

### 3.3 Listes

Toutes les listes sont **paginées côté serveur** (50 lignes par défaut, 10 à 200), triables par colonne et filtrables
(zones au-dessus de la liste). Il n'existe aucune limite de volume. Un clic sur une ligne ouvre le détail.

### 3.4 Statuts, validations et messages

- Un document suit un cycle de statuts affiché en pastille (Brouillon → Soumis / En approbation → Validé…).
- Un document **validé n'est plus modifiable** : on le corrige par un document inverse (extourne, avoir,
  contre-passation, mouvement inverse).
- Les contrôles internes (PCI) et la **séparation des tâches** (SoD) sont bloquants : une action interdite affiche un
  message rouge en bas de l'écran expliquant la règle (ex. *« Accès refusé : permission sales:discount:validate
  requise »*, *« PCI 4 : BL émargé obligatoire »*). Le message est traduit dans la langue de l'utilisateur ; son
  code est listé en [annexe A10](../annexes/A10-codes-erreur.md).
- Les motifs (≥ 10 caractères) sont exigés pour les décisions sensibles (dérogation, rejet, déblocage…).
- Deux utilisateurs modifiant le même document : le second reçoit *« modifié entre-temps, rechargez »* (verrouillage
  optimiste).

### 3.5 Société courante

Le sélecteur de société (barre supérieure) fixe la société sur laquelle on travaille ; chaque écran et chaque calcul
sont filtrés sur elle. Un utilisateur ne voit que les sociétés (et sites, entrepôts, centres de coût…) de la portée
de ses affectations de rôles.

### 3.6 Langues et thème

Le menu de langue propose **Français** (défaut), **العربية** (interface entière de droite à gauche) et **English**. Le
choix est mémorisé. Le thème sombre se bascule par l'icône lune / soleil.

| Arabe (RTL) | Anglais | Thème sombre |
|---|---|---|
| ![Arabe](../img/ecrans/acc-11-arabe-accueil.jpg) | ![Anglais](../img/demo/DSI-163-02-auditeur-anglais.jpg) | ![Sombre](../img/ecrans/acc-06-theme-sombre.jpg) |

| Menu de langue | Liste des commandes en arabe |
|---|---|
| ![Menu de langue](../img/ecrans/acc-10-menu-langue.jpg) | ![Ventes en arabe](../img/ecrans/acc-07-arabe-ventes.jpg) |

Les montants, dates et nombres suivent la langue (`1 234,56` en français). La devise de référence est le dinar
(DZD) ; l'euro et le dollar sont gérés avec des cours datés.

### 3.7 Mobile et terminaux

L'interface est une application web progressive (PWA) installable. Sur téléphone ou terminal de manutention, le menu
devient un tiroir et l'écran **Entrepôt → Terminal mobile** offre des cibles tactiles larges, la lecture code-barres
(douchette ou caméra) et un mode hors ligne avec synchronisation (voir [F05](F05-stocks-entrepot.md)).

### 3.8 Pièces jointes et GED

Les documents justificatifs (BL émargés, factures, certificats, feuilles d'émargement…) sont déposés depuis l'écran
du document ; ils sont stockés dans la **GED** avec version, empreinte et droits (voir [F01](F01-administration.md#6-ged-et-support)).

## 4. Règles générales à connaître

| Règle | Conséquence pour l'utilisateur |
|---|---|
| Double unité | les flux physiques demandent pièces / colis **et** poids réel (kg) ; un écart au-delà de la tolérance de l'article est refusé |
| Numérotation | les numéros sont attribués à la validation, sans trou, selon le format paramétré (ex. `PURCHASE_ORDER-2026-000001`) |
| Piste d'audit | chaque modification est journalisée (qui, quand, avant / après) dans un journal chaîné infalsifiable |
| Moindre privilège | un bouton peut être visible mais l'action refusée si le rôle n'a pas la permission |
| Quatre yeux | la plupart des validations doivent être faites par un autre utilisateur que l'auteur |

## Historique
| Version | Date | Auteur | Modification |
|---|---|---|---|
| 1.0 | 2026-12-07 | D&D Data&Development | Création (documentation détaillée) |
