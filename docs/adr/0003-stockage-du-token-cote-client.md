# ADR 0003 — Stocker le token JWT dans le localStorage (avec protections XSS)

- **Statut** : Acceptée (26 décembre 2026)
- **Date** : 26 décembre 2026
- **Sprint** : S2 (issue #7)
- **Règles concernées** : RG-12, RG-17 (voir `docs/user-stories.md`)
- **ADR liée** : [ADR 0002 — authentification stateless par JWT](0002-authentification-stateless-par-jwt.md)

## Contexte

L'ADR 0002 a tranché : le serveur émet un JWT que le frontend doit renvoyer dans
l'en-tête `Authorization: Bearer …` à chaque requête (le plan du projet prévoit un
« intercepteur JWT »). Reste à décider **où le navigateur garde ce token** entre
deux requêtes, et comment se protéger si le stockage est vulnérable.

Rappel du mécanisme d'attaque : une faille **XSS** (*Cross-Site Scripting*) permet
à un attaquant d'exécuter du JavaScript dans la page. Tout ce que ce JavaScript peut
lire, l'attaquant peut le voler ; tout ce qu'il peut faire, il peut le faire en
votre place.

## Options envisagées

### Option 1 — `localStorage` + intercepteur `Authorization`

Le token est une simple chaîne dans le `localStorage`, l'intercepteur HTTP l'ajoute
dans l'en-tête.

- ✅ **Conforme au plan du projet** (intercepteur JWT) et au standard des API REST.
- ✅ Simple : une ligne pour lire, une pour effacer ; aucun réglage serveur.
- ✅ Pas de risque **CSRF** : un formulaire externe ne peut pas fabriquer l'en-tête
  `Authorization` — il faut du JavaScript *sur le domaine* pour l'ajouter.
- ❌ **Lisible par tout script exécuté sur la page** : en cas de XSS, le token part
  chez l'attaquant, qui s'en sert depuis sa machine jusqu'à son expiration.

### Option 2 — Cookie `httpOnly`

Le serveur pose le token dans un cookie `httpOnly` + `Secure` + `SameSite`, le
navigateur l'envoie tout seul.

- ✅ **Illisible par JavaScript** : le token n'est pas volable par un script XSS.
- ❌ L'attaquant XSS peut quand même **agir en votre place depuis la page** (il
  déclenche des requêtes qui porteront le cookie) : le cookie protège l'exfiltration,
  pas le détournement de session.
- ❌ Comme le navigateur envoie le cookie **automatiquement**, le risque **CSRF**
  réapparaît : il faut activer et tester la protection CSRF de Spring Security,
  gérer `SameSite`, le `XSRF-TOKEN` côté Angular…
- ❌ S'écarte du plan (inter JWT) et rend les tests automatisés plus lourds
  (il faut alors gérer les cookies dans les tests).

### Option 3 — `sessionStorage`

Identique au `localStorage` mais l'espace est purgé à la fermeture de l'onglet.

- ✅ Fenêtre d'exposition réduite (l'onglet fermé = jeton effacé).
- ❌ L'attaquant XSS qui tourne *pendant* la session vole quand même le token.
- ❌ L'utilisateur se reconnecte à chaque nouvelle session d'onglet : mauvaise
  expérience pour un patient qui rouvre l'application.

## Décision

Nous retenons l'**option 1 : `localStorage` + intercepteur `Authorization`**, en
assumant que **la protection contre XSS ne se joue pas sur le lieu de stockage** :
aucun stockage accessible au JavaScript n'est sûr si une faille XSS existe, et le
cookie `httpOnly` ne fait que déplacer le problème (détournement de session possible
sans vol de jeton, CSRF à gérer en plus). La priorité est donc d'**empêcher
l'injection de script à la racine**, puis de **limiter les dégâts** si une faille
passe.

### Défenses mises en place

**Racine — empêcher l'exécution de script injecté :**

1. **Angular échappe automatiquement** toute donnée affichée par `{{ }}` ou un
   binding. Règle de revue : **jamais** de `bypassSecurityTrustHtml()`, jamais de
   `innerHTML` branché sur une donnée utilisateur.
2. **Content Security Policy (CSP)** posée par Spring Security (en-tête HTTP) :
   `script-src 'self'` interdit au navigateur d'exécuter un script injecté ou venu
   d'un autre domaine — même si un HTML hostile parvient à s'insérer.
3. **Pas d'`eval`**, dépendances à jour (`npm audit` dans le suivi de CI).

**Dégâts — réduire la fenêtre d'exploitation :**

4. **Durée de vie du token : 30 minutes** (`JWT_DUREE_VALIDITE`, voir ADR 0002).
   Un token volé est vite inutilisable ; l'utilisateur se reconnecte.
5. **HTTPS** partout (déjà exigé) : le token ne transite jamais en clair.
6. **Aucun secret dans le token** : seulement identifiant, email et rôle — des
   données déjà visibles par leur propriétaire. La clé de signature reste côté serveur.

### Ce qui est explicitement écarté

- Le `httpOnly` + CSRF : protection réelle mais complexité disproportionnée pour
  un projet de portfolio en phase de construction. À réexaminer si l'application
  héberge un jour du contenu utilisateur réellement à risque (texte riche, imports).
- Les refresh tokens : horizon utile mais hors périmètre S2 (voir ADR 0002,
  compensation « durée de vie courte »).

## Conséquences

### Sur le code frontend
- `auth/` : `AuthService` (stockage/lecture/effacement du token sous la clé
  `medirdv_token`), `jwt.interceptor.ts` (ajoute `Authorization`), `auth.guard.ts`
  (routes protégées, redirection vers `/connexion`).
- Le rôle est lu dans le payload du JWT côté client **uniquement pour l'affichage
  et la navigation** (masquer des boutons) — la vraie vérification reste côté serveur
  (RG-12, ADR 0002).

### Sur les tests
- Tests du service d'authentification (stockage, déconnexion) et de la garde de
  routes (redirection sans token, refus du mauvais rôle).
- La revue de code vérifie l'absence de `innerHTML` / `bypassSecurityTrust*`.

### Sur l'exploitation
- Clé localStorage propre à l'origine : un autre site ne peut pas la lire (politique
  d'origine du navigateur), mais un XSS sur **notre** domaine peut — d'où la CSP.
