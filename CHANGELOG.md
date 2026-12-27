# Changelog

Format : [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/),
versioning au format [SemVer](https://semver.org/lang/fr/).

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
