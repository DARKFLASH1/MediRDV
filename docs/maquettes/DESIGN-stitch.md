---
name: MediRDV Clinical
colors:
  surface: '#f9f9ff'
  surface-dim: '#d7dae3'
  surface-bright: '#f9f9ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f1f3fc'
  surface-container: '#ebedf7'
  surface-container-high: '#e6e8f1'
  surface-container-highest: '#e0e2eb'
  on-surface: '#181c22'
  on-surface-variant: '#424751'
  inverse-surface: '#2d3037'
  inverse-on-surface: '#eef0fa'
  outline: '#737782'
  outline-variant: '#c2c6d3'
  surface-tint: '#235eac'
  primary: '#004287'
  on-primary: '#ffffff'
  primary-container: '#1e5aa8'
  on-primary-container: '#bed4ff'
  inverse-primary: '#aac7ff'
  secondary: '#535f70'
  on-secondary: '#ffffff'
  secondary-container: '#d7e3f8'
  on-secondary-container: '#596576'
  tertiary: '#004d44'
  on-tertiary: '#ffffff'
  tertiary-container: '#00675c'
  on-tertiary-container: '#5fe9d5'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#d6e3ff'
  primary-fixed-dim: '#aac7ff'
  on-primary-fixed: '#001b3e'
  on-primary-fixed-variant: '#00458d'
  secondary-fixed: '#d7e3f8'
  secondary-fixed-dim: '#bbc7db'
  on-secondary-fixed: '#101c2b'
  on-secondary-fixed-variant: '#3c4858'
  tertiary-fixed: '#71f8e4'
  tertiary-fixed-dim: '#4fdbc8'
  on-tertiary-fixed: '#00201c'
  on-tertiary-fixed-variant: '#005048'
  background: '#f9f9ff'
  on-background: '#181c22'
  surface-variant: '#e0e2eb'
typography:
  display-lg:
    fontFamily: Inter
    fontSize: 57px
    fontWeight: '400'
    lineHeight: 64px
    letterSpacing: -0.25px
  display-md:
    fontFamily: Inter
    fontSize: 45px
    fontWeight: '400'
    lineHeight: 52px
    letterSpacing: 0px
  display-sm:
    fontFamily: Inter
    fontSize: 36px
    fontWeight: '400'
    lineHeight: 44px
    letterSpacing: 0px
  headline-lg:
    fontFamily: Inter
    fontSize: 32px
    fontWeight: '500'
    lineHeight: 40px
    letterSpacing: 0px
  headline-lg-mobile:
    fontFamily: Inter
    fontSize: 26px
    fontWeight: '500'
    lineHeight: 34px
    letterSpacing: 0px
  headline-md:
    fontFamily: Inter
    fontSize: 28px
    fontWeight: '500'
    lineHeight: 36px
    letterSpacing: 0px
  headline-sm:
    fontFamily: Inter
    fontSize: 24px
    fontWeight: '500'
    lineHeight: 32px
    letterSpacing: 0px
  title-lg:
    fontFamily: Inter
    fontSize: 22px
    fontWeight: '600'
    lineHeight: 28px
    letterSpacing: 0px
  title-md:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
    letterSpacing: 0.15px
  title-sm:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
    letterSpacing: 0.5px
  body-md:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
    letterSpacing: 0.25px
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
    letterSpacing: 0.4px
  label-lg:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.5px
  label-sm:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.5px
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-tablet: 1.5rem
  gutter-desktop: 1.5rem
  margin: 1rem
  margin-tablet: 1.5rem
  margin-desktop: 2rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2rem
---

## Brand & Style

Ce système de design incarne la rigueur, l'accessibilité et la sérénité requises dans le domaine de la santé et de la prise de rendez-vous médicaux. Conçu selon les spécifications strictes de Material Design 3 (M3) pour Angular Material, il allie une clarté clinique rassurante à une ergonomie sans friction pour les patients, praticiens et secrétariats médicaux.

L'expérience visuelle repose sur le style **Corporate / Modern** propre à Material 3, utilisant la hiérarchie tonale des conteneurs, des contrastes de lisibilité certifiés WCAG AAA pour les textes critiques, et une signalétique clinique sans ambiguïté. L'interface inspire confiance, calme et efficacité opérationnelle, éliminant toute anxiété liée au parcours de soin.

## Colors

La palette chromatique est articulée selon les rôles stricts de Material Design 3 :

- **Primaire (`#1E5AA8`)** : Bleu médical institutionnel assurant l'action principale et l'ancrage visuel.
  - `on-primary`: `#FFFFFF`
  - `primary-container`: `#D8E2FF`
  - `on-primary-container`: `#001A41`
- **Secondaire (`#535F70`)** : Bleu ardoise équilibré pour les éléments de guidage et filtres secondaires.
  - `on-secondary`: `#FFFFFF`
  - `secondary-container`: `#D7E3F7`
  - `on-secondary-container`: `#101C2B`
