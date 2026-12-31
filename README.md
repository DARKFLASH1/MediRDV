# MediRDV

[![CI](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml/badge.svg)](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml)

Application web de prise de rendez-vous pour une clinique, avec quatre rôles :
**patient**, **médecin**, **secrétaire** et **administrateur**.

Le projet est aussi un exercice de **démarche DevOps** : un squelette qui se
construit, se teste et se déploie automatiquement, puis des fonctionnalités
livrées par petites itérations (sprints), chacune fusionnée par pull request
avec une CI verte.

## Statut

Sprint **S5 — côté clinique terminé** : le médecin consulte son agenda par
jour ou semaine (page `/agenda`) et clôture ses consultations ; le
secrétariat dispose d'un tableau du jour avec filtres (page
`/secretariat/jour`), marque les patients arrivés ou absents, change le
statut d'un rendez-vous (CONFIRME, TERMINE, ANNULE) et réserve pour un
patient qu'il retrouve par nom ou par email (page
`/secretariat/reservation`). Les créneaux respectent RG-01, RG-03, RG-04,
RG-07, RG-14 et RG-15, et chaque opération est historisée avec son auteur
(RG-16) ; le secrétariat ne voit que ce que RG-12 l'autorise à voir. Les
sprints S1 à S4 restent en place.

Prochain sprint : **S6 — finitions** (rappel e-mail, export PDF, Swagger,
données de démo, couverture de tests ≥ 70 %).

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
pour créer les comptes secrétaires et médecins.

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
