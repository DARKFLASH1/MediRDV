# MediRDV — User stories, critères d'acceptation et règles métier

Version 1.1 — 16 novembre 2026

| Version | Date | Changements |
| --- | --- | --- |
| 1.0 | 16/11/2026 | Première rédaction |
| 1.1 | 16/11/2026 | Relecture : chevauchement côté médecin, validité d'un créneau, historique des statuts, ARRIVE/ABSENT depuis RESERVE, désactivation des comptes, réservation par la secrétaire, clôture par le médecin, estimations et sprints |

## 1. Glossaire

- **Disponibilité** : plage horaire hebdomadaire d'un médecin (jour de la semaine, heure de début, heure de fin), en heure locale de la clinique. Stockée en base.
- **Créneau** : intervalle `[début, début + durée de consultation[` obtenu en découpant une disponibilité. **Calculé, jamais stocké** (RG-05).
- **Rendez-vous actif** : rendez-vous au statut RESERVE, CONFIRME ou ARRIVE. Les statuts TERMINE, ANNULE et ABSENT sont **inactifs**.
- **Chevauchement** : deux intervalles `[d1, f1[` et `[d2, f2[` se chevauchent si `d1 < f2` et `d2 < f1`. Un rendez-vous de 9h00 à 9h30 et un autre de 9h30 à 10h00 **ne se chevauchent pas**.

## 2. Règles métier

### 2.1 Réservation et créneaux

| Réf. | Règle |
| --- | --- |
| RG-01 | Un médecin ne peut pas avoir deux rendez-vous actifs qui se chevauchent. |
| RG-03 | Un patient ne peut pas avoir deux rendez-vous actifs qui se chevauchent, quel que soit le médecin. |
| RG-05 | Les créneaux libres sont calculés à partir des disponibilités du médecin, découpées selon sa durée de consultation, en retirant les créneaux qui chevauchent un rendez-vous actif. Seuls les créneaux dont le début est dans le futur sont proposés, sur un horizon limité (voir point à valider 4). |
| RG-14 | Un motif de consultation est obligatoire à la réservation (texte court, 255 caractères maximum). |
| RG-15 | Un rendez-vous ne peut être réservé que sur un créneau valide : il commence dans le futur, il est entièrement contenu dans une disponibilité du médecin, son début est aligné sur le découpage de cette disponibilité et sa durée est la durée de consultation du médecin. Toute autre demande est refusée, même envoyée directement à l'API. |
| RG-18 | On ne peut pas réserver chez un médecin dont le compte est désactivé (RG-17). |

### 2.2 Annulation et report

| Réf. | Règle |
| --- | --- |
| RG-02 | Un patient peut annuler un rendez-vous seulement si `début du rendez-vous − maintenant ≥ 2 h`. À exactement 2 h, l'annulation est autorisée. La secrétaire n'est pas soumise à cette limite. |
| RG-06 | Reporter un rendez-vous = annuler l'ancien et réserver le nouveau en une seule opération atomique (une seule transaction). Si le nouveau créneau est refusé, l'ancien rendez-vous reste inchangé. Pour un patient, le report est soumis à la même limite que RG-02, appliquée à l'ancien rendez-vous. |

### 2.3 Cycle de vie d'un rendez-vous

| Réf. | Règle |
| --- | --- |
| RG-04 | Transitions autorisées, toutes les autres sont refusées :<br>• RESERVE → CONFIRME<br>• RESERVE ou CONFIRME → ARRIVE<br>• RESERVE ou CONFIRME → ABSENT<br>• RESERVE ou CONFIRME → ANNULE<br>• ARRIVE → TERMINE<br>TERMINE, ANNULE et ABSENT sont des états finaux. La confirmation est donc facultative : un rendez-vous non confirmé peut quand même être marqué arrivé ou absent. |
| RG-07 | ARRIVE ne peut être posé que le jour du rendez-vous (dans le fuseau de la clinique). ABSENT ne peut être posé que le jour du rendez-vous, après son heure de début. |
| RG-16 | Chaque changement de statut, quel que soit son auteur (patient, secrétaire, médecin), est historisé : ancien statut, nouveau statut, utilisateur, date et heure. L'historique n'est jamais modifié ni supprimé. |

