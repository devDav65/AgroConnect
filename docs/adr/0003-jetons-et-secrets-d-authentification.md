# ADR 0003 — Jetons d'authentification et stockage des secrets courts (OTP, refresh)

- **Statut** : accepté
- **Date** : 2026-12-02
- **Contexte du lot** : phase 2, lot 2 (identité)

## Contexte

CLAUDE.md §5 impose un access token JWT court (15 min), un refresh token opaque haché en base avec rotation et détection de réutilisation, et un OTP stocké haché dans Redis. Il ne précise ni l'algorithme de signature des JWT, ni la façon de hacher l'OTP et le refresh token.

Contraintes : un seul backend émet **et** vérifie les jetons (monolithe, [ADR 0001](0001-monolithe-modulaire.md)) ; développement en solo ; aucun secret dans le code ; pas de cryptographie écrite à la main.

Choix fonctionnels validés pour le lot 2 : connexion par numéro + mot de passe, OTP seulement pour l'inscription et la réinitialisation du mot de passe, téléphone seul (pas d'e-mail), backend seul (écrans au lot 4).

## Options pour la signature des JWT

1. **HS256 (HMAC-SHA256) avec une clé secrète** de 256 bits : simple, rapide ; la même clé signe et vérifie, ce qui convient quand l'émetteur et le vérificateur sont le même service.
2. **ES256 / RS256 (paire de clés)** : seule la clé publique sert à vérifier. Utile si d'autres services doivent vérifier les jetons sans pouvoir en émettre (JWKS). Gestion et rotation d'une paire de clés en plus.
3. **Jetons opaques uniquement** (introspection en base ou dans Redis à chaque requête) : révocation immédiate, mais une lecture de stockage par requête.

## Décision

### JWT : option 1, HS256

- Émission et vérification par Spring Security OAuth2 Resource Server (Nimbus) : aucune cryptographie maison.
- Clé de 256 bits minimum, encodée en Base64, lue dans `JWT_SECRET`. Le démarrage échoue si elle manque ou est trop courte. Aucune valeur par défaut en `prod`.
- En-tête `kid` dans chaque jeton, pour permettre une rotation de clé plus tard sans changer le format.
- Claims : `iss` et `aud` vérifiés, `sub` (id utilisateur), `sid` (session), `roles`, `iat`, `exp` (15 min).
- Les permissions sont résolues côté serveur à partir des rôles du jeton (référentiel rôles → permissions en base).

### Refresh token

- 256 bits aléatoires (`SecureRandom`), encodés en Base64 URL, renvoyés une seule fois au client.
- Stocké sous forme de **SHA-256** : la valeur a assez d'entropie pour qu'un hachage lent soit inutile.
- Rotation à chaque usage. Un jeton déjà utilisé qui revient → révocation de toute la session (famille) et entrée dans `audit_logs`. **Modifié par l'[ADR 0004](0004-periode-de-grace-du-refresh-token.md)** : période de grâce de 60 s, même appareil, successeur inutilisé.

### OTP

- 6 chiffres via `SecureRandom`, TTL 5 min dans Redis, 5 essais maximum, renvoi après 60 s.
- Stocké sous forme de **HMAC-SHA256 avec une clé secrète `OTP_PEPPER`** : un simple SHA-256 d'un code à 6 chiffres se retrouve instantanément (un million de valeurs possibles) si Redis fuit.
- Comparaison en temps constant (`MessageDigest.isEqual`).

### Mots de passe

Argon2id (`Argon2PasswordEncoder` de Spring Security, qui requiert Bouncy Castle), paramètres recommandés par Spring Security au moment de l'implémentation.

## Conséquences

- ✅ Pas de lecture en base à chaque requête : le JWT suffit pendant 15 min.
- ✅ Deux secrets à fournir par variable d'environnement (`JWT_SECRET`, `OTP_PEPPER`), documentés dans `.env.example` avec des valeurs de dev.
- ⚠️ **Révocation non immédiate de l'access token** : après une suspension, une déconnexion ou un changement de mot de passe, les sessions et refresh tokens sont révoqués tout de suite, mais un access token déjà émis reste valable **15 min au plus**. Accepté pour le MVP ; une liste de sessions révoquées dans Redis pourra être ajoutée si le besoin apparaît.
- ⚠️ Toute fuite de `JWT_SECRET` permet de forger des jetons : rotation documentée (nouvelle clé + `kid`) et secret uniquement dans l'environnement.
- 🔁 Si un autre service doit un jour vérifier les jetons (ex. `ai-service` en phase 6), passer à ES256 avec JWKS (nouvel ADR).
