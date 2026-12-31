# MediRDV

Application web de prise de rendez-vous pour une clinique (4 rôles : ADMIN, MEDECIN, SECRETAIRE,
PATIENT). Projet de portfolio : il doit démontrer une application métier complète **et** une
démarche DevOps (CI, tests, Docker, documentation).

**Le plan complet est dans `docs/PLAN-DEVELOPPEMENT.md`. Lis-le avant de proposer du travail.**

## État d'avancement

<!-- Mettre à jour à chaque fin de sprint -->
- Sprint **S1 (squelette fonctionnel) terminé** : PR #28 à #31 fusionnées, tag `v0.1.0`,
  milestone S1 clôturée, dépôt public, `main` protégée (pull request obligatoire,
  checks `Backend` et `Frontend` verts avant fusion)
- Sprint **S2 (authentification et rôles) terminé** : PR #33 et #34 fusionnées, tag `v0.2.0`,
  milestone S2 clôturée
- Sprint **S3 (médecins et disponibilités) terminé** : PR #36 à #40 fusionnées, tag `v0.3.0`,
  milestone S3 clôturée
- Sprint **S4 (réservation) terminé** : PR #42 à #46 fusionnées, tag `v0.4.0`,
  milestone S4 clôturée
- Sprint **S5 (côté clinique) terminé** : issues #19 (agenda du médecin), #20 (clôture de
  consultation), #21 (tableau du jour du secrétaire), #22 (marquage d'un patient arrivé),
  #23 (marquage d'un patient absent), #24 (changement de statut) et #25 (réservation pour
  un patient) fusionnées via PR #48 à #50, #52, #54, #56 et #58, tag `v0.5.0`,
  milestone S5 clôturée
- Fait (S0) : plan, user stories et règles métier (`docs/user-stories.md`), modèle de données
  (`docs/modele-donnees.md`), ADR 0001 acceptée, maquettes (`docs/maquettes/`), backlog GitHub
  (issues #2 à #25, milestones S1 à S6, Project « MediRDV » en Kanban)
- Fait (S1) : projets Spring Boot + Angular (#2), PostgreSQL + Docker Compose + profils +
  migration Flyway V1 (#3), endpoint `/api/health` + page Angular (#4), CI GitHub Actions (#5),
  README + CHANGELOG (#6)
- Fait (S2) : inscription et connexion JWT stateless + routes protégées (#7), création de comptes
  secrétaires par l'ADMIN avec mot de passe temporaire (#8), ADR 0002 et ADR 0003, migration V2,
  initialiseur du compte ADMIN en profil dev
- Fait (S3) : spécialités gérées par l'ADMIN (#12), création des comptes médecins et verrou de
  première connexion RG-19 (#11), disponibilités hebdomadaires du médecin (#10), créneaux libres
  calculés à la volée sur 8 semaines (#9), désactivation/réactivation des comptes (#13), ADR 0004
  et ADR 0005, migrations V3 et V4, pages `/disponibilites`, `/medecins`, `/medecins/:id` et
  espace `/admin` complété
- Fait (S4) : recherche de médecin par spécialité et nom (#14), réservation avec
  contraintes d'exclusion PostgreSQL et migration V5 (#15), annulation par le patient
  RG-02/04/12/16 (#16), report atomique RG-06 (#17), consultation « Mes rendez-vous »
  avec page `/mes-rendez-vous`, annulation et report côté Angular (#18), config
  `medirdv.reservation.delai-annulation-heures`
- Fait (S5) : agenda du médecin par jour ou semaine et clôture de consultation (#19, #20),
  tableau du jour du secrétaire avec filtres médecin et statut (`GET /api/secretariat/rendez-vous`,
  page `/secretariat/jour`) (#21), marquage d'un patient comme arrivé
  (`POST /api/secretariat/rendez-vous/{id}/arrivee`, RG-04/07/16) (#22), marquage d'un patient
  absent (`POST /api/secretariat/rendez-vous/{id}/absence`, RG-04/07/16) (#23), changement de
  statut (`POST /api/secretariat/rendez-vous/{id}/statut` : CONFIRME / TERMINE / ANNULE,
  RG-04, RG-02 sans limite pour la secrétaire, RG-16) (#24), réservation pour un patient
  choisi par la secrétaire (`GET /api/secretariat/patients?recherche=` par nom ou email,
  `POST /api/secretariat/rendez-vous` : mêmes contrôles RG-01/03/14/15 que le patient,
  auteur d'historique = secrétaire RG-16, page `/secretariat/reservation`, point ouvert 3 :
  un patient sans compte n'est pas trouvé) (#25)
- Prochaine étape : sprint **S6 — finitions** (rappel e-mail planifié, export PDF, Swagger,
  données de démo, captures et schéma dans le README, couverture ≥ 70 %) — issues à créer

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

- Lancer l'environnement : `docker compose up -d`
- Tests backend : `cd backend && ./mvnw verify`
- Tests frontend : `cd frontend && npm test` (ajouter `-- --watch=false` pour un passage unique)
- Backend en dev : `cd backend && ./mvnw spring-boot:run` (profil `dev`, port 8080)
- Frontend en dev : `cd frontend && npm start` (port 4200, proxy `/api` → :8080)
