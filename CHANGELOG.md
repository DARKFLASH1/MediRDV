# Changelog

Format : [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/),
versioning au format [SemVer](https://semver.org/lang/fr/).

## [0.4.0] - 2026-12-30

### Ajouté

- **S4 — Réservation** :
  - recherche des médecins par spécialité et par nom, sans tenir compte de
    la casse ni des accents, médecins désactivés exclus (P2, RG-17, issue
    #14) ;
  - réservation d'un créneau par le patient (`POST /api/rendez-vous`, P4) :
    créneau futur, dans une disponibilité et aligné sur le découpage du
    médecin, motif obligatoire (RG-14, RG-15), anti-chevauchement médecin et
    patient garanti par les contraintes d'exclusion PostgreSQL (RG-01,
    RG-03, ADR 0001), création historisée (RG-16), migration Flyway V5
    (issue #15) ;
  - annulation d'un rendez-vous par le patient (`DELETE /api/rendez-vous/{id}`,
    P5) : statut ANNULE, créneau libéré (RG-05), refus à moins de 2 h du
    début (RG-02), transitions limitées à RESERVE/CONFIRME (RG-04),
    historique (RG-16) et rendez-vous d'autrui introuvable (RG-12) ;
    délai configurable via `MEDIRDV_DELAI_ANNULATION_HEURES` (issue #16) ;
  - report atomique d'un rendez-vous (`POST /api/rendez-vous/{id}/report`,
    P6, RG-06) : annulation de l'ancien et création du nouveau au statut
    RESERVE avec le même motif dans une seule transaction, ancien inchangé
    en cas d'échec, historique des deux opérations (issue #17) ;
  - consultation de ses rendez-vous (`GET /api/rendez-vous` et
    `GET /api/rendez-vous/{id}`, P7) : sections à venir et passés triées,
    fuseau de la clinique renvoyé pour l'affichage en heure locale (RG-13),
    cloisonnement entre patients (RG-12) ; page Angular `/mes-rendez-vous`
    avec onglets, boutons Annuler/Reporter désactivés à moins de 2 h du
    début, dialogue de confirmation d'annulation et dialogue de report
    (issue #18).

## [0.3.0] - 2026-12-30

### Ajouté

- **S3 — Médecins et disponibilités** :
  - catalogue des spécialités géré par l'administrateur — RG-11 : nom
    unique, renommage, suppression refusée si un médecin est rattaché
    (issue #12) ;
  - création des comptes médecins avec spécialité du catalogue et durée de
    consultation (30 min par défaut), mot de passe temporaire et verrou de
    première connexion RG-19 (page `/mot-de-passe`, 423 sur les autres
    routes) — ADR 0004 (issue #11) ;
  - disponibilités hebdomadaires du médecin (page `/disponibilites`) :
    RG-08 refuse les plages invalides ou qui se chevauchent, RG-09 garantit
    que modifier ou supprimer une plage n'annule jamais un rendez-vous
    (issue #10) ;
  - calcul des créneaux libres d'un médecin sur 8 semaines, en heure locale
    de la clinique (RG-05, RG-13), via le port `RendezVousActifs` — ADR
    0005 (issue #9) ;
  - liste des comptes et désactivation/réactivation par l'administrateur
    (RG-17) : refus de son propre compte et d'un médecin ayant des
    rendez-vous actifs à venir, compte désactivé refusé à la connexion et
    toujours consultable (issue #13) ;
  - migrations Flyway V3 (`specialite`, `medecin`) et V4 (`disponibilite`),
    pages Angular `/disponibilites`, `/medecins`, `/medecins/:id` et espace
    `/admin` complété, endpoints documentés dans Swagger.

## [0.2.0] - 2026-12-27

### Ajouté

- **S2 — Authentification et rôles** :
  - inscription et connexion en JWT stateless (jjwt), secret en variable
    d'environnement, stockage du jeton côté client — ADR 0002 et ADR 0003
    (issue #7) ;
  - règles métier appliquées et testées : RG-10 (email unique insensible à la
    casse, index `lower(email)`), RG-17 (compte désactivé refusé), RG-20
    (mot de passe ≥ 8 caractères, haché BCrypt), RG-12 (`/api/admin/**`
    réservé au rôle ADMIN, défaut toute route authentifiée), refus identique
    pour email inconnu et mauvais mot de passe ;
  - création de comptes secrétaires par l'administrateur avec mot de passe
    temporaire généré côté serveur et affiché une seule fois — RG-19
    (issue #8) ;
  - initialiseur du compte administrateur en profil dev (`ADMIN_EMAIL` /
    `ADMIN_PASSWORD`, aucune valeur codée en dur) ;
  - pages `/connexion`, `/inscription` et espace `/admin` protégé côté
    navigateur (garde de routes + intercepteur JWT) ;
  - migration Flyway V2 (`utilisateur`, `patient`), erreurs API uniformes,
    endpoints documentés dans Swagger (schéma `bearerAuth`).

## [0.1.0] - 2026-12-26

### Ajouté

- **S0 — Cadrage** : user stories et règles métier, modèle de données,
  maquettes, ADR 0001 (anti-chevauchement par contrainte d'exclusion),
  backlog GitHub (issues #2 à #25).
- **S1 — Squelette fonctionnel (en cours)** :
  - projets Spring Boot 4 et Angular 22 initialisés (issue #2) ;
  - PostgreSQL 17 dans Docker Compose, profils Spring `dev`/`test`/`prod`,
    migration Flyway V1 (issue #3) ;
  - endpoint `GET /api/health` et page Angular qui l'affiche (issue #4) ;
  - CI GitHub Actions : compilation, tests, couverture JaCoCo, lint, build
    (issue #5) ;
  - README initial (issue #6).
