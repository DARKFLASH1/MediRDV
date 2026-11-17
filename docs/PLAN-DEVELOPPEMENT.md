# MediRDV : plan de développement

Application de prise de rendez-vous pour une clinique, construite selon une démarche DevOps :
une version minuscule qui se construit, se teste et se déploie automatiquement d'abord, puis
les fonctionnalités par petites itérations, chacune livrable.

---

## 1. Principes

1. **Penser tout le cycle** : planifier → coder → construire → tester → livrer → déployer → surveiller.
2. **Squelette fonctionnel d'abord** (*walking skeleton*) : en S1, un « Hello World » front + back + base
   passe dans la CI et tourne dans Docker. Les fonctionnalités viennent ensuite.
3. **Tout automatiser, tout versionner** : build, tests, environnement et configuration sont dans Git.
   Rien ne se fait « à la main sur ma machine ».
4. **Tester tôt** (*shift left*) : les tests s'écrivent avec la fonctionnalité, pas à la fin.
5. **Petits incréments** : sprints d'une semaine, une version qui fonctionne à la fin de chacun.
6. **Même environnement partout** : même conteneur en local et en production, seules les variables
   d'environnement changent.

---

## 2. Phase 0 : cadrage (avant toute ligne de code)

### a) User stories
Format : « En tant que…, je veux…, afin de… », chacune avec des **critères d'acceptation testables**.

- En tant que **patient**, je veux voir les créneaux libres d'un médecin, afin de réserver sans appeler.
- En tant que **patient**, je veux annuler mon rendez-vous jusqu'à 2 h avant.
- En tant que **médecin**, je veux définir mes disponibilités hebdomadaires.
- En tant que **secrétaire**, je veux voir les rendez-vous du jour et marquer un patient comme « arrivé ».
- En tant qu'**admin**, je veux créer des comptes médecin et secrétaire.

Exemple de critère : « Un créneau déjà réservé n'apparaît plus comme disponible. »

### b) Règles métier (elles deviennent les tests unitaires)
- Un créneau ne peut avoir qu'un seul rendez-vous actif.
- Pas d'annulation par le patient moins de 2 h avant le rendez-vous.
- Un patient ne peut pas avoir 2 rendez-vous qui se chevauchent.
- Statuts d'un rendez-vous : `RESERVE → CONFIRME → ARRIVE → TERMINE`, ou `ANNULE` / `ABSENT`.

### c) Modèle de données
Entités : `Utilisateur` (avec un rôle), `Patient`, `Medecin`, `Specialite`, `Disponibilite`
(jour, heure de début, heure de fin), `RendezVous` (date, heure, statut, motif), `Consultation` (V2).

Schéma entité-relation à dessiner (dbdiagram.io ou draw.io) et à enregistrer dans `docs/`.

### d) Maquettes
5 ou 6 écrans clés (Figma ou Excalidraw) : connexion, recherche de médecin, réservation,
mes rendez-vous, agenda du médecin, tableau de bord de la secrétaire.

### e) Backlog
GitHub Project en Kanban (À faire / En cours / Revue / Terminé). Une story = une issue,
avec des labels (`backend`, `frontend`, `infra`, `bug`) et une estimation (S, M ou L).

---

## 3. Outils et stack

### Outils sur la machine
| Besoin | Outil |
|---|---|
| Java | JDK 21 ou 25 (LTS), via SDKMAN |
| Build backend | Maven (wrapper `mvnw`) |
| Frontend | Node.js LTS + Angular CLI |
| Conteneurs | Docker + Docker Compose |
| IDE | IntelliJ IDEA (backend) + VS Code (frontend) |
| Tester l'API | Bruno ou Postman |
| Explorer la base | DBeaver |
| Versionnage | Git + GitHub |

### Stack du projet
- **Backend :** Spring Boot 4 (Web, Data JPA, Security, Validation, Actuator, Mail), Flyway,
  MapStruct, Lombok, springdoc-openapi.
- **Frontend :** Angular (composants standalone), Angular Material ou PrimeNG, intercepteur JWT.
- **Base de données :** PostgreSQL.
- **Tests :** JUnit 5, Mockito, Testcontainers, JaCoCo ; Jasmine/Karma ou Jest pour Angular ;
  Playwright en option pour 1 ou 2 tests de bout en bout.
- **Qualité :** Checkstyle ou Spotless, SonarCloud.

