# MediRDV

[![CI](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml/badge.svg)](https://github.com/DARKFLASH1/MediRDV/actions/workflows/ci.yml)

Application web de prise de rendez-vous pour une clinique, avec quatre rôles :
**patient**, **médecin**, **secrétaire** et **administrateur**.

Le projet est aussi un exercice de **démarche DevOps** : un squelette qui se
construit, se teste et se déploie automatiquement, puis des fonctionnalités
livrées par petites itérations (sprints), chacune fusionnée par pull request
avec une CI verte.

## Statut

Sprint **S4 — réservation terminé** : le patient recherche un médecin par
spécialité ou par nom (page `/medecins`), consulte ses créneaux libres
(page `/medecins/:id`) et réserve un créneau avec un motif (RG-01, RG-03,
RG-14, RG-15). Les conflits de réservation sont empêchés au niveau de la
base par les contraintes d'exclusion PostgreSQL (ADR 0001) et chaque
création ou changement de statut est historisé (RG-16). Depuis la page
`/mes-rendez-vous`, le patient retrouve ses rendez-vous à venir et passés
en heure locale (RG-13), peut annuler ou reporter un rendez-vous jusqu'à
2 h avant son début (RG-02, RG-04, RG-06) ; le report est atomique et les
rendez-vous d'autrui restent inaccessibles (RG-12). Les sprints S1 à S3
restent en place.

Prochain sprint : **S5 — côté clinique**.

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
