# MediRDV — Modèle de données

Version 1.0 — 16 novembre 2026

Ce document décrit le schéma entité-relation de la V1. Il découle des règles métier de
[`user-stories.md`](user-stories.md) et de l'[ADR 0001](adr/0001-anti-chevauchement-par-contrainte-exclusion.md).
Le schéma réel sera créé **uniquement par migrations Flyway** : ce document sert de référence de conception,
les migrations restent la source de vérité.

L'entité `Consultation` (compte rendu médical) est prévue pour une V2 et n'apparaît pas ici.

## 1. Diagramme

Le diagramme est écrit en [Mermaid](https://mermaid.js.org/syntax/entityRelationshipDiagram.html) : il est
versionné comme du texte, relu dans les pull requests, et GitHub l'affiche directement.

```mermaid
erDiagram
    UTILISATEUR ||--o| PATIENT : "est un"
    UTILISATEUR ||--o| MEDECIN : "est un"
    SPECIALITE ||--o{ MEDECIN : "regroupe"
    MEDECIN ||--o{ DISPONIBILITE : "définit"
    MEDECIN ||--o{ RENDEZ_VOUS : "reçoit"
    PATIENT ||--o{ RENDEZ_VOUS : "réserve"
    RENDEZ_VOUS ||--|{ HISTORIQUE_STATUT : "a pour historique"
    UTILISATEUR ||--o{ HISTORIQUE_STATUT : "est l'auteur de"

    UTILISATEUR {
        bigint id PK
        varchar email UK "unique sans casse (RG-10)"
        varchar mot_de_passe_hash "BCrypt"
        varchar nom
        varchar prenom
        varchar role "ADMIN, MEDECIN, SECRETAIRE, PATIENT"
        boolean actif "RG-17"
        boolean mot_de_passe_temporaire "RG-19"
        timestamptz cree_le
    }

    PATIENT {
        bigint utilisateur_id PK, FK
        varchar telephone
    }

    MEDECIN {
        bigint utilisateur_id PK, FK
        bigint specialite_id FK
        smallint duree_consultation_minutes "30 par défaut"
    }

    SPECIALITE {
        bigint id PK
        varchar nom UK "unique sans casse (RG-11)"
    }

    DISPONIBILITE {
        bigint id PK
        bigint medecin_id FK
        smallint jour_semaine "1 = lundi ... 7 = dimanche"
        time heure_debut "heure locale (RG-13)"
        time heure_fin "heure locale (RG-13)"
    }

    RENDEZ_VOUS {
        bigint id PK
        bigint medecin_id FK
        bigint patient_id FK
        timestamptz debut "UTC (RG-13)"
        timestamptz fin "UTC, stockée (RG-09)"
        varchar statut "RG-04"
        varchar motif "obligatoire, 255 max (RG-14)"
        integer version "verrouillage optimiste"
        timestamptz cree_le
    }

    HISTORIQUE_STATUT {
        bigint id PK
        bigint rendez_vous_id FK
        varchar ancien_statut "NULL à la création"
        varchar nouveau_statut
        bigint auteur_id FK
        timestamptz modifie_le
    }
```

## 2. Entités

| Entité | Rôle | Règles |
| --- | --- | --- |
| `utilisateur` | Tout compte qui se connecte, quel que soit son rôle. Contient l'identité et l'authentification. | RG-10, RG-17, RG-19, RG-20 |
| `patient` | Données propres aux patients. | P1 |
| `medecin` | Données propres aux médecins : spécialité et durée de consultation. | A1, RG-09 |
| `specialite` | Catalogue des spécialités de la clinique. | RG-11 |
| `disponibilite` | Plage hebdomadaire récurrente d'un médecin. Les créneaux sont **calculés** à partir d'elle, jamais stockés. | RG-05, RG-08 |
| `rendez_vous` | Réservation d'un patient chez un médecin, sur un intervalle `[debut, fin[`. | RG-01 à RG-07, RG-14, RG-15 |
| `historique_statut` | Journal des changements de statut, en ajout seul. La création d'un rendez-vous est la première ligne (`ancien_statut` vide). | RG-16 |

## 3. Contraintes en base

Ce que la base garantit elle-même, en plus des clés primaires et étrangères :

| Table | Contrainte | Règle |
| --- | --- | --- |
| `utilisateur` | Index unique sur `lower(email)` | RG-10 |
| `utilisateur` | `role` limité aux 4 valeurs (`CHECK`) | RG-12 |
| `specialite` | Index unique sur `lower(nom)` | RG-11 |
| `medecin` | Clé étrangère vers `specialite` en `ON DELETE RESTRICT` | RG-11 |
| `medecin` | `duree_consultation_minutes > 0` (`CHECK`) | A1 |
| `disponibilite` | `jour_semaine BETWEEN 1 AND 7` et `heure_fin > heure_debut` (`CHECK`) | RG-08 |
| `rendez_vous` | `fin > debut` (`CHECK`) | — |
| `rendez_vous` | `statut` limité aux 6 valeurs (`CHECK`) | RG-04 |
| `rendez_vous` | `motif` non vide (`CHECK`) | RG-14 |
| `rendez_vous` | Contrainte d'exclusion : pas de chevauchement actif par médecin | RG-01, ADR 0001 |
| `rendez_vous` | Contrainte d'exclusion : pas de chevauchement actif par patient | RG-03, ADR 0001 |
| Toutes | Aucune suppression en cascade : on désactive, on ne supprime pas | RG-17 |

Ce qui reste vérifié **par l'application** (trop complexe ou trop contextuel pour la base) :
transitions de statut autorisées (RG-04), limite des 2 h (RG-02), jour du rendez-vous (RG-07),
validité d'un créneau (RG-15), non-chevauchement des disponibilités (RG-08), permissions (RG-12),
cohérence entre `utilisateur.role` et la présence d'une ligne `patient` ou `medecin`.

## 4. Choix de conception

**Une table `utilisateur` commune, plus une table par rôle qui a des données propres.**
Tous les comptes partagent l'email, le mot de passe et le statut actif : une seule table d'authentification
simplifie Spring Security. Seuls patients et médecins ont des données en plus. Secrétaires et administrateurs
n'en ont pas, ils n'ont donc pas de table à eux. `patient` et `medecin` réutilisent l'identifiant de
l'utilisateur comme clé primaire (relation 1-1 stricte). En JPA, cela correspond à `@OneToOne` avec `@MapsId`.

**`debut` et `fin` stockés tous les deux dans `rendez_vous`.**
La durée de consultation d'un médecin peut changer (RG-09). Recalculer la fin à partir de la durée actuelle
fausserait les anciens rendez-vous. La contrainte d'exclusion a aussi besoin des deux bornes (ADR 0001).

**`medecin_id` et `patient_id` directement dans `rendez_vous`**, et non un lien vers une disponibilité.
Un rendez-vous doit survivre à la modification ou à la suppression de la disponibilité qui l'a rendu possible
(RG-09). Il n'en dépend donc pas.

**Statuts et rôles en `varchar` avec `CHECK`, pas en type `ENUM` PostgreSQL.**
Côté Java, `@Enumerated(EnumType.STRING)` les stocke en texte lisible. Ajouter une valeur demande seulement
une migration qui modifie le `CHECK`, alors qu'un `ENUM` PostgreSQL est plus rigide à faire évoluer.

**Dates : `timestamptz` pour les instants, `time` pour les disponibilités.**
Un rendez-vous est un instant précis, stocké en UTC (RG-13). Une disponibilité (« lundi 9h-12h ») est une
heure locale récurrente, sans date ni fuseau : elle se traduit en instants UTC seulement au moment du calcul
des créneaux. C'est ce qui la rend correcte des deux côtés du passage à l'heure d'été.

**Colonne `version` dans `rendez_vous`.**
Elle sert au verrouillage optimiste (`@Version`) quand deux secrétaires modifient **le même** rendez-vous en
même temps. Ce n'est pas elle qui empêche les doubles réservations : c'est le rôle des contraintes
d'exclusion (ADR 0001).

**`historique_statut` en ajout seul.**
On n'y fait que des `INSERT`. Le statut courant reste dupliqué dans `rendez_vous.statut` pour que les
recherches et les contraintes d'exclusion n'aient pas à reconstituer l'historique.

**Identifiants `bigint` générés par la base (`GENERATED ALWAYS AS IDENTITY`).**
Simples, compacts et lisibles en développement. Des UUID ne seraient utiles que pour des identifiants
générés hors de la base ou impossibles à deviner, ce qui n'est pas un besoin de la V1. Le contrôle d'accès
(RG-12) ne repose pas sur le caractère secret des identifiants.

## 5. Index prévus

En plus des index créés par les clés primaires, les contraintes uniques et les contraintes d'exclusion :

| Index | Requête servie |
| --- | --- |
| `rendez_vous (medecin_id, debut)` | Agenda du médecin (M2), calcul des créneaux libres (RG-05) |
| `rendez_vous (patient_id, debut)` | « Mes rendez-vous » (P7) |
| `rendez_vous (debut)` | Tableau du jour de la secrétaire (SE1) |
| `disponibilite (medecin_id, jour_semaine)` | Calcul des créneaux (RG-05), contrôle de RG-08 |
| `historique_statut (rendez_vous_id)` | Historique d'un rendez-vous |
| `medecin (specialite_id)` | Recherche par spécialité (P2), contrôle de RG-11 |

## 6. Répartition dans les migrations

Conformément à l'ordre des sprints, chaque table arrive avec la fonctionnalité qui l'utilise :

| Sprint | Tables |
| --- | --- |
| S1 | Aucune table métier (migration V1 minimale pour valider Flyway) |
| S2 | `utilisateur`, `patient` |
| S3 | `specialite`, `medecin`, `disponibilite` |
| S4 | `rendez_vous`, `historique_statut`, contraintes d'exclusion |
