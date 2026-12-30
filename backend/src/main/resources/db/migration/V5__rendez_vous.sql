-- MediRDV — migration S4 (issue #15) : rendez-vous et historique des statuts.
--
-- Références : docs/modele-donnees.md (schéma §1, contraintes §3, index §5),
-- docs/user-stories.md (RG-01, RG-03, RG-04, RG-14, RG-16),
-- docs/adr/0001-anti-chevauchement-par-contrainte-exclusion.md.
-- Le schéma vient uniquement de Flyway ; Hibernate vérifie la cohérence des
-- entités (ddl-auto: validate).

-- Permet de combiner une égalité sur un entier (medecin_id, patient_id) et un
-- chevauchement d'intervalles (&&) dans un même index GiST (ADR 0001).
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE rendez_vous (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    medecin_id  BIGINT       NOT NULL REFERENCES medecin (utilisateur_id)
                             ON DELETE RESTRICT,
    patient_id  BIGINT       NOT NULL REFERENCES patient (utilisateur_id)
                             ON DELETE RESTRICT,
    -- RG-13 : instants stockés en UTC ; la fin est stockée car la durée de
    -- consultation du médecin peut changer (RG-09, modèle de données §4).
    debut       TIMESTAMPTZ  NOT NULL,
    fin         TIMESTAMPTZ  NOT NULL,
    -- RG-04 : les 6 statuts du cycle de vie.
    statut      VARCHAR(20)  NOT NULL,
    -- RG-14 : motif obligatoire, 255 caractères maximum.
    motif       VARCHAR(255) NOT NULL,
    -- Verrouillage optimiste pour les modifications concurrentes d'un même
    -- rendez-vous (les doubles réservations sont empêchées par les
    -- contraintes d'exclusion ci-dessous).
    version     INTEGER      NOT NULL DEFAULT 0,
    cree_le     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_rendez_vous_fin_apres_debut CHECK (fin > debut),
    CONSTRAINT ck_rendez_vous_statut CHECK (
        statut IN ('RESERVE', 'CONFIRME', 'ARRIVE', 'TERMINE', 'ANNULE', 'ABSENT')),
    CONSTRAINT ck_rendez_vous_motif_non_vide CHECK (length(btrim(motif)) > 0),
    -- RG-01 / ADR 0001 : pas de chevauchement actif pour un même médecin.
    -- [) : deux rendez-vous adjacents (9h00-9h30 et 9h30-10h00) ne se
    -- chevauchent pas. Les statuts inactifs libèrent le créneau.
    CONSTRAINT ex_rdv_medecin_chevauchement EXCLUDE USING gist (
        medecin_id WITH =,
        tstzrange(debut, fin, '[)') WITH &&
    ) WHERE (statut IN ('RESERVE', 'CONFIRME', 'ARRIVE')),
    -- RG-03 / ADR 0001 : pas de chevauchement actif pour un même patient,
    -- quel que soit le médecin.
    CONSTRAINT ex_rdv_patient_chevauchement EXCLUDE USING gist (
        patient_id WITH =,
        tstzrange(debut, fin, '[)') WITH &&
    ) WHERE (statut IN ('RESERVE', 'CONFIRME', 'ARRIVE'))
);

CREATE INDEX ix_rendez_vous_medecin_debut ON rendez_vous (medecin_id, debut);
CREATE INDEX ix_rendez_vous_patient_debut ON rendez_vous (patient_id, debut);
CREATE INDEX ix_rendez_vous_debut ON rendez_vous (debut);

-- RG-16 : journal en ajout seul des changements de statut. La création d'un
-- rendez-vous est la première ligne (ancien_statut NULL).
CREATE TABLE historique_statut (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rendez_vous_id  BIGINT       NOT NULL REFERENCES rendez_vous (id)
                                 ON DELETE RESTRICT,
    ancien_statut   VARCHAR(20),
    nouveau_statut  VARCHAR(20)  NOT NULL,
    auteur_id       BIGINT       NOT NULL REFERENCES utilisateur (id)
                                 ON DELETE RESTRICT,
    modifie_le      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_historique_statut_ancien CHECK (
        ancien_statut IS NULL
        OR ancien_statut IN ('RESERVE', 'CONFIRME', 'ARRIVE', 'TERMINE', 'ANNULE', 'ABSENT')),
    CONSTRAINT ck_historique_statut_nouveau CHECK (
        nouveau_statut IN ('RESERVE', 'CONFIRME', 'ARRIVE', 'TERMINE', 'ANNULE', 'ABSENT'))
);

CREATE INDEX ix_historique_statut_rendez_vous ON historique_statut (rendez_vous_id);