```
              ┌──────────► ANNULE
              │
RESERVE ──► CONFIRME ──► ARRIVE ──► TERMINE
   │          │
   │          └──────────► ABSENT
   └─► (ARRIVE, ABSENT, ANNULE aussi possibles directement depuis RESERVE)
```

### 2.4 Disponibilités

| Réf. | Règle |
| --- | --- |
| RG-08 | Les disponibilités d'un même médecin ne peuvent pas se chevaucher le même jour de la semaine. L'heure de fin est strictement postérieure à l'heure de début, et la plage dure au moins une durée de consultation. |
| RG-09 | Modifier ou supprimer une disponibilité, ou changer la durée de consultation d'un médecin, n'annule ni ne modifie les rendez-vous déjà pris. Les changements ne s'appliquent qu'aux réservations futures. |

### 2.5 Comptes et référentiel

| Réf. | Règle |
| --- | --- |
| RG-10 | Les patients créent eux-mêmes leur compte. Les comptes médecin, secrétaire et administrateur sont créés uniquement par un administrateur. L'email est unique (sans tenir compte des majuscules). |
| RG-11 | Une spécialité rattachée à au moins un médecin ne peut pas être supprimée. Le nom d'une spécialité est unique (sans tenir compte des majuscules). |
| RG-17 | Un compte n'est jamais supprimé, il est **désactivé**, pour conserver l'historique des rendez-vous. Un compte désactivé ne peut plus se connecter. Un médecin désactivé n'apparaît plus dans la recherche. La désactivation d'un médecin est refusée tant qu'il a des rendez-vous actifs à venir. |
| RG-19 | Un compte créé par un administrateur reçoit un mot de passe temporaire, qui doit être changé à la première connexion. Tant qu'il ne l'est pas, aucune autre action n'est possible. |
| RG-20 | Un mot de passe fait au moins 8 caractères. |

### 2.6 Permissions

| Réf. | Règle |
| --- | --- |
| RG-12 | • **Patient** : voit et modifie uniquement ses propres rendez-vous.<br>• **Médecin** : voit uniquement son agenda ; peut passer ses propres rendez-vous de ARRIVE à TERMINE.<br>• **Secrétaire** : gère les rendez-vous de tous les médecins (réservation pour un patient, changements de statut).<br>• **Administrateur** : gère les comptes et les spécialités. Il n'agit pas sur les rendez-vous. |

### 2.7 Dates et heures

