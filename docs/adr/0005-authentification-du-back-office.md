# ADR 0005 — Authentification du back-office (MFA TOTP, sessions courtes, BFF)

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 2, lot 3 (back-office)

## Contexte

CLAUDE.md §5 impose pour le back-office :

- une authentification séparée ;
- une **MFA TOTP obligatoire** pour tout compte admin ;
- des sessions courtes ;
- aucune auto-inscription ;
- côté web, un BFF Next.js avec les jetons en cookies `httpOnly`, `Secure`, `SameSite=Strict`.

Depuis le lot 2, les comptes internes (`SUPER_ADMIN`, `ADMIN`, `MODERATOR`, `SUPPORT`) sont refusés par `/api/v1/auth/login`. Il n'existe donc encore aucun moyen de se connecter au back-office.

Contraintes :

- il n'y a pas d'e-mail (téléphone seul, lot 2) et pas encore de fournisseur SMS réel ;
- développement en solo ;
- aucune cryptographie écrite à la main.

## Décision

### Parcours de connexion

`POST /api/v1/admin/auth/login {phone, password}` renvoie `{challengeToken, nextStep}`, où `nextStep` vaut `CHANGE_PASSWORD`, `ENROLL_MFA` ou `VERIFY_MFA`. Aucun jeton de session n'est émis avant la MFA.

- **Défi (challenge)** :
  - valeur opaque de 256 bits, stockée **hachée** (SHA-256) dans Redis avec un TTL de 5 min ;
  - liée à l'utilisateur et à une étape ;
  - à usage unique : chaque étape franchie le remplace par un nouveau défi ;
  - au plus 5 codes faux par défi, après quoi il est supprimé.
- **Étapes** :
  1. `POST …/password` : uniquement si le mot de passe est **temporaire** (`must_change_password`). Nouveau mot de passe selon la politique du lot 2.
  2. `POST …/mfa/enrollment` renvoie `{otpauthUri, secret}`. Le secret en attente est gardé dans le défi, chiffré.
  3. `POST …/mfa/enrollment/confirm {code}` renvoie `{backupCodes, tokens}`.
  4. `POST …/mfa/verify {code | backupCode}` renvoie les jetons.
- `POST …/refresh` et `POST …/logout` complètent le parcours.
- **Erreurs** : mêmes réponses qu'au lot 2 pour un numéro inconnu, un mauvais mot de passe ou un compte non interne (`INVALID_CREDENTIALS`, sans énumération).
- **Limites de débit** : par IP et par numéro sur la connexion, par IP sur les étapes.

### TOTP

