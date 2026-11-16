# MediRDV

Application web de prise de rendez-vous pour une clinique (4 rôles : ADMIN, MEDECIN, SECRETAIRE,
PATIENT). Projet de portfolio : il doit démontrer une application métier complète **et** une
démarche DevOps (CI, tests, Docker, documentation).

**Le plan complet est dans `docs/PLAN-DEVELOPPEMENT.md`. Lis-le avant de proposer du travail.**

## État d'avancement

<!-- Mettre à jour à chaque fin de sprint -->
- Sprint en cours : **S0 (cadrage)**
- Fait : dépôt Git initialisé, plan rédigé
- Prochaine étape : user stories + critères d'acceptation, schéma entité-relation, backlog GitHub

## Stack

- Backend : Java 21+ / Spring Boot 4, Spring Security (JWT), Data JPA, Flyway, MapStruct,
  springdoc-openapi — dossier `backend/`
- Frontend : Angular (composants standalone) — dossier `frontend/`
- Base : PostgreSQL, lancée via `docker-compose.yml`
- Tests : JUnit 5, Mockito, Testcontainers, JaCoCo ; tests Angular
- CI : GitHub Actions (`.github/workflows/`)

## Règles de travail

- **Suivre l'ordre des sprints** du plan : pas de fonctionnalité d'un sprint futur sans demande
  explicite.
- **Décisions d'architecture** : chaque décision importante fait l'objet d'une ADR dans `docs/adr/`.
- **Chaque fonctionnalité arrive avec ses tests** : une règle métier = au moins un test unitaire ;
  les accès base et la concurrence = tests d'intégration Testcontainers.
- **Schéma de base** : uniquement par migrations Flyway (`backend/src/main/resources/db/migration`),
  jamais `ddl-auto=update`. Ne jamais modifier une migration déjà commitée : en créer une nouvelle.
- **Configuration** : aucun secret dans le code ; variables d'environnement documentées dans
  `.env.example`, profils Spring `dev` / `test` / `prod`.
- **Dates** : stocker en UTC, afficher en heure locale.
- **Architecture backend** : couches `controller` → `service` → `repository`, DTO en entrée/sortie
  (jamais d'entité exposée dans l'API), validation `jakarta.validation`, erreurs centralisées
  dans un `@RestControllerAdvice`.
- **Git** : GitHub Flow (branche `feat/…` ou `fix/…` par issue), Conventional Commits.
- Le code et les noms métier sont en **français** quand il s'agit du domaine (`RendezVous`,
  `Medecin`, `Disponibilite`), les commentaires et la doc en français.

## Définition de « terminé »

Une fonctionnalité est terminée si : CI verte, règles métier testées, endpoints visibles dans
Swagger, migrations Flyway en place, `docker compose up` fonctionne sur une machine propre,
README à jour si l'usage change.

## Commandes

<!-- À compléter au sprint S1, quand les projets existent -->
- Lancer l'environnement : `docker compose up -d`
- Tests backend : `cd backend && ./mvnw verify`
- Tests frontend : `cd frontend && npm test`
