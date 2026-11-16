# MediRDV — Prompts Stitch, un par écran

Ces prompts produisent des maquettes **directement transposables en Angular Material 3**. Stitch étant un outil
Google, il connaît bien Material Design 3 : en lui demandant explicitement ces composants, on obtient des écrans
qu'on pourra coder sans tout réinventer en CSS.

## Mode d'emploi

1. Crée **un seul projet Stitch** pour tous les écrans, afin qu'il garde le même style.
2. Lance d'abord le **prompt 0** (système de design). Il fixe les couleurs, la typographie et les composants communs.
3. Lance ensuite les prompts 1 à 6, **dans l'ordre**, dans le même projet.
4. Exporte chaque écran en PNG dans `docs/maquettes/`, avec le nom indiqué (`01-connexion.png`…).

Chaque prompt rappelle les éléments de style essentiels : il fonctionne aussi seul si Stitch perd le contexte.

Sous chaque prompt, la section **« Côté Angular »** n'est pas à copier dans Stitch : elle t'indique ce que
l'écran deviendra dans le code.

---

## Prompt 0 — Système de design

```
Crée le système de design de « MediRDV », une application web de prise de rendez-vous pour une clinique. Toute l'interface est en français. Le système doit reposer strictement sur Material Design 3, pour être implémenté avec Angular Material.

Produis une planche de référence qui montre :

1. Couleurs (thème Material 3 clair)
- Primaire : bleu médical #1E5AA8
- Tertiaire (accent) : bleu-vert #14B8A6
- Erreur : rouge Material par défaut
- Surfaces : blanc et gris très clair (#F7F9FC), texte gris anthracite

2. Typographie
- Police Inter, échelle typographique Material 3 (Display, Headline, Title, Body, Label)

3. Composants, avec leurs états normal, survol, désactivé et erreur
- Boutons : plein (filled), tonal, contour (outlined), texte, et bouton icône
- Champs de saisie au style « outlined », avec libellé flottant, texte d'aide et message d'erreur
- Liste déroulante (select), cases de filtre en puces (filter chips), boutons segmentés (segmented buttons)
- Carte (card) au style « outlined », onglets (tabs), tableau de données, barre de navigation supérieure (top app bar), barre de navigation latérale (navigation drawer), boîte de dialogue, notification temporaire en bas de l'écran (snackbar)

4. Badges de statut d'un rendez-vous, sous forme de puces (chips) non cliquables, avec une icône et le texte, jamais la couleur seule :
- Réservé : gris-bleu, icône horloge
- Confirmé : bleu, icône coche
- Arrivé : ambre, icône personne
- Terminé : vert, icône double coche
- Annulé : rouge clair, icône croix, texte barré
- Absent : rouge foncé, icône personne barrée

5. Grille et espacements
- Espacements multiples de 8 px, coins arrondis Material 3 (12 px pour les cartes)
- Trois tailles d'écran : mobile (moins de 600 px), tablette (600 à 959 px), ordinateur (960 px et plus)
```

**Côté Angular**
- Les couleurs deviennent un **thème Angular Material** défini une seule fois en SCSS (`mat.theme(...)`) :
  tous les composants l'adoptent automatiquement.
- Les badges de statut deviendront **un composant partagé** `app-badge-statut`, qui prend un statut en entrée
  (`input()`) et choisit la couleur, l'icône et le libellé. Utilisé sur 4 écrans, écrit une seule fois.
- Les trois tailles correspondent aux points de rupture de `BreakpointObserver` (Angular CDK) :
  `Handset`, `Tablet`, `Web`.

---

## Prompt 1 — Connexion et inscription

Fichier : `01-connexion.png`

```
Écran de connexion et d'inscription de « MediRDV », application de rendez-vous d'une clinique. Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC.

Produis deux versions : mobile (390 px de large) et ordinateur (1440 px).

Mise en page
- Ordinateur : une carte Material centrée de 420 px de large sur fond gris clair, logo « MediRDV » au-dessus.
- Mobile : le formulaire occupe toute la largeur avec 16 px de marge, sans carte.

Contenu
- Deux onglets en haut de la carte : « Se connecter » et « Créer un compte ».
- Onglet « Se connecter » : champ « Email » (outlined), champ « Mot de passe » (outlined) avec bouton icône œil pour afficher ou masquer, bouton plein « Se connecter » sur toute la largeur.
- Onglet « Créer un compte » : champs Nom et Prénom côte à côte sur ordinateur et l'un sous l'autre sur mobile, puis Téléphone, Email, Mot de passe avec le texte d'aide « 8 caractères minimum », bouton plein « Créer mon compte ».

États à montrer
- Erreur de connexion : bandeau d'erreur au-dessus du formulaire « Email ou mot de passe incorrect ».
- Erreur d'inscription : le champ Email en état d'erreur avec le message « Cet email est déjà utilisé ».
- Bouton en cours de chargement : petit indicateur circulaire dans le bouton.
```

