# MediRDV — Maquettes

Maquettes générées avec Google Stitch le 16 novembre 2026, à partir de [`prompts-stitch.md`](prompts-stitch.md).

> **Une maquette est une référence visuelle, pas une spécification.**
> La source de vérité fonctionnelle reste [`../user-stories.md`](../user-stories.md) et
> [`../modele-donnees.md`](../modele-donnees.md). En cas de désaccord, ce sont eux qui ont raison.
> Tout élément listé dans la section « À ne pas implémenter » est à ignorer pendant le développement.

## 1. Écrans

| Fichier | Écran | Stories | Sprint |
| --- | --- | --- | --- |
| [`00-systeme-design.png`](00-systeme-design.png) | Planche du système de design (couleurs, typographie, composants, badges) | — | S1 |
| [`01-connexion-desktop.png`](01-connexion-desktop.png), [`01-connexion-mobile.png`](01-connexion-mobile.png) | Connexion | P1 | S2 |
| [`01-inscription-desktop.png`](01-inscription-desktop.png) | Inscription patient | P1 | S2 |
| [`02-recherche-medecin-desktop.png`](02-recherche-medecin-desktop.png), [`02-recherche-medecin-mobile.png`](02-recherche-medecin-mobile.png) | Trouver un médecin | P2 | S4 |
| [`03-reservation-desktop.png`](03-reservation-desktop.png), [`03-reservation-mobile.png`](03-reservation-mobile.png) | Profil du médecin et réservation | P3, P4 | S3, S4 |
| [`04-mes-rendez-vous-desktop.png`](04-mes-rendez-vous-desktop.png), [`04-mes-rendez-vous-mobile.png`](04-mes-rendez-vous-mobile.png) | Mes rendez-vous | P5, P6, P7 | S4 |
| [`05-agenda-medecin-desktop.png`](05-agenda-medecin-desktop.png) | Agenda du médecin | M2, M3 | S5 |
| [`06-tableau-secretaire-desktop.png`](06-tableau-secretaire-desktop.png) | Tableau du jour de la secrétaire | SE1 à SE5 | S5 |

[`DESIGN-stitch.md`](DESIGN-stitch.md) est la description du système de design produite par Stitch, conservée telle
quelle. Lire la section 4 avant de s'en servir.

## 2. Ce qu'on reprend

- **Style** : Material Design 3, police Inter, coins arrondis, élévation par surfaces et bordures fines plutôt que
  par ombres.
- **Couleur de départ** : primaire `#1E5AA8`, tertiaire `#14B8A6`.
- **Badges de statut** : les couleurs de la section « Badges de Statuts RDV Médicaux » de `DESIGN-stitch.md`,
  toujours avec icône et texte.
- **Mises en page** : grille de créneaux par jour (03), cartes de rendez-vous avec bloc date (04), grille horaire
  et panneau de détail (05), indicateurs, filtres en puces et tableau (06).
- **Comportements** : boutons désactivés avec explication à moins de 2 h (04), actions selon le statut (06),
  snackbar sans bouton « Annuler » (06), fuseau horaire affiché (03).

## 3. À ne pas implémenter

Éléments ajoutés par Stitch, absents des user stories et du modèle de données.

### Données et fonctions médicales (hors périmètre V1, sensibles au RGPD)
- Numéro de sécurité sociale, « Droits CPAM à jour » (05)
- « Ouvrir le dossier médical », « Priorité clinique élevée », « Imprimer fiche » (05) — le dossier médical est
  prévu en V2 (entité `Consultation`)
- Âge, date de naissance et numéro de dossier du patient (05, 06) — non stockés ; la recherche de patient se fait
  par nom ou email (SE5)

### Fonctionnalités inventées
- Téléconsultation, plusieurs adresses ou bâtiments de cabinet, Secteur 1 / Secteur 2, paiement et tiers payant,
  documents requis, accessibilité PMR (02, 03, 04)
