# ADR 0004 — Verrou de première connexion porté par une claim du JWT

- **Statut** : Acceptée (27 décembre 2026)
- **Date** : 27 décembre 2026
- **Sprint** : S3 (issue #11)
- **Règles concernées** : RG-19, RG-20 (voir `docs/user-stories.md`)
- **ADR liée** : [ADR 0002 — authentification stateless par JWT](0002-authentification-stateless-par-jwt.md)

## Contexte

L'issue A1 (création d'un compte médecin, et plus largement tout compte créé par
un administrateur) impose la règle **RG-19** : le mot de passe attribué à la
création est *temporaire*, et le compte doit le changer **à sa première
connexion** avant toute autre action.

Reste à trancher : **où le serveur décide-t-il qu'un compte est verrouillé ?**
La décision doit tenir deux contraintes :

1. le refus doit être **rapide** — il s'applique à *chaque* requête protégée,
   pas seulement à la première ;
2. elle doit être **fiable** — un compte verrouillé ne doit jamais passer,
   y compris avec un jeton encore valide émis avant le changement.

Le projet est volontairement **stateless** (ADR 0002) : pas de session côté
serveur, le jeton est la seule source de vérité pour l'identité.

## Options envisagées

### Option 1 — Vérifier le drapeau en base à chaque requête

Le filtre d'authentification joint `utilisateur` et lit
`mot_de_passe_temporaire` dans PostgreSQL pour chaque appel API.

- ✅ **Toujours à jour** : le drapeau tombe en base, immédiatement.
- ❌ **Un aller-retour base par requête**, alors que le projet n'en fait
  aucun aujourd'hui (état 100 % JWT) — coût et latence pour rien dans 99 %
  des cas.
- ❌ Contredit l'esprit stateless de l'ADR 0002.

### Option 2 — Révoquer le jeton (liste noire côté serveur)

À la création, le serveur garde la trace des jetons à bloquer.

- ❌ Nécessite **un état partagé** (base ou cache) consulté à chaque requête :
  même coût que l'option 1, en plus de la logique de purge.
- ❌ L'administrateur ne crée pas de jeton : c'est le *compte* qui est
  verrouillé, pas un jeton émis.

### Option 3 — Claim `motDePasseTemporaire` dans le JWT + filtre 423

`JwtService.generer` écrit la claim `motDePasseTemporaire` à l'émission du
jeton, à partir du drapeau de la base. Un filtre placé **après**
`JwtAuthenticationFilter` lit la claim du principal et répond **423 Locked**
(*« Le mot de passe doit être changé (RG-19) »*) sur toute route **hors
liste « hors verrou »**.

- ✅ **Aucune lecture de base** : la décision tient dans le jeton déjà décodé.
- ✅ **Une seule pièce maîtresse** : le drapeau en base est la vérité, la claim
  en est un reflet émis à un instant donné.
- ✅ Testable unitairement (filtre + claim), et testable de bout en bout
  (connexion → 423 → changement → 200).
- ❌ **Désynchronisation possible jusqu'à l'expiration du jeton** : si le
  compte est déverrouillé en base, un ancien jeton « temporaire » reste
  refusé — et inversement, un jeton émis *avant* la réouverture d'un compte
  ne porte pas le verrou. Le second sens ne se produit pas ici (le verrou ne
  se pose qu'à la création du compte, avant tout jeton du compte) ; le
  premier est **voulu** : il force le client à adopter le jeton neuf.

## Décision

On retient l'**option 3**.

Mise en œuvre :

- **Émission** : `JwtService.generer(Utilisateur)` ajoute la claim
  `motDePasseTemporaire` (valeur du drapeau `mot_de_passe_temporaire`, migration
  V2). Les connexions et le changement de mot de passe passent par là.
- **Refus** : `VerrouPremiereConnexionFilter`, enregistré dans `SecurityConfig`
  avec `addFilterAfter(…, JwtAuthenticationFilter.class)`, renvoie
  **423** avec un corps `{ message, code: "RG-19" }` si le principal est
  connecté **et** porte la claim à `true`, sauf si le chemin figure dans
  `medirdv.verrou.hors-verrou` (liste partagée avec la whitelist de sécurité :
  `/api/auth/**`, `/api/health`, `/error`).
- **Sortie du verrou** : `PUT /api/auth/mot-de-passe` exige le mot de passe
  actuel (RG-20 : 8 caractères minimum), remplace le hash et repasse le
  drapeau à `FALSE` **en une seule écriture**
  (`Utilisateur.changerMotDePasse`), puis **réémet un jeton** : un jeton reste
  immuable, l'ancien porterait encore la claim « temporaire » et le compte
  resterait bloqué.
- **Rétrocompatibilité** : un jeton émis avant cette ADR n'a pas la claim →
  traité comme « non verrouillé ». Aucun utilisateur n'était verrouillé à ce
  stade (A1 est le premier compte créé avec la règle), donc sans risque.

## Conséquences

- Le refus 423 est **aussi rapide qu'un 401** : aucune lecture de base.
- Le client (Angular) reçoit 423 et redirige vers `/mot-de-passe`
  (intercepteur HTTP) ; la connexion avec `motDePasseTemporaire: true`
  mène directement à la même page.
- La durée de vie du jeton borne la désynchronisation : 30 minutes (durée de
  validité configurée), un ordre de grandeur sans effet visible.
- Les `@WebMvcTest` existants sont inchangés : le verrou est un `@Bean` de
  `SecurityConfig`, sans dépendance repository.
