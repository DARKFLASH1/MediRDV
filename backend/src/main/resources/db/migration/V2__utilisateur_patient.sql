-- MediRDV — migration S2 (issues #7 et #8) : comptes et authentification.
--
-- Références : docs/modele-donnees.md (schéma), docs/user-stories.md (RG-10,
-- RG-12, RG-17, RG-19, RG-20). Le schéma vient uniquement de Flyway ; Hibernate
-- vérifie la cohérence des entités (ddl-auto: validate).
--
-- Une table `utilisateur` commune (identité + authentification) et une table
-- `patient` pour les données propres aux patients. Secrétaires et administrateurs
-- n'ont pas de table à eux (voir modèle de données §4).

CREATE TABLE utilisateur (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email                  VARCHAR(255) NOT NULL,
    mot_de_passe_hash      VARCHAR(100) NOT NULL,  -- BCrypt, jamais en clair
    nom                    VARCHAR(100) NOT NULL,
    prenom                 VARCHAR(100) NOT NULL,
    role                   VARCHAR(20)  NOT NULL,
    actif                  BOOLEAN      NOT NULL DEFAULT TRUE,   -- RG-17
    mot_de_passe_temporaire BOOLEAN     NOT NULL DEFAULT FALSE,  -- RG-19
    cree_le                TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- RG-12 : les 4 rôles du projet uniquement (varchar + CHECK, pas d'ENUM
    -- PostgreSQL : plus simple à faire évoluer, voir modèle de données §4).
    CONSTRAINT ck_utilisateur_role CHECK (role IN ('ADMIN', 'MEDECIN', 'SECRETAIRE', 'PATIENT'))
);

-- RG-10 : l'email est unique sans tenir compte de la casse. L'index est créé
-- sur l'expression lower(email), pas sur la colonne : « Patient@Exemple.fr »
-- et « patient@example.fr » désignent le même compte. C'est la garantie face
-- aux inscriptions simultanées (même esprit que l'ADR 0001) ; l'application
-- vérifie d'abord pour produire un message clair.
CREATE UNIQUE INDEX ux_utilisateur_email ON utilisateur (lower(email));

CREATE TABLE patient (
    -- Relation 1-1 stricte : le patient réutilise l'identifiant de son
    -- utilisateur comme clé primaire (@MapsId côté JPA).
    utilisateur_id BIGINT PRIMARY KEY REFERENCES utilisateur (id),
    telephone      VARCHAR(20) NOT NULL
);

COMMENT ON TABLE utilisateur IS 'Comptes qui se connectent : identité, hash BCrypt, rôle et statut actif (RG-10, RG-12, RG-17, RG-19, RG-20)';
COMMENT ON TABLE patient IS 'Données propres aux patients, en relation 1-1 avec utilisateur';
COMMENT ON COLUMN utilisateur.mot_de_passe_hash IS 'Hash BCrypt du mot de passe (RG-20 : 8 caractères minimum, vérifié côté applicatif)';
COMMENT ON COLUMN utilisateur.actif IS 'FALSE = compte désactivé, ne peut plus se connecter (RG-17) ; jamais supprimé';
COMMENT ON COLUMN utilisateur.mot_de_passe_temporaire IS 'TRUE = mot de passe généré par un admin, changement exigé à la 1re connexion (RG-19)';
