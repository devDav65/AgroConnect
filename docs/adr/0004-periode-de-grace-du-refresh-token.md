# ADR 0004 — Période de grâce du refresh token sur réseau instable

- **Statut** : accepté
- **Date** : 2026-12-03
- **Modifie** : [ADR 0003](0003-jetons-et-secrets-d-authentification.md), section « Refresh token »
- **Contexte du lot** : phase 2, préalable au lot 3

## Contexte

L'ADR 0003 applique la règle stricte de CLAUDE.md §5 : un refresh token déjà échangé qui revient entraîne la révocation de toute la session. Sur un réseau 2G/3G instable, la réponse d'un `/auth/refresh` peut se perdre. L'application, qui n'a jamais reçu le nouveau jeton, renvoie alors l'ancien, et l'utilisateur est déconnecté sans raison. Pour un producteur en zone rurale, se reconnecter coûte cher (mot de passe oublié, réinitialisation par SMS).

Il faut tolérer ce cas sans affaiblir la détection du vol, et sans jamais avoir deux refresh tokens valides en même temps dans une même famille (session).

## Options

1. **Règle stricte (statu quo)** : simple et sûre, mais elle déconnecte les utilisateurs sur réseau instable.
2. **Tolérance sans condition** pendant N secondes (l'ancien jeton reste échangeable) : simple, mais elle laisse coexister deux jetons valides, et un voleur rapide n'est jamais détecté.
3. **Tolérance conditionnelle** : courte période, même appareil, successeur pas encore utilisé. Le successeur est alors révoqué et une nouvelle paire est émise. Une seule paire reste valide.

## Décision

Option 3.

- **Identifiant d'appareil** : le client envoie un `deviceId` facultatif (UUID généré à l'installation et conservé dans le stockage sécurisé) à l'inscription, à la connexion et à chaque rafraîchissement. Le serveur vérifie qu'il s'agit d'un UUID et l'enregistre sur la session (`user_sessions.device_id`).
- **Chaînage** : à chaque rotation, l'ancien jeton est marqué utilisé (`used_at`) et pointe vers son successeur (`replaced_by_id`).
- **Période de grâce : 60 s** après chaque rotation (`app.auth.refresh-grace-period`), comptées depuis `used_at` du jeton présenté.
- **Rejeu toléré** : un jeton déjà utilisé est accepté si les quatre conditions suivantes sont remplies :
  - il revient pendant la période de grâce ;
  - le `deviceId` de la requête est égal à celui de la session (et les deux sont renseignés) ;
  - son successeur n'a pas encore servi ;
  - ce successeur n'est ni révoqué ni expiré.

  Le serveur révoque alors le successeur (`revoked_at`), émet une nouvelle paire et chaîne l'ancien jeton vers le nouveau. L'événement est écrit dans les logs (identifiant de session seulement) et dans `audit_logs` (`REFRESH_TOKEN_GRACE_REPLAYED`, avec le délai en millisecondes, sans jeton ni donnée sensible). Cette trace sert aussi à mesurer la fréquence du cas pendant le pilote.

- **Réutilisation détectée** : dans tous les autres cas, toute la famille (session) est révoquée et un événement d'audit `REFRESH_TOKEN_REUSED` est créé, comme dans l'ADR 0003. Ces cas sont :
  - le successeur a déjà servi ;
  - la période de grâce est dépassée ;
  - l'appareil est différent ;
  - le `deviceId` est absent ;
  - le jeton présenté a été révoqué par le mécanisme de grâce.
- **Sans `deviceId`**, la règle stricte de l'ADR 0003 s'applique.

## Limite acceptée

Le `deviceId` est **déclaré par le client** : ce n'est pas une preuve de possession. Un voleur qui a l'ancien jeton **et** le `deviceId` peut obtenir une paire s'il agit dans les 60 s et avant l'appareil légitime. Le vol est alors détecté après coup : quand l'appareil légitime présente son jeton (le successeur, révoqué par le rejeu du voleur), c'est traité comme une réutilisation, et toute la famille est révoquée, y compris la paire du voleur.

## Conséquences pour le lot 4 (clients)

- L'application mobile **envoie toujours** son `deviceId` (connexion, inscription, rafraîchissement).
- Le client ne lance qu'**un seul rafraîchissement à la fois** (mutex) : les requêtes qui reçoivent un 401 attendent le résultat du rafraîchissement en cours.
- Le client **enregistre le nouveau refresh token** (stockage sécurisé) **avant** toute autre requête.

## Conséquences

- ✅ Une réponse perdue pendant un rafraîchissement ne déconnecte plus l'utilisateur.
- ✅ Jamais deux refresh tokens valides dans une famille ; tout autre cas reste une réutilisation.
- ⚠️ Fenêtre de 60 s documentée ci-dessus ; à réévaluer avec les métriques du pilote (phase 4).
- Migration `V5__refresh_token_grace.sql` : `user_sessions.device_id`, `refresh_tokens.replaced_by_id`, `refresh_tokens.revoked_at`.
