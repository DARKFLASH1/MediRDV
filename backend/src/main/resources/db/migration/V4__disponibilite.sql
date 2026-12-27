-- MediRDV — migration S3 (issue #10) : disponibilités hebdomadaires des médecins.
--
-- Références : docs/modele-donnees.md (schéma §1, contraintes §3, index §5),
-- docs/user-stories.md (RG-05, RG-08, RG-09).
-- Le schéma vient uniquement de Flyway ; Hibernate vérifie la cohérence des
-- entités (ddl-auto: validate).
--
-- La table `disponibilite` est une plage récurrente par jour de la semaine.
-- Les créneaux ne sont JAMAIS stockés : on les calcule à partir de ces plages
-- selon la durée de consultation (RG-05, issue #9).

CREATE TABLE disponibilite (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Le médecin propriétaire. Pas de cascade : on désactive, on ne supprime
    -- pas (RG-17) ; un compte médecin n'est d'ailleurs jamais supprimé.
    medecin_id   BIGINT      NOT NULL REFERENCES medecin (utilisateur_id)
                             ON DELETE RESTRICT,
    -- 1 = lundi … 7 = dimanche (RG-13 : heure locale de la clinique).
    jour_semaine SMALLINT    NOT NULL CHECK (jour_semaine BETWEEN 1 AND 7),
    heure_debut  TIME        NOT NULL,
    -- RG-08 : la fin est strictement postérieure au début. La seconde partie
    -- de RG-08 (durée ≥ consultation, non-chevauchement) dépend du médecin
    -- ou d'autres plages : vérifiée par l'application (docs/modele-donnees.md §3).
    heure_fin    TIME        NOT NULL CHECK (heure_fin > heure_debut)
);

-- Calcul des créneaux (RG-05) et contrôle de chevauchement par jour (RG-08).
CREATE INDEX ix_disponibilite_medecin_jour ON disponibilite (medecin_id, jour_semaine);