- **Tertiaire (`#14B8A6`)** : Bleu-vert / Teal clinique pour les confirmations de créneau, disponiblités et accents positifs.
  - `on-tertiary`: `#FFFFFF`
  - `tertiary-container`: `#70F7E7`
  - `on-tertiary-container`: `#00201C`
- **Erreur (`#BA1A1A`)** : Signalisation critique et validations non remplies.
  - `on-error`: `#FFFFFF`
  - `error-container`: `#FFDAD6`
  - `on-error-container`: `#410002`
- **Surfaces & Neutres** :
  - `background`: `#F7F9FC`
  - `surface`: `#FFFFFF`
  - `surface-container-low`: `#F2F5F9`
  - `surface-container`: `#EDF1F7`
  - `surface-container-high`: `#E7ECF3`
  - `on-surface`: `#191C1E` (texte principal gris anthracite)
  - `on-surface-variant`: `#43474E`
  - `outline`: `#74777F`
  - `outline-variant`: `#C4C7D0`

### Badges de Statuts RDV Médicaux
Pour les parcours de consultation, les statuts recourent à des jetons sémantiques dédiés :
- **Réservé** : Texte/Icône `#2A3A4D`, Conteneur `#E2E7EE`, Bordure `#5A6B82`
- **Confirmé** : Texte/Icône `#001A41`, Conteneur `#D8E2FF`, Bordure `#1E5AA8`
- **Arrivé** : Texte/Icône `#78350F`, Conteneur `#FEF3C7`, Bordure `#D97706`
- **Terminé** : Texte/Icône `#052E16`, Conteneur `#DCFCE7`, Bordure `#16A34A`
- **Annulé** : Texte/Icône `#7F1D1D`, Conteneur `#FEE2E2`, Bordure `#DC2626`
- **Absent** : Texte/Icône `#FFFFFF`, Conteneur `#991B1B`, Bordure `#7F1D1D`

## Typography

L'ensemble du système utilise la police unifiée **Inter**, optimisée pour le rendu écran et l'affichage haute densité d'informations médicales (horaires, praticiens, posologies).

- **Échelle M3 complète** : Les 15 paliers typographiques couvrent l'intégralité des rôles Angular Material.
- **Règles d'accessibilité mobile** : Sur les terminaux de largeur inférieure à 600px, substituer systématiquement `headline-lg` par `headline-lg-mobile` pour préserver la structure des en-têtes d'agendas et de fiches praticiens sans césure brutale.
- **Chiffres tabulaires (`tnum`)** : Obligatoires pour les grilles d'heures de rendez-vous, durées estimées et montants conventionnés (Secteur 1 / 2) afin de maintenir l'alignement vertical des listes.

## Layout & Spacing

