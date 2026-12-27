-- MediRDV — migration S3 (issues #12 et #11) : spécialités et médecins.
--
-- Références : docs/modele-donnees.md (schéma §1, contraintes §3),
-- docs/user-stories.md (RG-11 pour les spécialités, A1 pour les médecins).
-- Le schéma vient uniquement de Flyway ; Hibernate vérifie la cohérence des
-- entités (ddl-auto: validate).
--
-- La table `medecin` est créée ici, dès la migration des spécialités : sa clé
-- étrangère ON DELETE RESTRICT est l'une des deux gardes de RG-11 (une
-- spécialité rattachée à un médecin ne peut pas être supprimée). Son entité
-- JPA n'arrive qu'avec l'issue #11 — la contrainte, elle, existe dès maintenant.

CREATE TABLE specialite (
    id  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nom VARCHAR(100) NOT NULL
);

-- RG-11 : « Cardiologie » et « cardioLOGIE » ne peuvent pas coexister.
CREATE UNIQUE INDEX ux_specialite_nom ON specialite (lower(nom));

CREATE TABLE medecin (
    utilisateur_id             BIGINT      PRIMARY KEY REFERENCES utilisateur (id),
    -- Un médecin a toujours une spécialité (A1 : on la choisit à la création).
    specialite_id              BIGINT      NOT NULL REFERENCES specialite (id)
                                          ON DELETE RESTRICT,        -- RG-11
    -- A1 : 30 minutes par défaut, durée fixe par médecin (décision 6.1-3).
    duree_consultation_minutes SMALLINT    NOT NULL DEFAULT 30
                                          CHECK (duree_consultation_minutes > 0)
);

-- Recherche par spécialité (filtre patient, P2/S4) et comptage pour RG-11.
CREATE INDEX ix_medecin_specialite ON medecin (specialite_id);