**Côté Angular**
- Routes `/connexion` et `/inscription`, deux composants standalone (ou un seul avec `mat-tab-group`).
- Formulaires réactifs (`FormGroup`) avec `Validators.required`, `Validators.email`, `Validators.minLength(8)` :
  les messages d'erreur s'affichent dans `<mat-error>`.
- Le message « Email ou mot de passe incorrect » vient de la réponse 401 de l'API, jamais d'une vérification
  côté front (RG : ne pas dire quel champ est faux).
- Composants Material : `mat-card`, `mat-tab-group`, `mat-form-field` (appearance `outline`), `mat-icon-button`,
  `mat-progress-spinner`.

---

## Prompt 2 — Recherche de médecin (patient)

Fichier : `02-recherche-medecin.png`

```
Écran « Trouver un médecin » de « MediRDV », côté patient. Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC.

Produis deux versions : mobile (390 px) et ordinateur (1440 px).

Structure commune aux écrans patient
- Barre supérieure (top app bar) : logo « MediRDV » à gauche ; liens « Trouver un médecin » (actif) et « Mes rendez-vous » ; à droite un bouton icône avatar ouvrant un menu (Mon profil, Se déconnecter).
- Sur mobile, les liens sont remplacés par une barre de navigation en bas de l'écran (navigation bar) à 2 destinations avec icônes : Rechercher, Mes rendez-vous.

Contenu
- Titre « Trouver un médecin ».
- Zone de filtres : champ de recherche outlined avec icône loupe « Nom du médecin », et liste déroulante outlined « Spécialité » (Toutes, Médecine générale, Cardiologie, Dermatologie). Sur ordinateur, sur une ligne ; sur mobile, empilés.
- Nombre de résultats : « 3 médecins ».
- Grille de cartes médecin : 3 colonnes sur ordinateur, 1 colonne sur mobile. Chaque carte outlined contient : avatar rond avec initiales, nom (Dr Claire Lefèvre), spécialité, ligne « Prochain créneau : demain à 09:30 » avec icône calendrier, bouton tonal « Voir les créneaux ».

Médecins : Dr Claire Lefèvre (Médecine générale), Dr Karim Benali (Cardiologie), Dr Sophie Martin (Dermatologie).

États à montrer
- Aucun résultat : icône de recherche grisée, texte « Aucun médecin ne correspond à votre recherche » et bouton texte « Effacer les filtres ».
- Chargement : cartes squelettes grises animées.
```

**Côté Angular**
- Route `/medecins`. Composant de page `RechercheMedecinComponent` + composant réutilisable `app-carte-medecin`.
- La barre supérieure et la navigation mobile appartiennent au **layout patient**, un composant parent avec
  `<router-outlet>` : tu ne la codes qu'une fois pour tous les écrans patient.
- Les filtres sont des `FormControl` ; leur changement de valeur déclenche l'appel API, avec `debounceTime`
  sur le champ nom pour ne pas appeler l'API à chaque frappe.
- Composants Material : `mat-toolbar`, `mat-menu`, `mat-form-field`, `mat-select`, `mat-card`, `mat-button`.

---

## Prompt 3 — Profil du médecin et réservation (patient)

Fichier : `03-reservation.png`

