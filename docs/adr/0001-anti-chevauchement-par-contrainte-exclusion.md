# ADR 0001 — Empêcher les chevauchements de rendez-vous par une contrainte d'exclusion PostgreSQL

- **Statut** : Acceptée (17 novembre 2026)
- **Date** : 16 novembre 2026
- **Règles concernées** : RG-01, RG-03, RG-06 (voir `docs/user-stories.md`)

## Contexte

Deux règles métier interdisent les chevauchements entre rendez-vous **actifs** (RESERVE, CONFIRME, ARRIVE) :

- **RG-01** : un médecin ne peut pas avoir deux rendez-vous actifs qui se chevauchent ;
- **RG-03** : un patient ne peut pas avoir deux rendez-vous actifs qui se chevauchent, quel que soit le médecin.

Un rendez-vous occupe l'intervalle `[debut, fin[`. Deux intervalles se chevauchent si `debut1 < fin2` et `debut2 < fin1`.

Ces règles doivent tenir **même quand deux demandes arrivent en même temps**, par exemple deux patients qui cliquent sur le même créneau à la même seconde. C'est le principal risque identifié dans le plan de développement (section 7).

Le cas naïf montre pourquoi une simple vérification dans le code ne suffit pas :

```
Transaction A                         Transaction B
SELECT … chevauchement ? → aucun
                                      SELECT … chevauchement ? → aucun
INSERT rendez-vous 9h00-9h30
COMMIT
                                      INSERT rendez-vous 9h00-9h30
                                      COMMIT   ← double réservation
```

Chaque transaction voit une base où le créneau est encore libre, et les deux réussissent. Une annotation `@Transactional` ne change rien à ce scénario : avec le niveau d'isolation par défaut de PostgreSQL (`READ COMMITTED`), la transaction B ne voit pas l'insertion de A, qui n'est pas encore validée.

Deux contraintes s'ajoutent :

- **La durée de consultation peut changer** (RG-09). Des rendez-vous de même médecin peuvent donc avoir des durées différentes, et deux rendez-vous peuvent se chevaucher sans commencer à la même heure (9h00-9h30 et 9h20-9h40).
- **Le report est atomique** (RG-06) : l'ancien rendez-vous passe à ANNULE et le nouveau est créé dans la même transaction.

## Options envisagées

### Option 1 — Vérification applicative seule

Le service exécute un `SELECT` de recherche de chevauchement, puis un `INSERT` s'il n'en trouve pas.

- ✅ Simple, messages d'erreur précis.
- ❌ **Ne résiste pas à la concurrence** (scénario ci-dessus). Écartée comme garantie unique.

### Option 2 — Index unique partiel sur `(medecin_id, debut)`

```sql
CREATE UNIQUE INDEX ux_rdv_medecin_debut ON rendez_vous (medecin_id, debut)
  WHERE statut IN ('RESERVE', 'CONFIRME', 'ARRIVE');
```

- ✅ Garanti par la base, très simple, portable.
- ❌ Ne détecte que deux rendez-vous qui commencent **exactement** à la même heure. Le cas 9h00-9h30 / 9h20-9h40 passe.
- ❌ Ne couvre pas RG-03 : un patient a des rendez-vous chez des médecins différents, à des heures de début différentes.

### Option 3 — Verrouillage optimiste (`@Version`)

- ❌ **Ne s'applique pas ici.** `@Version` détecte que deux transactions ont modifié **la même ligne existante**. Une réservation **insère une nouvelle ligne** : deux insertions concurrentes ne touchent aucune ligne commune, donc aucun conflit de version n'est détecté.
- Il reste utile ailleurs, par exemple pour deux secrétaires qui changent en même temps le statut du même rendez-vous.

### Option 4 — Verrouillage pessimiste (`SELECT … FOR UPDATE`)

Avant de réserver, on verrouille la ligne du médecin (et celle du patient pour RG-03). Les réservations concurrentes pour ce médecin attendent leur tour.

- ✅ Correct si tout le monde respecte le protocole, et indépendant du type de base.
- ❌ La garantie repose sur **la discipline du code** : un seul chemin qui oublie le verrou (une future fonctionnalité, un script) suffit à réintroduire le bug.
- ❌ Il faut verrouiller deux lignes (médecin et patient) dans un ordre fixe, sinon risque d'**interblocage** (*deadlock*).
- ❌ Sérialise toutes les réservations d'un même médecin.

### Option 5 — Isolation `SERIALIZABLE`

- ✅ PostgreSQL détecte lui-même les anomalies de concurrence.
- ❌ Les transactions en conflit échouent et doivent être **rejouées** : il faut un mécanisme de nouvelle tentative partout où l'on réserve.
- ❌ Coût et faux positifs plus élevés, comportement plus difficile à comprendre et à tester.

### Option 6 — Contrainte d'exclusion PostgreSQL ✅

