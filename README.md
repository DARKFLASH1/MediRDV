# MediRDV

[![CI](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml/badge.svg)](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml)

Application web de prise de rendez-vous pour une clinique, avec quatre rôles :
**patient**, **médecin**, **secrétaire** et **administrateur**.

Le projet est aussi un exercice de **démarche DevOps** : un squelette qui se
construit, se teste et se déploie automatiquement, puis des fonctionnalités
livrées par petites itérations (sprints), chacune fusionnée par pull request
avec une CI verte.

## Statut

Sprint **S2 — authentification et rôles terminé** : l'inscription et la
connexion sont implémentées côté API (JWT stateless, ADR 0002), avec les
garde-fous RG-10 (email unique), RG-17 (compte désactivé), RG-20 (mot de passe
de 8 caractères minimum) et RG-12 (rôles vérifiés côté serveur). Les
administrateurs peuvent créer des comptes secrétaires avec un mot de passe
temporaire affiché une fois (RG-19), et gérer le catalogue des spécialités
de la clinique (RG-11 : nom unique, suppression refusée si un médecin est
rattaché). Le squelette fonctionnel (S1) reste en place : PostgreSQL dans
Docker, migration Flyway, `GET /api/health`.

Prochain sprint : **S3 — médecins et disponibilités** (en cours) : la création
des comptes médecins (spécialité du catalogue, durée de consultation par
défaut à 30 min) est en place, avec le verrou de première connexion RG-19 —
un compte créé par un administrateur doit changer son mot de passe (page
`/mot-de-passe`), le serveur répondant 423 partout ailleurs tant que ce
n'est pas fait (ADR 0004). Les médecins définissent aussi leurs plages
hebdomadaires (page `/disponibilites`) : RG-08 refuse les plages invalides
ou qui se chevauchent, RG-09 garantit que modifier ou supprimer une plage
n'annule jamais un rendez-vous déjà pris. Les patients choisissent ensuite
un médecin et consultent ses créneaux libres (pages `/medecins` et
`/medecins/:id`) : RG-05 les calcule à partir des disponibilités, sur
8 semaines maximum, et RG-13 les affiche en heure locale (ADR 0005) — la
réservation viendra en S4.

Le détail du plan est dans [`docs/PLAN-DEVELOPPEMENT.md`](docs/PLAN-DEVELOPPEMENT.md).

## Stack technique

| Couche | Technologies |
|---|---|
| Backend | Java 21, Spring Boot 4 (Web MVC, Data JPA, Validation, Flyway), PostgreSQL |
| Frontend | Angular 22 (composants standalone, zoneless, signals), Angular Material, Vitest |
| Base | PostgreSQL 17 (Docker Compose en dev, Testcontainers en test) |
| Tests | JUnit 5, Mockito, Testcontainers, JaCoCo (backend) ; Vitest (frontend) |
| CI | GitHub Actions (compilation, tests, couverture, build) |

## Prérequis

- Java 21+
- Node.js 24+ et npm 11+
- Docker et Docker Compose

## Démarrage

```bash
# 1. Créer le fichier d'environnement local (jamais committé) et y adapter
#    au minimum JWT_SECRET (openssl rand -base64 48) ainsi que
#    ADMIN_EMAIL / ADMIN_PASSWORD (premier compte administrateur en dev)
cp .env.example .env

# 2. Démarrer PostgreSQL (port 5432, adaptez POSTGRES_PORT si besoin)
docker compose up -d

# 3. Démarrer le backend (http://localhost:8080, profil dev)
cd backend && ./mvnw spring-boot:run

# 4. Démarrer le frontend dans un autre terminal (http://localhost:4200)
cd frontend && npm install && npm start
```

Ouvrir <http://localhost:4200> : la page affiche l'état de l'application et de
la base via `GET /api/health`. Au premier démarrage (profil dev), le compte
administrateur `ADMIN_EMAIL` est créé automatiquement : connectez-vous avec
pour créer les comptes secrétaires et, plus tard, médecins.

## Tests

```bash
# Backend : tests unitaires + intégration (Testcontainers démarre un PostgreSQL)
cd backend && ./mvnw verify

# Frontend : tests unitaires
cd frontend && npx ng test --watch=false
```

Le rapport de couverture backend est généré dans
`backend/target/site/jacoco/index.html`.

## Structure du dépôt

```
MediRDV/
├── backend/            # API Spring Boot (couches controller → service → repository)
├── frontend/           # Application Angular
├── docs/               # Plan, user stories, modèle de données, ADR, maquettes
├── .github/workflows/  # CI GitHub Actions
├── docker-compose.yml  # Environnement de développement (PostgreSQL)
└── .env.example        # Variables d'environnement documentées
```

## Documentation

- [Plan de développement](docs/PLAN-DEVELOPPEMENT.md) — sprints S0 à S6, règles de « terminé »
- [User stories et règles métier](docs/user-stories.md) — source de vérité fonctionnelle
- [Modèle de données](docs/modele-donnees.md)
- [Décisions d'architecture (ADR)](docs/adr/)
- [Maquettes](docs/maquettes/)

## Licence

Projet de portfolio. Tous droits réservés.