```
Écran de réservation d'un rendez-vous de « MediRDV », côté patient. Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC. Même barre supérieure patient que l'écran « Trouver un médecin ».

Produis deux versions : mobile (390 px) et ordinateur (1440 px).

Contenu
- Lien retour « ← Retour aux résultats ».
- En-tête : avatar avec initiales, « Dr Karim Benali », spécialité « Cardiologie », durée « Consultation de 30 min ».
- Section « Choisissez un créneau » :
  - Sélecteur de semaine avec flèches précédent / suivant et le libellé « Semaine du 23 au 29 novembre ».
  - Sur ordinateur : 7 colonnes, une par jour (« lun. 23 nov. »…), avec sous chaque jour des boutons outlined d'horaires (09:00, 09:30, 10:00…). Les jours sans créneau affichent « Aucun créneau » en gris.
  - Sur mobile : boutons segmentés (segmented buttons) défilant horizontalement pour choisir le jour, puis une grille de boutons d'horaires sur 3 colonnes.
  - Le créneau sélectionné est un bouton plein bleu.
- Récapitulatif :
  - Sur ordinateur : carte fixe à droite.
  - Sur mobile : panneau qui remonte du bas de l'écran (bottom sheet).
  - Contenu : médecin, date et heure en toutes lettres (« Lundi 23 novembre à 09:30 »), champ outlined multiligne « Motif de la consultation » obligatoire avec compteur « 0 / 255 », bouton plein « Confirmer le rendez-vous », bouton texte « Annuler ».

États à montrer
- Motif vide après clic sur Confirmer : champ en erreur « Le motif est obligatoire ».
- Créneau pris entre-temps : notification en bas de l'écran (snackbar) « Ce créneau vient d'être réservé. Choisissez-en un autre. » et le créneau disparaît de la grille.
- Succès : boîte de dialogue « Rendez-vous réservé » avec le récapitulatif et le bouton « Voir mes rendez-vous ».
- Médecin sans disponibilité : texte « Aucun créneau disponible pour le moment ».
```

**Côté Angular**
- Route `/medecins/:id`. L'identifiant se lit avec `input()` grâce à `withComponentInputBinding()` du routeur.
- Composant réutilisable `app-selecteur-creneau` : il reçoit la liste des créneaux et **émet** le créneau choisi
  (`output()`). Il resservira pour le **report** (P6) et pour la **réservation par la secrétaire** (SE5).
- Les créneaux arrivent de l'API en UTC (`Instant`) ; l'affichage en heure de Paris se fait avec le pipe `date`
  et le fuseau de la clinique (RG-13).
- Le message « créneau pris » correspond à la réponse **409 Conflict** de l'API (ADR 0001), interceptée et
  affichée avec `MatSnackBar`.
- Composants Material : `mat-button-toggle-group`, `mat-bottom-sheet`, `mat-dialog`, `mat-snack-bar`,
  `mat-form-field` avec `matInput` et `cdkTextareaAutosize`.

---

## Prompt 4 — Mes rendez-vous (patient)

Fichier : `04-mes-rendez-vous.png`

```
Écran « Mes rendez-vous » de « MediRDV », côté patient. Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC. Même barre supérieure patient, lien « Mes rendez-vous » actif. Mêmes badges de statut que le système de design.

Produis deux versions : mobile (390 px) et ordinateur (1440 px).

Contenu
- Titre « Mes rendez-vous », bouton plein « Prendre un rendez-vous » à droite (sur mobile : bouton flottant rond « + » en bas à droite).
- Deux onglets : « À venir (3) » et « Passés (5) ».
- Onglet « À venir » : liste de cartes outlined, une par rendez-vous, sur une colonne (largeur max 720 px, centrée sur ordinateur). Chaque carte contient :
  - à gauche un bloc date (« 23 » en grand, « nov. » en dessous) ;
  - au centre : heure « 09:30 – 10:00 », médecin « Dr Karim Benali », spécialité, motif en texte secondaire ;
  - à droite le badge de statut ;
  - en bas, des boutons texte « Reporter » et « Annuler ».
- Exemples :
  1. Lundi 23 novembre, 09:30, Dr Karim Benali, Cardiologie, « Douleur thoracique », Confirmé.
  2. Aujourd'hui, 14:00, Dr Claire Lefèvre, Médecine générale, « Renouvellement d'ordonnance », Réservé : les boutons Reporter et Annuler sont désactivés, avec en dessous une ligne d'information avec icône « Annulation et report impossibles moins de 2 h avant le rendez-vous ».
  3. Jeudi 3 décembre, 11:00, Dr Sophie Martin, Dermatologie, « Éruption cutanée », Réservé.
- Onglet « Passés » : même carte, sans boutons, avec les statuts Terminé, Annulé et Absent.

États à montrer
- Dialogue de confirmation d'annulation : titre « Annuler ce rendez-vous ? », récapitulatif, boutons « Garder le rendez-vous » (texte) et « Oui, annuler » (plein, couleur d'erreur).
- Aucun rendez-vous à venir : icône calendrier, texte « Vous n'avez aucun rendez-vous à venir » et bouton « Trouver un médecin ».
```

