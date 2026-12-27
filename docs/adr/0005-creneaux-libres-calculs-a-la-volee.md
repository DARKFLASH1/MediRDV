# ADR 0005 — Créneaux libres calculés à la volée, horizon de 8 semaines, exclusion des rendez-vous par un port

- **Statut** : Acceptée (27 décembre 2026)
- **Date** : 27 décembre 2026
- **Sprint** : S3 (issue #9)
- **Règles concernées** : RG-05, RG-09, RG-13 (voir `docs/user-stories.md`)
- **ADR liée** : [ADR 0001 — anti-chevauchement par contrainte d'exclusion](0001-anti-chevauchement-par-contrainte-exclusion.md)

## Contexte

La story **P3 — Voir les créneaux libres d'un médecin** doit afficher, pour un
médecin, les créneaux à venir regroupés par jour. RG-05 fixe le principe : les
créneaux sont **calculés** à partir des disponibilités hebdomadaires (M1),
découpés selon la durée de consultation, en retirant ceux qui chevauchent un
rendez-vous actif, pour les seuls créneaux à venir et sur un horizon borné.

Trois contraintes se croisent :

1. **Le point à valider 4** de `docs/user-stories.md` demande un délai maximal
   de réservation à l'avance pour borner ce calcul : la disponibilité étant
   récurrente (« chaque lundi 9h-12h »), sans borne le calcul produit des
   créneaux jusqu'à la fin des temps.
2. **La table `rendez_vous` n'existe pas en S3** : elle arrive en S4 avec la
   réservation (issues #14 à #18), dont la conception (contraintes d'exclusion
   PostgreSQL, ADR 0001) n'est pas encore posée. L'ordre des sprints interdit
   de devancer son schéma.
3. **RG-13** impose des heures locales pour les disponibilités et des instants
   UTC pour les rendez-vous : la conversion doit vivre quelque part, y compris
   au passage à l'heure d'été.

## Options envisagées

### Option 1 — Stocker les créneaux dans une table

Une table `creneaux` générée à chaque modification de disponibilité.

- ✅ Lecture immédiate.
- ❌ Contredit RG-05 (« calculé, jamais stocké », `docs/modele-donnees.md`) et
  RG-09 : il faudrait resynchroniser la table à chaque changement de plage ou
  de durée de consultation, source de créneaux fantômes.

### Option 2 — Créer la table `rendez_vous` dès S3 pour filtrer

- ✅ Le filtrage serait testable de bout en bout dès maintenant.
- ❌ Fait déborder S3 sur le schéma de S4 sans que sa conception (statuts,
  contraintes d'exclusion, historique) soit cadrée, et multiplie les migrations
  à corriger avant même la première réservation.

### Option 3 — Calcul à la volée + port des rendez-vous actifs ✅

Les créneaux sont recalculés à chaque consultation du profil, et
l'exclusion des rendez-vous passe par une interface (port) dont S3 livre une
implémentation vide.

## Décision

1. **Calcul à la volée, jamais stocké** : `ProfilMedecinService` découpe les
   disponibilités du médecin selon sa durée de consultation, convertit chaque
   créneau en instant UTC dans le fuseau de la clinique
   (`medirdv.clinique.fuseau`, `Europe/Paris` par défaut), et ne retient que
   les créneaux strictement à venir.
2. **Horizon : 8 semaines**, `medirdv.reservation.horizon-jours: 56`
   (point à valider 4, hypothèse de travail retenue). La propriété vit sous
   `medirdv.reservation` : S4 y ajoutera les autres bornes (délai d'annulation
   RG-02, etc.).
3. **L'heure vient d'un bean `Clock`** (`HorlogeConfig`) : les tests fixent le
   temps au lieu d'attendre, aucun calcul n'est non déterministe.
4. **L'exclusion des rendez-vous actifs passe par le port
   `RendezVousActifs`** (`List<Periode> parMedecin(medecinId, debut, fin)`).
   En S3, l'implémentation `AucunRendezVous` renvoie une liste vide — non
   parce qu'on l'oublie, mais parce qu'aucun rendez-vous n'existe : filtrer
   n'aurait rien à retirer. Le contrat (« seuls les rendez-vous **actifs** »)
   et le filtrage sont couverts par les tests unitaires de
   `ProfilMedecinServiceTest`.

## Conséquences

- **RG-09 est gratuit** : rien n'étant stocké, modifier ou supprimer une plage
  ne peut pas toucher un rendez-vous — il n'y a rien à synchroniser.
- Les créneaux affichés sont toujours cohérents avec les disponibilités
  courantes, y compris après une modification du médecin.
- Le coût de calcul est négligeable (une poignée de plages × 57 jours) ; s'il
  devenait un problème, un cache viendrait **devant** le calcul, pas une table.
- **L'issue #15 (P4, S4) doit** : supprimer `AucunRendezVous`, implémenter le
  port avec une interrogation de `rendez_vous` (seuls les statuts actifs), et
  ajouter le test d'intégration correspondant — le filtrage n'est aujourd'hui
  prouvé qu'en unitaire, faute de table.
- Les tests d'intégration S3 vérifient le reste (alignement, heure locale,
  horizon, « aucun créneau ») sur un vrai PostgreSQL.