- Connexion biométrique et FranceConnect (01)
- Rappel par SMS et case « Recevoir une notification de rappel » (03, 04) — seul un rappel par email est prévu, en S6
- Créneaux « Pause » dans l'agenda (05) — une pause est simplement l'absence de disponibilité
- Badge « Vérifié par l'Ordre », « Accréditation HAS » (02, 03)
- Bouton d'urgence et rubrique « Urgences médicales » (02) — un simple texte d'information reste envisageable

### Affirmations techniques fausses
- « Hébergement certifié HDS », « Chiffrement AES-256 », « Authentification 2FA », « Synchronisation Doctolib »,
  « Synchronisation temps réel » (tous les écrans). Ne jamais afficher une garantie que l'application n'offre pas.

### Artefacts de Stitch
- Barres « Simulation d'état », « Simulation démo », « Simulateur d'états », « Vue comparée »,
  « Simuler appel API » (tous les écrans)
- Pied de page « © 2024 » et liens légaux génériques

## 4. Écarts avec les règles métier

| Écran | Écart | Ce qui fait foi |
| --- | --- | --- |
| 05 | Le médecin a un bouton « Déclarer absent ». | RG-12 : seule la secrétaire marque un patient absent. Le médecin n'a que « Marquer comme terminé ». |
| 04 | Le patient lit « Règle de gestion RG-02 appliquée ». | Les références RG sont internes. Afficher : « Annulation et report impossibles moins de 2 h avant le rendez-vous. » |
| 06 | La carte Absents indique « Dossiers annotés RG-04 ». | Idem : pas de référence RG dans l'interface. |
| 03 | Date « 23 novembre 2024 » (un samedi). | Données d'exemple : lundi 23 novembre 2026. |
| 03 | Dr Benali en Secteur 2 sur ordinateur, Secteur 1 sur mobile. | Sans objet : pas de secteur en V1. |
| 05 / 06 | Aïcha Diallo à 9h30 dans l'agenda, à 9h00 au secrétariat. | Données d'exemple seulement. |
| 06 | Carte « Absents : 2 », filtre « Absent (1) ». | Les compteurs proviennent de la même requête et sont toujours cohérents. |
| `DESIGN-stitch.md` | En-tête : primaire `#004287` ; texte : `#1E5AA8`. | La couleur de départ est `#1E5AA8`. Les autres tons sont calculés par Angular Material. |
| `00-systeme-design.png` | Le SCSS utilise `mat.$azure-palette`. | Cette palette ne correspond pas à `#1E5AA8`. Générer la palette avec `ng generate @angular/material:theme-color` (S1). |

## 5. Manques connus

- **Agenda du médecin** (05) : la régénération n'a pas retiré « Déclarer absent », le numéro de sécurité sociale
  ni le dossier médical. L'image d'origine est conservée telle quelle : la mise en page (grille, blocs, panneau de
  détail) fait foi, son contenu reste soumis aux sections 3 et 4.
- **Connexion sur mobile** (01) : contient encore FranceConnect, la connexion biométrique et « Mot de passe
  oublié » ; la version ordinateur, corrigée, fait foi.
- **Dialogues** : confirmation d'annulation (04), confirmation « Absent » et « Réserver pour un patient » (06)
  n'existent que comme onglets de démonstration.
- **Vue « Jour » de l'agenda** (05) : non rendue.
- **Mes disponibilités** (M1, S3) : pas de maquette.
- **Écrans administrateur** (A1 à A4) : pas de maquette ; prévus avec des formulaires et tableaux Material standard.

## 6. Le code HTML exporté par Stitch

Stitch exporte du HTML construit avec **Tailwind CSS**, pas avec Angular Material : les noms `mat-…` qu'on y lit
sont décoratifs. Ce code n'est pas conservé dans le dépôt et ne doit pas être copié dans le frontend. Les écrans
seront réécrits avec des composants Angular Material, en s'appuyant sur les images.