Le dimensionnement repose sur une grille de base stricte de **8px** (avec sous-multiples de 4px pour les micro-espacements de badges et champs d'entrée).

### Structure des Écrans
- **Mobile (< 600px)** : Grille fluide de 4 colonnes, gouttières de 16px (`1rem`), marges externes de 16px (`1rem`). Les flux de réservation et sélecteurs d'horaires s'affichent en pile verticale continue avec boutons d'actions ancrés en bas d'écran (*bottom navigation* ou *sticky bottom bar*).
- **Tablette (600px - 1023px)** : Grille de 8 colonnes, gouttières de 24px (`1.5rem`), marges de 24px (`1.5rem`). Présentation scindée : critères de recherche à gauche, liste des praticiens et créneaux à droite.
- **Desktop (≥ 1024px, max-width 1440px centré)** : Grille de 12 colonnes, gouttières de 24px (`1.5rem`), marges de 32px (`2rem`). Affichage complet à 3 zones (filtres cliniques / fiches praticiens / calendrier hebdomadaire interactif).

## Elevation & Depth

Le système applique la stratégie d'élévation tonale de Material Design 3, minimisant les ombres projetées au profit de la superposition de surfaces et de bordures fines :

1. **Niveau 0 (Fond de page / Baseline)** : `#F7F9FC`.
2. **Niveau 1 (Cartes de praticiens, conteneurs de créneaux au repos)** : Fond `#FFFFFF`, bordure `1px solid #C4C7D0`, sans ombre portée.
3. **Niveau 2 (Survol de carte, menus déroulants d'options)** : Fond `#FFFFFF`, élévation diffuse douce `0px 3px 6px -1px rgba(25, 28, 30, 0.08), 0px 2px 4px -2px rgba(25, 28, 30, 0.04)`.
4. **Niveau 3 (Dialogues modaux de confirmation, Bottom Sheets mobiles)** : Fond `#FFFFFF`, ombre `0px 10px 18px -4px rgba(25, 28, 30, 0.12), 0px 6px 8px -3px rgba(25, 28, 30, 0.08)`. Bordure optionnelle `1px solid #C4C7D0`.
5. **Gestion du focus médical** : Tout état interactif actif (créneau horaire sélectionné, champ de saisie actif) utilise une double bordure ou anneau de focus `#1E5AA8` de 2px sans diffusion, garantissant l'absence d'ambiguïté pour les utilisateurs malvoyants.

## Shapes

La morphologie des composants adhère aux standards géométriques de Material 3 :

- **Boutons d'action principaux & Chips de créneau** : Plein arrondi (*pill shape* / 20px à 9999px) pour les boutons standards et chips d'horaires rapides, favorisant la clarté tactile.
- **Boutons secondaires et formulaires d'actions internes** : Rayon de 8px à 12px pour une tenue plus sobre dans les tableaux cliniques.
- **Cartes de consultations et conteneurs de listes** : Rayon de 12px (`rounded-lg`), assurant une structure ordonnée sans rupture visuelle.
- **Boîtes de dialogue, formulaires modaux et fiches récapitulatives** : Rayon M3 de 28px (`rounded-xl`), conférant une présence rassurante et centrale lors de l'ultime étape de validation du rendez-vous.

## Components

### Boutons (Angular Material `mat-button`, `mat-flat-button`, `mat-stroked-button`)
- **Action Primaire ("Confirmer le rendez-vous")** : `mat-flat-button`, fond `#1E5AA8`, texte `#FFFFFF`, hauteur 44px (touch target 48px), rayon 20px. État survol : assombrissement à 8% de surface. État focus : anneau 2px `#001A41`.
- **Action Secondaire ("Modifier", "Retour")** : `mat-stroked-button`, bordure `1px solid #74777F`, texte `#1E5AA8`, fond transparent, rayon 20px.
- **Action Critique ("Annuler le RDV")** : `mat-stroked-button` teinté d'erreur (`#BA1A1A`), devenant fond `#BA1A1A` avec texte `#FFFFFF` dans le dialogue de confirmation irréversible.

### Puces & Créneaux Horaires (`mat-chip`, `mat-chip-option`)
- **Créneau libre** : Fond `#EDF1F7`, contour variant `#C4C7D0`, texte `#191C1E`, typographie `label-lg`.
- **Créneau sélectionné** : Fond `#1E5AA8`, texte `#FFFFFF`, contour invisible, icône de coche blanche.
- **Créneau d'urgence / Dernières disponibilités** : Fond `#70F7E7`, contour `#14B8A6`, texte `#00201C`.
- **Créneau indisponible / Passé** : Fond `#F2F5F9`, texte `#74777F`, barré ou opacité 50%, non interactif.

### Badges de Statuts RDV
- Composants inline compacts de 24px de haut, rayon de 6px, padding horizontal de 8px, police `label-sm` en graisse 600.
- Application rigoureuse des couples conteneur/texte définis à la section Couleurs (ex. **Confirmé** en `#D8E2FF` / `#001A41`, **Absent** en `#991B1B` / `#FFFFFF`).

### Champs de Saisie (`mat-form-field` Outline M3)
- Style M3 "Outlined" obligatoire. Contour au repos `#74777F` (1px), contour focus `#1E5AA8` (2px).
- Labels flottants en langue française concise : "Nom complet du patient", "Numéro de sécurité sociale", "Motif de consultation".
- Zone de texte d'aide/erreur systématiquement réservée sous le champ pour éviter tout saut de mise en page (*layout shift*).

### Cartes de Praticiens & Récapitulatifs RDV (`mat-card`)
- Rayon 12px, fond `#FFFFFF`, bordure fine `#C4C7D0`.
- En-tête : Avatar praticien (56px), nom en `title-md`, spécialité médicale en `body-sm` (`#535F70`), conventionnement (Secteur 1, Secteur 2) en puce neutre.
- Corps : Sélecteur horizontal de jours et grille de boutons-créneaux horaires sur 2 à 4 lignes.
- Pied : Localisation avec icône clinique, modalité de consultation (En cabinet / Téléconsultation).

### Cases à Cocher & Boutons Radio (`mat-checkbox`, `mat-radio-button`)
- Contrôle primaire en `#1E5AA8`. Rayon de case 4px.
- Utilisés pour l'acceptation des consignes pré-opératoires, rappel par SMS et sélection du motif de consultation.

### Dialogues de Confirmation (`mat-dialog`)
- Rayon 28px, fond `#FFFFFF`, rembourrage interne généreux de 24px (`space-lg`).
- Titre clair en `headline-sm` ("Confirmation de votre rendez-vous"), récapitulatif dans un bloc conteneur `#EDF1F7` (date, heure, praticien, adresse), suivi d'un bouton d'action primaire en pleine largeur sur mobile.