PostgreSQL sait garantir qu'**aucune paire de lignes** ne vérifie une condition donnée. Ici : même médecin **et** intervalles qui se chevauchent (`&&`), seulement pour les statuts actifs.

- ✅ Exprime **exactement** la règle métier, y compris avec des durées différentes.
- ✅ Garantie par la base, quel que soit le code qui écrit : impossible à contourner.
- ✅ Couvre RG-01 **et** RG-03 avec deux contraintes du même type.
- ✅ Aucun verrou explicite, aucune nouvelle tentative à gérer.
- ❌ Spécifique à PostgreSQL (non portable vers MySQL ou H2).
- ❌ Nécessite l'extension `btree_gist` et une notion moins connue des développeurs.

## Décision

Nous retenons l'**option 6** : deux contraintes d'exclusion PostgreSQL sur la table `rendez_vous`, l'une par médecin (RG-01), l'autre par patient (RG-03), limitées aux statuts actifs.

Nous conservons **aussi** une vérification applicative (option 1) dans le service, **uniquement pour l'expérience utilisateur** : elle produit un message précis dans le cas courant. La contrainte reste la seule **garantie** ; elle tranche les cas concurrents que la vérification laisse passer.

### Esquisse de la migration Flyway (sprint S4)

```sql
-- Permet de combiner une égalité sur un entier (medecin_id) et un
-- chevauchement d'intervalles (&&) dans un même index GiST.
CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE rendez_vous
  ADD CONSTRAINT ex_rdv_medecin_chevauchement
  EXCLUDE USING gist (
    medecin_id WITH =,
    tstzrange(debut, fin, '[)') WITH &&
  )
  WHERE (statut IN ('RESERVE', 'CONFIRME', 'ARRIVE'));

ALTER TABLE rendez_vous
  ADD CONSTRAINT ex_rdv_patient_chevauchement
  EXCLUDE USING gist (
    patient_id WITH =,
    tstzrange(debut, fin, '[)') WITH &&
  )
  WHERE (statut IN ('RESERVE', 'CONFIRME', 'ARRIVE'));
```

Points de lecture :

- `tstzrange(debut, fin, '[)')` : intervalle **fermé au début, ouvert à la fin**. Un rendez-vous 9h00-9h30 et un autre 9h30-10h00 ne se chevauchent donc pas, conformément au glossaire.
- `debut` et `fin` sont de type `timestamptz`, stockés en UTC (RG-13).
- La clause `WHERE` fait qu'un rendez-vous ANNULE, TERMINE ou ABSENT ne bloque plus rien : annuler libère immédiatement le créneau.

## Conséquences

### Sur le modèle de données
- La table `rendez_vous` stocke **`debut` et `fin`**, pas seulement `debut`. La fin ne peut pas être recalculée depuis la durée de consultation actuelle du médecin, puisque celle-ci peut changer (RG-09).
- La table porte `medecin_id` et `patient_id` directement, pour que les contraintes puissent s'appuyer dessus.

### Sur le code
- Une violation lève l'erreur PostgreSQL `23P01` (`exclusion_violation`). Spring la transforme en `DataIntegrityViolationException`.
- Le `@RestControllerAdvice` l'intercepte, identifie la contrainte à partir de son nom (`ex_rdv_medecin_chevauchement` ou `ex_rdv_patient_chevauchement`) et répond **409 Conflict** avec la référence de la règle (`RG-01` ou `RG-03`). D'où l'importance de noms de contraintes explicites.
- **Report (RG-06)** : dans la même transaction, on passe d'abord l'ancien rendez-vous à ANNULE, **puis** on insère le nouveau. Dans cet ordre, l'ancien n'est plus actif au moment de l'insertion, et un report vers un créneau qui chevauche l'ancien (par exemple décaler de 15 min) est accepté. Si l'insertion échoue, la transaction est annulée et l'ancien rendez-vous retrouve son statut.

### Sur les tests
- **Les tests d'intégration doivent tourner sur un vrai PostgreSQL** (Testcontainers). H2 ne connaît pas les contraintes d'exclusion. C'est déjà le choix du projet.
- Un test d'intégration de concurrence est obligatoire : deux threads réservent le même créneau en même temps (démarrage synchronisé, par exemple avec un `CountDownLatch`), et on vérifie qu'**une seule** réservation réussit.
- Des tests couvrent les cas limites : intervalles adjacents acceptés, chevauchement partiel refusé, créneau libéré après annulation.

### Sur l'exploitation
- Le projet est lié à PostgreSQL. C'est un choix assumé : c'est la base du projet dans tous les environnements (principe « même environnement partout »).
- `btree_gist` est une extension standard livrée avec PostgreSQL et déclarée *trusted* depuis PostgreSQL 13 : le propriétaire de la base peut l'installer sans être superutilisateur. Elle est disponible chez les principaux hébergeurs PostgreSQL managés.