**Côté Angular**
- Route `/mes-rendez-vous`. Composant de page + composant réutilisable `app-carte-rendez-vous`.
- Le bouton désactivé moins de 2 h avant est **un confort d'affichage** : la vraie règle (RG-02) est appliquée
  par l'API. Le front calcule `peutAnnuler` avec un `computed()` à partir de la date du rendez-vous.
- « Reporter » ouvre un `mat-dialog` qui réutilise `app-selecteur-creneau` (écran 3).
- Le dialogue de confirmation est un petit composant générique `app-dialogue-confirmation`, réutilisable partout.
- Composants Material : `mat-tab-group`, `mat-card`, `mat-chip` (badge), `mat-dialog`, `mat-fab`.

---

## Prompt 5 — Agenda du médecin

Fichier : `05-agenda-medecin.png`

```
Écran « Mon agenda » de « MediRDV », côté médecin, pour ordinateur (1440 px). Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC. Mêmes badges de statut que le système de design.

Structure commune aux écrans du personnel
- Barre de navigation latérale gauche (navigation drawer) permanente de 256 px : logo « MediRDV », puis entrées avec icône « Mon agenda » (actif) et « Mes disponibilités » ; en bas, nom « Dr Karim Benali », rôle « Médecin » et bouton « Se déconnecter ».
- Barre supérieure : titre de la page à gauche.

Contenu
- Barre d'outils : boutons « Aujourd'hui », flèches précédent / suivant, libellé « 23 – 29 novembre 2026 », et à droite des boutons segmentés « Jour » / « Semaine » (Semaine actif).
- Grille de la semaine, simple et régulière : 1 colonne d'heures (08:00 à 18:00, une ligne par demi-heure) et 5 colonnes de jours (lundi à vendredi), lignes de séparation fines. Le jour courant a son en-tête surligné en bleu clair.
- Les rendez-vous sont des blocs à coins arrondis placés dans la grille, de la hauteur de leur durée, avec une bordure gauche colorée selon le statut. Chaque bloc affiche l'heure, le nom du patient et le motif tronqué.
- Exemples : lundi 09:00 Lucas Moreau « Contrôle annuel » Confirmé ; lundi 09:30 Aïcha Diallo « Douleur thoracique » Arrivé ; lundi 10:30 Thomas Bernard « Essoufflement » Réservé ; mercredi 14:00 Inès Rousseau « Suivi tension » Terminé.
- Panneau latéral droit de 360 px, affiché quand on clique un rendez-vous (celui d'Aïcha Diallo) : nom du patient, téléphone, date et heure, motif complet, badge de statut, et bouton plein « Marquer comme terminé » (visible seulement pour un rendez-vous au statut Arrivé).

État à montrer
- Vue « Jour » : une seule colonne large, même panneau latéral.
```

**Côté Angular**
- Route `/medecin/agenda`, protégée par un **guard** qui vérifie le rôle MEDECIN (S2).
- La structure (barre latérale + `<router-outlet>`) est le **layout du personnel**, partagé avec la secrétaire :
  seules les entrées du menu changent selon le rôle.
- **Angular Material n'a pas de composant d'agenda.** La grille sera codée en **CSS Grid** : une ligne par
  demi-heure, et chaque bloc placé avec `grid-row: début / fin` calculé à partir de ses heures. C'est pour ça
  que le prompt demande une grille « simple et régulière ». Alternative : la librairie `angular-calendar`
  (décision à prendre plus tard, éventuellement par une ADR).
- Composants Material : `mat-sidenav-container` (mode `side` pour la navigation, mode `over` ou `side` en
  position `end` pour le détail), `mat-button-toggle-group`, `mat-chip`.

---

## Prompt 6 — Tableau du jour de la secrétaire

Fichier : `06-tableau-secretaire.png`