| Réf. | Règle |
| --- | --- |
| RG-13 | Les instants (début d'un rendez-vous, historique) sont **stockés en UTC**. Ils sont saisis et affichés dans le fuseau de la clinique (`Europe/Paris`, configurable). Les disponibilités sont des heures locales (« lundi 9h-12h ») : un lundi 9h reste un lundi 9h après le passage à l'heure d'été. |

## 3. User stories par rôle

Les critères d'acceptation suivent le format *Étant donné / Quand / Alors*.
Estimation : **S** (moins d'une journée), **M** (1 à 2 jours), **L** (plus de 2 jours). Le sprint visé renvoie au plan de développement.

### 3.1 Patient

**P1 — Créer un compte et se connecter** · M · Sprint S2

En tant que patient, je veux créer un compte et me connecter afin de réserver et suivre mes rendez-vous.

- Étant donné un email non utilisé, quand je valide le formulaire d'inscription (nom, prénom, téléphone, email, mot de passe), alors mon compte patient est créé et je suis connecté.
- Étant donné un email déjà utilisé, quelle que soit la casse, quand je m'inscris, alors l'inscription est refusée avec un message clair (RG-10).
- Étant donné un mot de passe de moins de 8 caractères, quand je m'inscris, alors l'inscription est refusée (RG-20).
- Étant donné de mauvais identifiants, quand je me connecte, alors l'accès est refusé sans préciser lequel des deux champs est faux.
- Étant donné un compte désactivé, quand je me connecte avec les bons identifiants, alors l'accès est refusé (RG-17).

**P2 — Chercher un médecin** · S · Sprint S4

En tant que patient, je veux chercher un médecin par spécialité ou par nom afin de trouver le bon praticien.

- Étant donné que je suis connecté, quand je filtre par spécialité, alors seuls les médecins actifs de cette spécialité sont affichés.
- Étant donné que je suis connecté, quand je saisis une partie du nom (sans tenir compte des majuscules ni des accents), alors la liste se réduit aux médecins correspondants.
- Étant donné une recherche sans correspondance, quand je la lance, alors un message « Aucun résultat » est affiché.
- Étant donné un médecin désactivé, quand je cherche son nom, alors il n'apparaît pas (RG-17).

**P3 — Voir les créneaux libres d'un médecin** · L · Sprint S3

En tant que patient, je veux voir les créneaux libres d'un médecin afin de choisir un horaire.

- Étant donné un médecin avec des disponibilités, quand j'ouvre son profil, alors je vois ses créneaux libres à venir, regroupés par jour, en heure locale de la clinique (RG-05, RG-13).
- Étant donné un créneau qui chevauche un rendez-vous actif, quand j'ouvre le profil, alors ce créneau n'apparaît pas.
- Étant donné un créneau dont le début est passé, quand j'ouvre le profil, alors ce créneau n'apparaît pas.
- Étant donné un créneau libéré par une annulation, quand j'ouvre le profil, alors il apparaît de nouveau.
- Étant donné un médecin sans disponibilité, quand j'ouvre son profil, alors un message indique qu'aucun créneau n'est disponible.

**P4 — Réserver une consultation** · L · Sprint S4

En tant que patient, je veux réserver un créneau afin d'obtenir une consultation sans appeler la clinique.

- Étant donné un créneau libre, quand je le sélectionne, saisis un motif et valide, alors un rendez-vous au statut RESERVE est créé, apparaît dans ma liste, et la création est historisée (RG-16).
- Étant donné que quelqu'un a réservé un créneau qui chevauche le mien juste avant moi, quand je valide, alors la réservation est refusée et je suis invité à choisir un autre créneau (RG-01).
- Étant donné deux demandes simultanées sur le même créneau, quand elles arrivent en même temps, alors une seule réussit (test d'intégration de concurrence).
- Étant donné que j'ai déjà un rendez-vous actif qui chevauche ce créneau, chez n'importe quel médecin, quand je valide, alors la réservation est refusée avec un message explicite (RG-03).
- Étant donné un motif vide, quand je valide, alors la réservation est refusée (RG-14).
- Étant donné une demande envoyée directement à l'API pour un horaire hors disponibilité, non aligné ou passé, quand elle est traitée, alors elle est refusée (RG-15).

**P5 — Annuler un rendez-vous** · M · Sprint S4

En tant que patient, je veux annuler un rendez-vous afin de libérer le créneau si je suis indisponible.

- Étant donné un rendez-vous RESERVE ou CONFIRME qui commence dans 2 h ou plus, quand je l'annule, alors son statut passe à ANNULE, le créneau redevient libre et l'annulation est historisée (RG-02, RG-16).
- Étant donné un rendez-vous qui commence dans exactement 2 h, quand je l'annule, alors l'annulation est acceptée (cas limite de RG-02).
- Étant donné un rendez-vous qui commence dans moins de 2 h, quand j'affiche mes rendez-vous, alors le bouton d'annulation est désactivé ; et quand j'envoie la demande à l'API, alors elle est refusée avec un message citant la règle des 2 h (RG-02).
- Étant donné un rendez-vous ARRIVE, TERMINE, ABSENT ou déjà ANNULE, quand je tente de l'annuler, alors la demande est refusée (RG-04).

**P6 — Reporter un rendez-vous** · M · Sprint S4

En tant que patient, je veux reporter un rendez-vous sur un autre créneau afin de ne pas perdre ma consultation.

- Étant donné un rendez-vous RESERVE ou CONFIRME qui commence dans 2 h ou plus, quand je choisis un nouveau créneau libre, alors l'ancien passe à ANNULE et le nouveau est créé au statut RESERVE, en une seule opération (RG-06).
- Étant donné un nouveau créneau pris, invalide ou qui chevauche un autre de mes rendez-vous, quand je valide le report, alors il échoue et l'ancien rendez-vous reste inchangé (RG-06).
- Étant donné un rendez-vous qui commence dans moins de 2 h, quand je demande un report, alors il est refusé (RG-02).
- Étant donné un report réussi, quand je consulte l'historique, alors l'annulation de l'ancien et la création du nouveau sont tracées (RG-16).

**P7 — Consulter mes rendez-vous** · S · Sprint S4

En tant que patient, je veux consulter mes rendez-vous afin de suivre mon historique et mes prochaines consultations.

- Étant donné que j'ai des rendez-vous, quand j'ouvre « Mes rendez-vous », alors je vois deux sections, à venir et passés, avec médecin, spécialité, date, heure (heure locale), motif et statut.
- Étant donné le rendez-vous d'un autre patient, quand je tente d'y accéder par l'API, alors l'accès est refusé (RG-12).

### 3.2 Médecin

**M1 — Définir mes disponibilités hebdomadaires** · M · Sprint S3

En tant que médecin, je veux définir mes plages de disponibilité par jour de la semaine afin de contrôler les créneaux proposés aux patients.

- Étant donné une plage valide (jour, heure de début, heure de fin), quand je l'ajoute, alors elle est enregistrée et génère des créneaux pour les semaines à venir (RG-05).
- Étant donné une plage dont la fin est antérieure ou égale au début, ou plus courte qu'une consultation, quand je l'ajoute, alors elle est refusée (RG-08).
- Étant donné une plage qui chevauche une plage existante le même jour, quand je l'ajoute, alors elle est refusée (RG-08).
- Étant donné des rendez-vous à venir sur une plage, quand je la modifie ou la supprime, alors ces rendez-vous sont conservés et je suis averti de leur existence (RG-09).

**M2 — Consulter mon agenda** · M · Sprint S5

En tant que médecin, je veux consulter mon agenda afin de préparer mes consultations.

- Étant donné que j'ai des rendez-vous, quand j'ouvre mon agenda, alors je vois mes rendez-vous actifs par jour et par semaine, avec patient, heure, motif et statut.
- Étant donné les rendez-vous d'un autre médecin, quand je tente d'y accéder, alors l'accès est refusé (RG-12).
- Étant donné un rendez-vous annulé, quand j'affiche mon agenda, alors il n'occupe pas de créneau dans la vue.

**M3 — Clôturer une consultation** · S · Sprint S5

En tant que médecin, je veux marquer une consultation comme terminée afin que la clinique sache que le patient a été reçu.

- Étant donné un de mes rendez-vous ARRIVE, quand je clique sur « Terminé », alors il passe à TERMINE et le changement est historisé (RG-04, RG-16).
- Étant donné un rendez-vous dans un autre statut que ARRIVE, quand je tente de le terminer, alors l'action est refusée (RG-04).
- Étant donné le rendez-vous d'un autre médecin, quand je tente de le terminer, alors l'action est refusée (RG-12).

### 3.3 Secrétaire

> Les stories de la secrétaire sont préfixées **SE** pour ne pas être confondues avec les sprints S1 à S6.

**SE1 — Voir les rendez-vous du jour** · M · Sprint S5

En tant que secrétaire, je veux voir tous les rendez-vous du jour afin d'accueillir les patients et organiser la clinique.

- Étant donné des rendez-vous aujourd'hui, quand j'ouvre le tableau du jour, alors je vois ceux de tous les médecins, triés par heure, avec leur statut.
- Étant donné le tableau du jour, quand je filtre par médecin ou par statut, alors seuls les rendez-vous correspondants sont affichés.

**SE2 — Marquer un patient comme « arrivé »** · S · Sprint S5

En tant que secrétaire, je veux marquer l'arrivée d'un patient afin que le médecin sache qu'il est présent.

- Étant donné un rendez-vous RESERVE ou CONFIRME du jour, quand je clique sur « Arrivé », alors le statut passe à ARRIVE (RG-04, RG-07).
- Étant donné un rendez-vous d'un autre jour, quand je clique sur « Arrivé », alors l'action est refusée (RG-07).
- Étant donné un rendez-vous ARRIVE, TERMINE, ANNULE ou ABSENT, quand je clique sur « Arrivé », alors l'action est refusée (RG-04).

**SE3 — Marquer un patient comme « absent »** · S · Sprint S5

En tant que secrétaire, je veux marquer l'absence d'un patient afin de libérer le médecin et de garder une trace.

- Étant donné un rendez-vous RESERVE ou CONFIRME du jour dont l'heure de début est dépassée, quand je clique sur « Absent », alors le statut passe à ABSENT (RG-04, RG-07).
- Étant donné un rendez-vous dont l'heure de début n'est pas atteinte, quand je clique sur « Absent », alors l'action est refusée (RG-07).

**SE4 — Changer le statut d'un rendez-vous** · M · Sprint S5

En tant que secrétaire, je veux confirmer, terminer ou annuler un rendez-vous afin de faire avancer son cycle de vie.

- Étant donné un rendez-vous RESERVE, quand je le confirme, alors il passe à CONFIRME.
- Étant donné un rendez-vous ARRIVE, quand je le termine, alors il passe à TERMINE.
- Étant donné un rendez-vous RESERVE ou CONFIRME, même à moins de 2 h, quand je l'annule, alors il passe à ANNULE (RG-02).
- Étant donné une transition absente de RG-04, quand je la demande, alors elle est refusée avec un message indiquant les statuts autorisés.
- Étant donné un changement de statut réussi, quand je consulte l'historique, alors il indique qui l'a fait et quand (RG-16).

**SE5 — Réserver pour un patient** · M · Sprint S5

En tant que secrétaire, je veux réserver un rendez-vous pour un patient qui appelle la clinique afin qu'il ne soit pas obligé d'utiliser l'application.

- Étant donné un patient existant, retrouvé par son nom ou son email, et un créneau libre, quand je saisis un motif et valide, alors un rendez-vous RESERVE est créé à son nom, et l'historique indique que je l'ai créé (RG-16).
- Étant donné un créneau pris, invalide, ou qui chevauche un autre rendez-vous actif du patient, quand je valide, alors la réservation est refusée (RG-01, RG-03, RG-15).
- Étant donné un patient sans compte, quand je le cherche, alors il n'est pas trouvé et il doit d'abord créer son compte (voir point à valider 3).

### 3.4 Administrateur

**A1 — Créer un compte médecin** · M · Sprint S3

En tant qu'administrateur, je veux créer un compte médecin afin de lui donner accès à son agenda.

- Étant donné une spécialité existante, quand je renseigne nom, prénom, email, spécialité et durée de consultation (30 min par défaut), alors le compte est créé avec le rôle MEDECIN et un mot de passe temporaire, affiché une seule fois à l'écran (RG-19).
- Étant donné un email déjà utilisé, quand je valide, alors la création est refusée (RG-10).
- Étant donné une spécialité inexistante, quand je valide, alors la création est refusée.
- Étant donné un compte créé, quand le médecin se connecte la première fois, alors il doit changer son mot de passe avant toute autre action (RG-19).

**A2 — Créer un compte secrétaire** · S · Sprint S2

En tant qu'administrateur, je veux créer un compte secrétaire afin de lui donner accès à la gestion des rendez-vous.

- Étant donné un email non utilisé, quand je renseigne nom, prénom et email, alors le compte est créé avec le rôle SECRETAIRE et un mot de passe temporaire, affiché une seule fois (RG-19).
- Étant donné un email déjà utilisé, quand je valide, alors la création est refusée (RG-10).

**A3 — Gérer les spécialités** · S · Sprint S3

En tant qu'administrateur, je veux créer, renommer et supprimer des spécialités afin de maintenir le catalogue de la clinique.

- Étant donné un nom unique, quand j'ajoute une spécialité, alors elle est disponible pour la création des médecins et le filtre patient.
- Étant donné un nom déjà existant, quelle que soit la casse, quand j'ajoute ou renomme une spécialité, alors l'opération est refusée (RG-11).
- Étant donné une spécialité rattachée à au moins un médecin, quand je tente de la supprimer, alors la suppression est refusée (RG-11).

**A4 — Désactiver et réactiver un compte** · S · Sprint S3

En tant qu'administrateur, je veux désactiver un compte afin de retirer l'accès d'une personne qui a quitté la clinique sans perdre l'historique.

- Étant donné un compte actif, quand je le désactive, alors la personne ne peut plus se connecter et ses données restent consultables (RG-17).
- Étant donné un médecin avec des rendez-vous actifs à venir, quand je tente de le désactiver, alors l'opération est refusée et le nombre de rendez-vous concernés est indiqué (RG-17).
- Étant donné un compte désactivé, quand je le réactive, alors la personne peut de nouveau se connecter.
- Étant donné mon propre compte, quand je tente de le désactiver, alors l'opération est refusée (pour ne pas perdre le dernier accès administrateur).

## 4. Exigences transverses

- Les mots de passe sont stockés hachés (BCrypt), jamais en clair.
- Chaque endpoint vérifie le rôle **et** la propriété de la ressource (RG-12) : masquer un bouton côté Angular ne suffit pas.
- Les chevauchements (RG-01 et RG-03) sont garantis **par la base de données**, pas seulement par l'application, pour résister aux réservations simultanées. Piste : contrainte d'exclusion PostgreSQL sur un intervalle de temps, limitée aux statuts actifs (voir [ADR 0001](adr/0001-anti-chevauchement-par-contrainte-exclusion.md)).
- Les erreurs métier renvoient un message compréhensible et la référence de la règle enfreinte (ex. `RG-02`).
- L'interface est utilisable sur mobile (la plupart des patients réserveront depuis un téléphone).

## 5. Récapitulatif du backlog

| Story | Titre | Estimation | Sprint |
| --- | --- | --- | --- |
| P1 | Créer un compte et se connecter | M | S2 |
| A2 | Créer un compte secrétaire | S | S2 |
| A1 | Créer un compte médecin | M | S3 |
| A3 | Gérer les spécialités | S | S3 |
| A4 | Désactiver et réactiver un compte | S | S3 |
| M1 | Définir mes disponibilités | M | S3 |
| P3 | Voir les créneaux libres | L | S3 |
| P2 | Chercher un médecin | S | S4 |
| P4 | Réserver une consultation | L | S4 |
| P5 | Annuler un rendez-vous | M | S4 |
| P6 | Reporter un rendez-vous | M | S4 |
| P7 | Consulter mes rendez-vous | S | S4 |
| M2 | Consulter mon agenda | M | S5 |
| M3 | Clôturer une consultation | S | S5 |
| SE1 | Voir les rendez-vous du jour | M | S5 |
| SE2 | Marquer « arrivé » | S | S5 |
| SE3 | Marquer « absent » | S | S5 |
| SE4 | Changer le statut | M | S5 |
| SE5 | Réserver pour un patient | M | S5 |

## 6. Décisions prises et points à valider

### 6.1 Décisions prises lors de la relecture (version 1.1)

1. **La confirmation est facultative.** ARRIVE, ABSENT et ANNULE sont possibles depuis RESERVE (RG-04). Sans cela, un rendez-vous jamais confirmé ne pourrait être marqué ni arrivé ni absent, et resterait actif indéfiniment.
2. **Le chevauchement remplace l'unicité du créneau** côté médecin (RG-01). Une contrainte sur l'heure de début ne suffit pas dès que la durée de consultation change.
3. **Durée de consultation fixe par médecin**, 30 min par défaut (A1).
4. **Mot de passe temporaire affiché une seule fois** à l'administrateur, qui le transmet lui-même. L'envoi par email viendra avec le module mail (sprint S6).
5. **Le médecin peut clôturer ses consultations** (M3), en plus de la secrétaire.

### 6.2 Points encore ouverts

1. **Rendez-vous non clôturés** : que deviennent les rendez-vous encore RESERVE ou CONFIRME en fin de journée ? Piste : passage automatique à ABSENT par une tâche planifiée (`@Scheduled`, sprint S6).
2. **Rappels** par email ou SMS avant le rendez-vous : prévus au sprint S6 (email uniquement).
3. **Création d'un compte patient par la secrétaire**, pour un patient qui n'a pas de compte (SE5).
4. **Délai maximal de réservation à l'avance** : nécessaire pour borner le calcul des créneaux (RG-05). **Décidé : 8 semaines** (`medirdv.reservation.horizon-jours: 56`, ADR 0005).
5. **Réservation pour un proche** : non prévue.
6. **Absences du médecin** (congés, jours fériés, urgence) et prévenance des patients concernés : non prévues en V1.
7. **Mot de passe oublié** : aucune story ne permet à un utilisateur de réinitialiser son mot de passe. Piste :
   lien de réinitialisation à usage unique, à durée limitée, envoyé par email ; dépend du module mail (sprint S6).
   D'ici là, un administrateur peut réattribuer un mot de passe temporaire (RG-19). Repéré lors de la relecture
   des maquettes.