### Notions à maîtriser
JWT et Spring Security, transactions JPA (`@Transactional`), concurrence (deux patients qui
réservent le même créneau en même temps), dates et fuseaux horaires.

---

## 4. Fondations techniques

### Structure du dépôt (monorepo)
```
MediRDV/
├── backend/            # Spring Boot
├── frontend/           # Angular
├── docs/               # plan, schéma entité-relation, maquettes, décisions d'architecture (adr/)
├── .github/workflows/  # CI
├── docker-compose.yml  # environnement local complet
├── .env.example        # variables d'environnement documentées
├── CHANGELOG.md
└── README.md
```

### Conventions
- **Branches :** GitHub Flow. `main` est toujours déployable, une branche `feat/…` ou `fix/…`
  par issue, fusion par pull request.
- **Commits :** Conventional Commits (`feat:`, `fix:`, `test:`, `docs:`, `ci:`, `chore:`, `refactor:`).
- **Configuration :** aucun secret dans le code, tout passe par des variables d'environnement,
  avec des profils Spring `dev`, `test` et `prod`.
- **Base de données :** le schéma évolue uniquement par migrations Flyway (`V1__init.sql`, `V2__…`),
  jamais avec `ddl-auto=update`.
- **Décisions d'architecture :** un fichier par décision dans `docs/adr/`
  (ex. `0001-jwt-plutot-que-sessions.md`).

### Pipeline CI (GitHub Actions)
À chaque pull request et à chaque push sur `main` :
1. **Backend :** compilation → tests unitaires → tests d'intégration (Testcontainers) → couverture.
2. **Frontend :** installation des dépendances → lint → tests → build de production.
3. **Analyse :** SonarCloud.
4. **Sur `main` uniquement :** construction des images Docker et publication sur GitHub Container
   Registry (le déploiement viendra avec le projet Infra).

Règle : **une pull request dont la CI est rouge ne se fusionne pas.**

---

## 5. Sprints

| Sprint | Objectif | Contenu |
|---|---|---|
| **S0** (3-4 j) | Cadrage | User stories, règles métier, schéma entité-relation, maquettes, backlog GitHub |
| **S1** | Squelette fonctionnel | Projets Spring + Angular créés, PostgreSQL dans Docker Compose, Flyway V1, endpoint `/api/health`, page Angular qui l'appelle, CI verte, README initial |
| **S2** | Authentification et rôles | Inscription et connexion JWT, 4 rôles (ADMIN, MEDECIN, SECRETAIRE, PATIENT), routes protégées back et front, gestion globale des erreurs, tests de sécurité |
| **S3** | Médecins et disponibilités | CRUD spécialités et médecins (admin), disponibilités hebdomadaires (médecin), calcul des créneaux libres |
| **S4** | Réservation | Recherche de médecin, réservation, contrôle des conflits (contraintes d'exclusion PostgreSQL, voir ADR 0001), annulation et report selon les règles, un test par règle |
| **S5** | Côté clinique | Agenda du médecin, tableau de bord de la secrétaire, changement de statut des rendez-vous, pagination et filtres |
| **S6** | Finitions | Rappel e-mail planifié (`@Scheduled`), export PDF, Swagger, données de démo, captures et schéma dans le README, couverture ≥ 70 % |

Chaque sprint se termine par une **démo**, un **tag Git** (`v0.1.0`, `v0.2.0`…) et une mise à jour
du `CHANGELOG.md`.

---

## 6. Définition de « terminé »

Une issue ne passe dans « Terminé » que si :
- [ ] le code a été fusionné par pull request, avec la CI verte ;
- [ ] les règles métier sont couvertes par des tests ;
- [ ] les endpoints sont documentés dans Swagger ;
- [ ] les éventuelles migrations Flyway sont en place ;
- [ ] tout fonctionne avec `docker compose up` sur une machine propre ;
- [ ] le README est à jour si la fonctionnalité change l'utilisation de l'application.

---

## 7. Risques

| Risque | Parade |
|---|---|
| Double réservation simultanée du même créneau | Contraintes d'exclusion PostgreSQL ([ADR 0001](adr/0001-anti-chevauchement-par-contrainte-exclusion.md)) + gestion de l'exception, avec un test d'intégration de concurrence |
| Problèmes de fuseau horaire | Stocker en UTC, afficher en heure locale |
| Le projet s'étire | Le « niveau supérieur » est optionnel ; les tests et le README ne le sont pas |
| Dépendre de sa machine | Tout passe par Docker Compose dès S1 |
