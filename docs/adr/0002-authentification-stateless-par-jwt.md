# ADR 0002 — Authentification stateless par JWT plutôt que sessions HTTP

- **Statut** : Acceptée (26 décembre 2026)
- **Date** : 26 décembre 2026
- **Sprint** : S2 (issues #7 et #8)
- **Règles concernées** : RG-10, RG-12, RG-17, RG-20 (voir `docs/user-stories.md`)

## Contexte

Le sprint S2 doit permettre à un patient de créer un compte et de se connecter (P1),
puis à un administrateur de créer un compte secrétaire (A2). Quatre rôles coexistent
(ADMIN, MEDECIN, SECRETAIRE, PATIENT) et chaque endpoint devra vérifier le rôle
(RG-12) : masquer un bouton côté Angular ne suffit pas.

L'application est une API REST consommée par un frontend Angular servi ailleurs
(localhost:4200 en dev, un hébergeur en prod). Le plan de développement impose
« un intercepteur JWT » côté frontend, et les « notions à maîtriser » du projet
citent explicitement JWT et Spring Security.

La question : comment le serveur reconnaît-il l'utilisateur à chaque requête ?

## Options envisagées

### Option 1 — Sessions HTTP classiques (stockées côté serveur)

Le serveur garde l'état dans une `HttpSession`, le navigateur reçoit un simple
identifiant de session dans un cookie.

- ✅ Révocation immédiate : supprimer la session tue l'accès sur-le-champ.
- ✅ Le cookie `httpOnly` n'est pas lisible par JavaScript.
- ❌ **Le serveur doit garder l'état** : chaque requête va chercher la session en
  mémoire (ou en base, ou dans Redis). C'est ce qu'on appelle *stateful*.
- ❌ Complique le passage à l'échelle et l'ajout de serveurs (partage de session).
- ❌ Couplage fort avec le navigateur : un client non-browser (application mobile,
  test automatisé) doit gérer un cookie de session.

### Option 2 — Tokens opaques référencés côté serveur (style « remember me »)

Le serveur émet un jeton aléatoire stocké dans une table, le navigateur l'envoie dans
un header.

- ✅ Révocation possible (supprimer la ligne).
- ❌ **Une requête en base à chaque appel** pour résoudre le jeton.
- ❌ Reprend l'inconvénient principal des sessions sans leurs avantages.

### Option 3 — JWT signé, stateless ✅

Le serveur émet un jeton signé (JSON Web Token) contenant l'identité et le rôle.
Aucun état serveur : la vérification se fait par la seule signature. Le frontend
l'envoie dans l'en-tête `Authorization: Bearer …` via un intercepteur.

- ✅ **Stateless** : aucune session à stocker, le serveur vérifie la signature et
  lit les claims — compatible avec une mise à l'échelle horizontale.
- ✅ **Un seul passage en base au login** : ensuite le jeton porte le rôle, ce qui
  répond directement à l'exigence RG-12 (vérification du rôle à chaque endpoint).
- ✅ Standard RFC 7519 : fonctionne avec n'importe quel client (Angular, mobile, tests).
- ✅ Correspond au plan du projet et aux notions à maîtriser.
- ❌ **Révocation difficile** : un jeton volé reste valide jusqu'à son expiration —
  pas de « déconnexion serveur » immédiate.
- ❌ Le jeton contient de l'information lisible par le client (pas de secret dedans,
  mais l'identité et le rôle sont exposés — normal, ce sont des claims).
- ❌ Plus de code maison (génération, vérification, filtre) que les options 1 et 2.

## Décision

Nous retenons l'**option 3 : authentification stateless par JWT signé (HS256)**.

- **Émission** : à l'inscription (P1) et à la connexion, le service renvoie un token
  contenant `sub` (identifiant utilisateur), `email` et `role`, signé avec une clé
  secrète lue dans la variable d'environnement `JWT_SECRET` (jamais dans le code).
- **Vérification** : un filtre `JwtAuthenticationFilter` lit l'en-tête
  `Authorization: Bearer …`, vérifie la signature et l'expiration, puis place le
  rôle dans le `SecurityContext` — Spring Security applique ensuite les règles
  `hasRole("ADMIN")` etc. sur chaque endpoint.
- **État** : `SessionCreationPolicy.STATELESS` — aucune session HTTP n'est créée.

### Compensations assumées (révocation)

Le problème « un token reste valide jusqu'à expiration » est traité par :
1. **Une durée de vie courte : 30 minutes** (`JWT_DUREE_VALIDITE`, configurable).
   Au-delà, l'utilisateur se reconnecte — acceptable pour un outil de clinique.
2. La règle **RG-17** (compte désactivé) est vérifiée **à chaque connexion** : un
   compte désactivé n'obtient plus de jeton. Les jetons déjà émis expirent en
   moins de 30 minutes.
3. Une révocation instantanée (liste noire de jetons) est **écartée pour S2** :
   elle introduirait un état serveur, ce que cette ADR cherche à éviter. À réexaminer
   si un jour un besoin métier l'exige (compromission d'un compte, par ex.).

### Choix d'implémentation

- **Bibliothèque** : **jjwt** (`io.jsonwebtoken`) plutôt que le *resource server*
  OAuth2 de Spring : le projet n'a pas de fournisseur d'identité externe, et écrire
  explicitement la génération/vérification montre la maîtrise du format JWT.
  (Alternative écartée : `spring-boot-starter-security-oauth2-resource-server`,
  plus de concepts — JWK, decoder — pour un bénéfice nul ici.)
- **Algorithme** : HMAC-SHA256 (HS256), une seule clé symétrique signe et vérifie.
  Suffisant pour un serveur unique ; une architecture à plusieurs services avec
  clés distinctes réclamerait RSA/ECDSA (RS256) — hors périmètre.

## Conséquences

### Sur le code
- Nouveaux packages : `security/` (`SecurityConfig`, `JwtService`,
  `JwtAuthenticationFilter`), `exception/` (`@RestControllerAdvice` qui renvoie un
  message + le code de règle, exigence du plan S2).
- `SecurityConfig` : CSRF désactivé (l'API n'utilise pas de cookie de session),
  en-tête **Content Security Policy** ajouté (protection XSS, voir ADR 0003),
  `/api/auth/**` public, `/api/admin/**` réservé au rôle ADMIN, tout le reste
  exige une authentification.

### Sur le modèle de données
- La table `utilisateur` (migration V2) porte `mot_de_passe_hash` (BCrypt, jamais
  en clair) et `actif` (RG-17). Elle devient la source d'identité du JWT.

### Sur les tests
- Tests unitaires : génération/vérification du token, expiration, signature fausse.
- Tests d'intégration (Testcontainers) : inscription → token, requête avec token
  valide/absent/falsifié, refus d'un non-ADMIN sur `/api/admin/**`.
- Le mot de passe est testé par le hash BCrypt : on vérifie `encoder.matches`,
  jamais une valeur en clair.

### Sur l'exploitation
- `JWT_SECRET` devient **obligatoire** en prod (échec au démarrage s'il manque) :
  une clé de ≥ 32 caractères, générée par environnement. Documentée dans `.env.example`.
- La clé en prod n'est **jamais** la clé de dev : un token de dev ne vaut rien en prod.
