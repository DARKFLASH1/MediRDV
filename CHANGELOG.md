# Changelog

Format : [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/),
versioning au format [SemVer](https://semver.org/lang/fr/).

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