- RFC 6238 : HMAC-SHA1, 6 chiffres, pas de 30 s, tolérance de ±1 pas. C'est le format compris par toutes les applications d'authentification.
- **Bibliothèque `com.eatthepath:java-otp` 1.0.0** : MIT, aucune dépendance d'exécution, publiée sur Maven Central en août 2026. Elle calcule les codes ; la comparaison se fait en temps constant (`MessageDigest.isEqual`).
- **Anti-rejeu** : le dernier pas accepté est mémorisé (`admin_mfa.last_used_step`), et un code d'un pas antérieur ou égal est refusé.
- **Secret** :
  - 160 bits aléatoires (`SecureRandom`) ;
  - chiffré en base en **AES-256-GCM** (JDK, nonce aléatoire de 96 bits par chiffrement, identifiant de l'utilisateur en données associées) ;
  - la clé `MFA_ENCRYPTION_KEY` (Base64, 32 octets) vient de l'environnement ; le démarrage échoue si elle manque.
  - Un hachage ne convient pas : le serveur doit relire le secret pour calculer les codes.
- **Encodage Base32** du secret pour l'URI `otpauth://` : quelques lignes, testées sur les vecteurs de la RFC 4648. Il n'y a pas de dépendance supplémentaire pour si peu.
- **Codes de secours** :
  - 10 codes de 10 caractères (alphabet sans caractères ambigus) ;
  - affichés une seule fois, hachés en **Argon2id**, à usage unique ;
  - un code utilisé est consigné (`ADMIN_BACKUP_CODE_USED`).

### Jetons et sessions admin

- **Access token** : JWT HS256 (même clé que l'ADR 0003, rien de plus à gérer), mais avec une **audience distincte** `agriconnect-admin` et une durée de **10 min**.
- **Autorisation** :
  - le décodeur accepte les deux audiences ;
  - le convertisseur n'accorde les permissions des rôles internes qu'aux jetons d'audience admin, et celles des rôles utilisateurs qu'aux jetons d'audience utilisateur ;
  - `/api/v1/admin/**` (hors `/admin/auth/**`) exige l'autorité `ADMIN_API`, réservée aux jetons admin.
- **Session admin** (`user_sessions.session_type = 'ADMIN'`) :
  - durée **absolue de 8 h** (`absolute_expires_at`) ;
  - **30 min d'inactivité** au plus (contrôlée au rafraîchissement par `last_used_at`) ;
  - refresh token avec rotation et détection de réutilisation (ADR 0003). Le BFF n'envoie pas de `deviceId` : la règle stricte s'applique (ADR 0004).
- Une session utilisateur ne peut pas être rafraîchie en session admin, ni l'inverse.
- **Fin de session** : la suspension ou la désactivation d'un admin, la réinitialisation de sa MFA et le changement de son mot de passe révoquent ses sessions.

### Création des administrateurs

- **Aucune auto-inscription.** Le premier super-admin est créé au démarrage (lot 2) et enrôle sa MFA à sa première connexion.
- Un `SUPER_ADMIN` crée les autres comptes. Le serveur génère un **mot de passe temporaire** (16 caractères aléatoires) :
  - il n'est renvoyé qu'une fois, puis transmis hors plateforme ;
  - il doit être changé à la première connexion, avant l'enrôlement MFA.

### BFF (`apps/admin`)

- Les route handlers Next.js appellent le backend côté serveur. Les jetons restent dans des cookies `__Host-` en `httpOnly`, `Secure`, `SameSite=Strict`, `Path=/` ; le défi de connexion est lui aussi en cookie `httpOnly`, valable 5 min.
- **Aucun jeton n'est accessible au JavaScript du navigateur.**
- `proxy.ts` redirige vers `/login` sans session et rafraîchit les jetons avant expiration, une seule fois par requête.
- Lectures : server components. Écritures : server actions (contrôle d'origine de Next.js, plus `SameSite=Strict`).
- CSP stricte avec nonce pour les scripts (`style-src 'unsafe-inline'` : les composants posent des attributs `style`, qu'un nonce ne couvre pas). Le QR code est rendu en SVG côté serveur.
- **`cacheComponents` désactivé dans `apps/admin`** (ajout du 2026-12-03) : la documentation de Next.js 16 indique qu'une CSP à nonce exige un rendu dynamique de chaque page et qu'elle est incompatible avec la coque statique pré-rendue. Le back-office est entièrement authentifié et a peu d'utilisateurs : la sécurité prime. `apps/web` n'est pas concerné.

## Options écartées

- **Implémentation TOTP maison** : inutile, une bibliothèque maintenue et sans dépendance existe.
- **Secret TOTP haché** : impossible, le serveur doit le relire pour calculer les codes.
- **Seconde clé JWT pour l'admin** : l'audience distincte suffit à séparer les jetons, sans secret de plus à gérer.
- **Envoi des identifiants par SMS** : pas de fournisseur réel ; le mot de passe temporaire suffit pour le MVP.

## Conséquences

- ✅ MFA obligatoire, jetons admin inutilisables sur l'API utilisateur (et inversement), sessions de 8 h au plus.
- ✅ Un seul secret de plus : `MFA_ENCRYPTION_KEY` (valeur de dev `dev-only-…` dans `.env.example`, tolérée par gitleaks).
- ⚠️ Perte de l'application d'authentification et des codes de secours : un `SUPER_ADMIN` réinitialise la MFA. Pour le **dernier** super-admin, il faut une intervention en base (procédure dans `security.md`).
- ⚠️ La rotation de `MFA_ENCRYPTION_KEY` exige de rechiffrer les secrets (`kid` prévu dans le format chiffré) ; elle sera outillée si le besoin apparaît.
- ⚠️ Comme pour l'ADR 0003, un access token admin reste valable 10 min au plus après une révocation.