```
Écran « Tableau du jour » de « MediRDV », côté secrétaire, pour ordinateur (1440 px). Interface en français, Material Design 3 strict (Angular Material), même système de design que précédemment : primaire bleu #1E5AA8, accent bleu-vert #14B8A6, police Inter, fond #F7F9FC. Mêmes badges de statut que le système de design.

Structure
- Même barre de navigation latérale gauche que l'agenda du médecin, avec les entrées « Tableau du jour » (actif), « Tous les rendez-vous » et « Patients » ; en bas « Fatou Ndiaye », rôle « Secrétaire », bouton « Se déconnecter ».

Contenu
- En-tête : titre « Lundi 23 novembre 2026 », bouton plein « Réserver pour un patient » à droite.
- Ligne de 4 cartes indicateurs : « Rendez-vous : 18 », « Arrivés : 5 », « En attente : 11 », « Absents : 2 ».
- Barre de filtres : liste déroulante outlined « Médecin » (Tous les médecins, Dr Lefèvre, Dr Benali, Dr Martin), filtres en puces pour les statuts (Réservé, Confirmé, Arrivé, Terminé, Annulé, Absent), champ de recherche « Rechercher un patient ».
- Tableau de données Material, trié par heure, en-têtes de colonnes cliquables pour le tri : Heure, Patient, Médecin, Motif, Statut (badge), Actions.
- La colonne Actions affiche les boutons texte pertinents selon le statut :
  - Réservé : « Confirmer », « Arrivé », et un menu « ⋮ » contenant « Absent » et « Annuler » ;
  - Confirmé : « Arrivé », et un menu « ⋮ » avec « Absent » et « Annuler » ;
  - Arrivé : « Terminer » ;
  - Terminé, Annulé, Absent : aucune action.
- Au moins 8 lignes réalistes, mélangeant les 3 médecins et tous les statuts. Médecins : Dr Claire Lefèvre, Dr Karim Benali, Dr Sophie Martin. Patients : Lucas Moreau, Aïcha Diallo, Thomas Bernard, Inès Rousseau, Hugo Petit, Léa Garnier, Mamadou Sow, Camille Robert.
- Pagination Material en bas du tableau.

États à montrer
- Notification en bas de l'écran (snackbar) après un changement de statut : « Aïcha Diallo marquée comme arrivée », sans bouton d'action.
- Dialogue de confirmation avant les actions définitives « Absent » et « Annuler » : titre « Marquer Thomas Bernard comme absent ? », boutons « Retour » (texte) et « Confirmer » (plein).
- Dialogue « Réserver pour un patient » : champ de recherche de patient avec suggestions (autocomplete) par nom ou email, liste déroulante du médecin, puis le sélecteur de créneaux de l'écran de réservation patient, champ « Motif » obligatoire, bouton « Réserver ».
```

**Côté Angular**
- Route `/secretariat/jour`, guard sur le rôle SECRETAIRE.
- Le tableau est un `mat-table` avec `MatSort` (tri) et `MatPaginator` (pagination). Le tri et la pagination
  seront faits **côté serveur** (S5 du plan : « pagination et filtres »), en passant `page`, `size` et `sort` à
  l'API Spring (`Pageable`).
- Les actions affichées selon le statut reflètent **RG-04**. Le front ne fait que masquer les boutons
  impossibles ; l'API refuse de toute façon les transitions interdites.
- Le dialogue de réservation réutilise `app-selecteur-creneau` (écran 3) : c'est l'intérêt de l'avoir isolé.
- **Pas de bouton « Annuler » dans la snackbar** (décision du 16/11/2026) : RG-04 n'autorise aucun retour en
  arrière entre statuts. Pour limiter les erreurs, les actions qui mènent à un état final (Absent, Annulé)
  passent par `app-dialogue-confirmation` ; « Arrivé » reste en un clic car c'est l'action la plus fréquente.
- Composants Material : `mat-table`, `mat-sort`, `mat-paginator`, `mat-chip-listbox`, `mat-select`,
  `mat-autocomplete`, `mat-menu`, `mat-dialog`, `mat-snack-bar`.

---

## Composants partagés qui ressortent des maquettes

| Composant | Utilisé dans | Rôle |
| --- | --- | --- |
| `app-badge-statut` | écrans 4, 5, 6 | Couleur, icône et libellé d'un statut |
| `app-carte-medecin` | écran 2 | Résumé d'un médecin dans les résultats |
| `app-selecteur-creneau` | écrans 3, 4 (report), 6 (réservation) | Affiche les créneaux et émet celui choisi |
| `app-carte-rendez-vous` | écran 4 | Résumé d'un rendez-vous patient |
| `app-dialogue-confirmation` | écrans 4, 6 | Confirmation générique d'une action |
| Layout patient | écrans 2, 3, 4 | Barre supérieure + navigation mobile |
| Layout personnel | écrans 5, 6 | Barre latérale selon le rôle |
