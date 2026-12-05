# Sécurité — AgriConnect Togo

Références : **OWASP ASVS niveau 2** et **OWASP API Security Top 10 (2023)**. Ce document détaille [`CLAUDE.md`](../CLAUDE.md) §5, qui fait foi en cas de conflit. Chaque exigence indique le lot qui la met en œuvre et son état.

Légende : ✅ en place · ⏳ prévu (lot indiqué)

## 1. Authentification

| Exigence            | Détail                                                                                                                                                                                                  | Lot | État |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --- | ---- |
| Mots de passe       | Argon2id (ou bcrypt coût ≥ 12). Longueur minimale raisonnable, sans règles de composition absurdes. Vérification contre une liste de mots de passe courants                                             | 2   | ✅   |
| OTP                 | 6 chiffres via `SecureRandom`, stocké **haché** dans Redis (TTL 5 min), 5 tentatives au maximum puis blocage, renvoi après 60 s, limites par numéro et par IP, comparaison en temps constant            | 2   | ✅   |
| OTP en dev          | Fournisseur `console` : l'OTP est écrit dans les logs. **Interdit en `prod`** (vérifié au démarrage)                                                                                                    | 2   | ✅   |
| Access token        | JWT court (15 min), signé, avec émetteur et audience vérifiés                                                                                                                                           | 2   | ✅   |
| Refresh token       | Opaque et haché en base. Rotation à chaque usage ; la **réutilisation** d'un jeton révoque toute la famille, sauf rejeu par le même appareil pendant 60 s (ADR 0004)                                    | 2   | ✅   |
| Sessions            | Une par appareil, listables et révocables. Déconnexion = révocation                                                                                                                                     | 2   | ✅   |
| Back-office         | Authentification séparée, **MFA TOTP obligatoire** (enrôlement au premier login, codes de secours), sessions courtes, aucune auto-inscription ([ADR 0005](adr/0005-authentification-du-back-office.md)) | 3   | ✅   |
| Premier super-admin | Créé au démarrage depuis des variables d'environnement, de façon idempotente                                                                                                                            | 2   | ✅   |

### Application web utilisateurs (lot 4)

- BFF `apps/web` : cookies `__Host-ac_at` (access token), `__Host-ac_rt` (refresh token) et `__Host-ac_device` (`deviceId` du navigateur, UUID, 1 an), tous httpOnly, Secure, SameSite=Strict, Path=/. Aucun jeton lisible en JavaScript.
- Effacement des cookies `__Host-` avec les mêmes attributs (`clearedSessionCookies()`), sinon le navigateur ignore la suppression.
- Le `deviceId` du navigateur est envoyé à `register`, `login` et `refresh` : la période de grâce de l'ADR 0004 s'applique aussi au web.
- Rafraîchissement par `src/proxy.ts`, dédupliqué par refresh token (même limite d'un seul processus Node que l'admin) ; session révoquée → `/login?expired=1` avec message.
- Réponses des handlers : `{ ok, data } | { ok: false, problem: { code, … } }`, sans `detail` ni message brut du backend.

## 2. Autorisation

- RBAC : rôles → permissions `ressource:action`, vérifiées côté serveur sur chaque endpoint (`@PreAuthorize`). Matrice ci-dessous. ✅
- **Contrôle de propriété** sur chaque ressource (anti-IDOR/BOLA, API1:2023). Testé pour chaque endpoint : accès refusé à un autre utilisateur et à un rôle non autorisé. ✅ lots 2–3, à poursuivre à chaque lot.
- **Séparation des audiences** (ADR 0005) : un jeton utilisateur (`agriconnect-api`) ne porte que les permissions des rôles utilisateurs ; un jeton admin (`agriconnect-admin`) ne porte que celles des rôles internes, plus l'autorité `ADMIN_API` exigée sur `/api/v1/admin/**`. ✅
- Pas d'affectation en masse (API3:2023) : les DTO d'entrée ne contiennent que les champs modifiables par l'appelant.
- Ne jamais faire confiance à un rôle, un identifiant d'utilisateur ou un prix envoyé par le client.
- Refus par défaut : toute route non déclarée exige une authentification. ✅ (lot 1, `SecurityConfig`)

### Jetons et mots de passe : détails de mise en œuvre (lot 2)

- Access token JWT HS256 (15 min) : `iss`, `aud`, `exp`, `iat` et la signature vérifiés à chaque requête ; en-tête `kid` ; claims `sub` (utilisateur), `sid` (session), `roles`. Droits = `ROLE_<rôle>` + permissions du référentiel (`PermissionResolver`, chargé au démarrage).
- Refresh token opaque (256 bits, Base64 URL), stocké en SHA-256, valable 30 jours, renouvelé à chaque usage. Un jeton déjà échangé qui revient révoque toute la session (`TOKEN_REUSE`) et est consigné (`REFRESH_TOKEN_REUSED`).
- **Période de grâce** ([ADR 0004](adr/0004-periode-de-grace-du-refresh-token.md)) : si la réponse d'un rafraîchissement se perd, l'ancien jeton est accepté une nouvelle fois dans les **60 s** suivant sa rotation, à condition que le `deviceId` envoyé soit celui de la session et que le successeur n'ait pas encore servi. Le successeur est alors révoqué, une nouvelle paire est émise (une seule paire valide par famille), et l'événement est consigné (`REFRESH_TOKEN_GRACE_REPLAYED`, délai seulement). Tout autre cas reste une réutilisation. Limite acceptée : le `deviceId` est déclaré par le client ; un vol rejoué à temps n'est détecté qu'au retour de l'appareil légitime.
- Argon2id (`Argon2PasswordEncoder`, m = 16 Mio, t = 2, p = 1) ; ré-hachage transparent à la connexion si les paramètres changent. Politique : 8 à 128 caractères, refus des 2 087 mots de passe courants de SecLists (MIT) et des mots de passe contenant le numéro.
- Connexion : numéro inconnu et mot de passe faux → même erreur `INVALID_CREDENTIALS`, au même coût (empreinte factice). Compte interne ou supprimé → `INVALID_CREDENTIALS` ; compte suspendu → `ACCOUNT_SUSPENDED` (seulement si le mot de passe est correct). Tout est consigné (`LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `LOGIN_REFUSED`).
- Sessions : `GET /api/v1/me/sessions` (appareils actifs, session courante signalée), `DELETE /api/v1/me/sessions/{id}` (session d'un autre utilisateur → `404 SESSION_NOT_FOUND`). Changement de mot de passe → autres sessions révoquées ; mot de passe oublié (OTP) → toutes les sessions révoquées. Actions consignées (`PASSWORD_CHANGED`, `PASSWORD_RESET`, `SESSION_REVOKED`).
- `/api/v1/me/**` : l'utilisateur vient toujours du jeton, jamais de l'URL ni du corps (pas d'IDOR possible). Testé : sans jeton → 401, rôle sans la permission → 403.
- Endpoints publics déclarés par leur module (`PublicEndpoint`) ; un jeton invalide est refusé même sur un endpoint public. 401 avec `WWW-Authenticate: Bearer`.

### Limites de débit de l'authentification (lot 2)

Source : `AuthRateLimits`. Vérifiées avant tout calcul coûteux (Argon2) et avant de consommer un OTP.

| Action                     | Par numéro / utilisateur             | Par IP       |
| -------------------------- | ------------------------------------ | ------------ |
| Demande d'OTP              | 5 / heure (+ 60 s entre deux codes)  | 30 / 10 min  |
| Connexion                  | 10 / 15 min                          | 100 / 10 min |
| Inscription                | — (essais de code limités par l'OTP) | 30 / 10 min  |
| Rafraîchissement           | —                                    | 300 / 10 min |
| Mot de passe oublié        | 10 / 15 min                          | 30 / 10 min  |
| Changement de mot de passe | 10 / 15 min par utilisateur          | —            |

Contenus (lot 6) : `MediaService`, `ListingService`, `ListingReadLimits`.

| Action                                 | Par utilisateur | Par IP      |
| -------------------------------------- | --------------- | ----------- |
| Demande d'URL d'envoi de photo         | 60 / heure      | —           |
| Création d'annonce                     | 30 / heure      | —           |
| Recherche et fiche d'annonce (anonyme) | —               | 300 / 5 min |

Limites par IP larges à cause du CGNAT des opérateurs mobiles. Contrepartie assumée de la limite par numéro : un tiers peut bloquer la connexion d'un numéro pendant 15 min au plus. Si Redis est indisponible, les requêtes concernées échouent (refus par défaut). Valeurs à ajuster avec les métriques du pilote.

### Premier super-admin (lot 2)

`SuperAdminBootstrap` (au démarrage) lit `BOOTSTRAP_ADMIN_PHONE` et `BOOTSTRAP_ADMIN_PASSWORD` :

- numéro vide → rien ; numéro déjà super-admin → rien (mot de passe jamais écrasé) ;
- numéro d'un compte non super-admin → **le démarrage échoue** (jamais d'élévation silencieuse) ;
- numéro mal formé, mot de passe absent ou refusé par la politique → le démarrage échoue ;
- sinon création (rôle `SUPER_ADMIN`, Argon2id), consignée (`SUPER_ADMIN_BOOTSTRAPPED`). Le mot de passe n'est jamais journalisé.

Après le premier démarrage, retirer `BOOTSTRAP_ADMIN_PASSWORD` de l'environnement. Le compte ne peut pas utiliser la connexion utilisateur ; il se connecte par le back-office et enrôle sa MFA TOTP à la première connexion. Idempotence par numéro : changer `BOOTSTRAP_ADMIN_PHONE` crée un autre super-admin (action volontaire de l'exploitant).

### OTP : détails de mise en œuvre (lot 2)

- `OtpService` (module `identity`) : HMAC-SHA256 du code lié au numéro et à l'usage (`SIGNUP`, `PASSWORD_RESET`), clé `OTP_PEPPER` ; clés Redis `otp:<usage>:<sha256 du numéro>`. Stockage et décompte des essais par scripts Lua (atomiques) ; usage unique garanti par la suppression de la clé.
- Limites : délai de renvoi 60 s par numéro et par usage ; 5 demandes par heure et par numéro ; 30 demandes par 10 min et par IP (large à cause du CGNAT des opérateurs mobiles, à ajuster au pilote).
- Anti-énumération : réponse identique que le numéro ait un compte ou non. Inscription d'un numéro déjà inscrit → SMS « vous avez déjà un compte » sans code ; réinitialisation pour un numéro inconnu, suspendu ou interne → aucun SMS.
- Fournisseur SMS : port `SmsSender` (module `notification`). `console` en dev, **refusé au démarrage en `prod`** ; aucun fournisseur réel (TODO(verify)), donc la prod ne démarre pas tant qu'il n'est pas choisi.

### Matrice rôles × permissions

Source : migrations V4, V7, V10, V11, V12, V14, V15, V16, V18, V19 et V20 (table `role_permissions`), vérifiées par `RolePermissionRepositoryIntegrationTest` et `BackOfficePersistenceIntegrationTest`. Les permissions des lots suivants s'ajoutent par de nouvelles migrations.

| Permission                 | PRODUCER | BUYER | SUPPLIER | TRANSPORTER | COOPERATIVE_MANAGER | EXPERT | FINANCIAL_PARTNER | Rôles internes |
| -------------------------- | :------: | :---: | :------: | :---------: | :-----------------: | :----: | :---------------: | :------------: |
| `profile:read`             |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `profile:update`           |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `session:read`             |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `session:revoke`           |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `media:upload`             |    ✅    |   —   |    —     |      —      |          —          |   —    |         —         |       —        |
| `listing:create`           |    ✅    |   —   |    —     |      —      |          —          |   —    |         —         |       —        |
| `listing:update`           |    ✅    |   —   |    —     |      —      |          —          |   —    |         —         |       —        |
| `purchase-request:create`  |    —     |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |
| `purchase-request:respond` |    ✅    |   —   |    —     |      —      |          —          |   —    |         —         |       —        |
| `negotiation:write`        |    ✅    |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |
| `order:write`              |    ✅    |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |
| `message:write`            |    ✅    |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |
| `verification:request`     |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `report:create`            |    ✅    |  ✅   |    ✅    |     ✅      |         ✅          |   ✅   |        ✅         |       —        |
| `rating:write`             |    ✅    |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |
| `dispute:write`            |    ✅    |  ✅   |    —     |      —      |          —          |   —    |         —         |       —        |

Ces permissions portent uniquement sur **ses propres** profil, sessions, photos, annonces, demandes, négociations, commandes, conversations et notifications (contrôle de propriété en plus : ressource invisible → `404`, ressource visible mais action réservée à l'autre partie → `403`). Négociations et commandes (lot 8a) : seules les deux parties les voient ; le prix et la quantité d'une commande viennent toujours de l'offre enregistrée côté serveur, jamais du client ; le stock est réservé sous verrou de ligne. Publication réservée aux producteurs pour l'instant ([ADR 0007](adr/0007-photos-lecture-publique-et-localisation-des-annonces.md)). La recherche et la fiche d'une annonce publiée sont **publiques**, limitées par IP, sans téléphone ni point GPS exact.

Rôles choisis à l'inscription : `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER`. `COOPERATIVE_MANAGER`, `EXPERT` et `FINANCIAL_PARTNER` sont attribués par un admin après vérification. Les comptes à rôle interne (`SUPER_ADMIN`, `ADMIN`, `MODERATOR`, `SUPPORT`) ne se connectent que par le back-office, avec MFA.

### Permissions du back-office (V7, V10, V18 à V20 ; jetons admin uniquement)

| Permission            | SUPER_ADMIN | ADMIN | MODERATOR | SUPPORT |
| --------------------- | :---------: | :---: | :-------: | :-----: |
| `dashboard:read`      |     ✅      |  ✅   |    ✅     |   ✅    |
| `user:read`           |     ✅      |  ✅   |    ✅     |   ✅    |
| `user:suspend`        |     ✅      |  ✅   |    ✅     |         |
| `user:manage-roles`   |     ✅      |  ✅   |           |         |
| `audit:read`          |     ✅      |  ✅   |           |         |
| `admin-user:manage`   |     ✅      |       |           |         |
| `catalog:manage`      |     ✅      |  ✅   |           |         |
| `verification:review` |     ✅      |  ✅   |    ✅     |         |
| `report:review`       |     ✅      |  ✅   |    ✅     |         |
| `dispute:manage`      |     ✅      |  ✅   |           |   ✅    |

Règles : la gestion des utilisateurs exclut les comptes internes (`404`) ; un admin n'agit jamais sur son propre compte (`CANNOT_TARGET_SELF`) ; le back-office garde toujours un `SUPER_ADMIN` actif (`LAST_SUPER_ADMIN`, lignes verrouillées par `FOR UPDATE`) ; numéros masqués dans les listes, complets sur la fiche. Chaque endpoint est testé pour les 4 rôles internes, un jeton utilisateur et l'absence de jeton.

Référentiels (lot 5) : `GET /api/v1/catalog` est **public** (données non personnelles, aucun identifiant d'utilisateur) ; un jeton présent mais invalide reste refusé (`401`). Toute modification exige `catalog:manage` et est auditée avec l'état avant et après.

### Connexion au back-office (ADR 0005)

- Mot de passe, puis défi Redis (empreinte SHA-256, 5 min, usage unique, 5 codes faux) ; remplacement du mot de passe temporaire ; MFA TOTP (RFC 6238, `java-otp`, ±1 pas, anti-rejeu par `last_used_step`).
- Secret TOTP chiffré AES-256-GCM (`MFA_ENCRYPTION_KEY`, identifiant du compte en données associées) ; 10 codes de secours Argon2id à usage unique.
- Jeton admin : audience `agriconnect-admin`, 10 min ; session admin : 8 h au plus, 30 min d'inactivité au plus ; refresh avec rotation, règle stricte (pas de `deviceId`).
- BFF `apps/admin` : cookies `__Host-` httpOnly/Secure/SameSite=Strict, aucun jeton lisible en JavaScript ; rafraîchissement par `src/proxy.ts`, dédupliqué par refresh token (un seul processus Node : voir Problèmes connus de `progress.md`).
- **Dernier super-admin sans MFA** (téléphone et codes de secours perdus) : aucun autre compte ne peut réinitialiser sa MFA. Procédure d'exploitation, en base, tracée à la main : `DELETE FROM admin_backup_codes WHERE user_id = '<id>'; DELETE FROM admin_mfa WHERE user_id = '<id>';` puis nouvel enrôlement à la connexion suivante.

## 3. Entrées et données

| Exigence                                                                                                                                                                                                                                                                                                | État                                                   |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------ |
| Validation systématique : Bean Validation côté serveur, zod côté client                                                                                                                                                                                                                                 | ✅ socle (`GlobalExceptionHandler`, `packages/shared`) |
| Requêtes paramétrées uniquement (JPA/Criteria), jamais de concaténation SQL                                                                                                                                                                                                                             | règle de code                                          |
| Argent en entier FCFA (`BIGINT`), jamais de `float`/`double`                                                                                                                                                                                                                                            | règle de code                                          |
| Erreurs en Problem Details sans détail interne (pas de trace ni de message d'exception)                                                                                                                                                                                                                 | ✅ lot 1                                               |
| Verrouillage optimiste (`version`) → `409 CONFLICT`                                                                                                                                                                                                                                                     | ✅ socle (`BaseEntity`)                                |
| Demandes d'achat (lot 7) : visibles des seules parties (tiers → `404`), action de l'autre partie → `403` ; besoins ouverts lisibles des seuls producteurs ; aucun téléphone dans les réponses ; prix proposé jamais confondu avec le prix demandé ; écritures web par le BFF (Origin, cookies httpOnly) | ✅ lot 7                                               |

## 4. Fichiers

Upload par URL pré-signée. Type MIME réel (détection du contenu) et taille vérifiés côté serveur. Noms de fichiers générés, bucket privé, lecture par URL signée de courte durée. Les documents de vérification d'identité vont dans un **bucket séparé** à accès restreint et audité, avec une durée de conservation définie. Côté mobile, les métadonnées EXIF (dont le GPS) sont supprimées avant l'envoi. Lots 6 et 10. ⏳

Lot 6 (photos des annonces, [ADR 0007](adr/0007-photos-lecture-publique-et-localisation-des-annonces.md)) ✅ :

- URL d'envoi pré-signée de 5 min, signée **avec le type et la taille déclarés** (un autre type ou une autre taille est refusé par le stockage) ; clé d'objet dérivée de l'UUID.
- À la confirmation : type réel par les octets de signature (JPEG, PNG), 8 Mo au plus, dimensions lues **avant** décodage (12 000 px par côté et 50 Mpx au plus, contre les bombes de décompression), orientation EXIF appliquée, puis **réencodage** en JPEG sans aucune métadonnée (affichage 1280 px, miniature 320 px). L'EXIF et le GPS disparaissent donc quel que soit le client ; l'original est supprimé. Fichier refusé : effacé.
- Bucket privé ; lecture par URL signée de 15 min. Envois non confirmés purgés après 24 h.
- `S3_PUBLIC_ENDPOINT` / `S3_BIND` : exposer le stockage de dev au Wi-Fi pour un téléphone (dev uniquement ; sans signature, tout accès reste refusé).
- Mobile (lot 6b) : la photo est réduite et **réencodée sur le téléphone** avant l'envoi (`expo-image-manipulator`, JPEG 0,7), ce qui retire l'EXIF et le GPS ; le serveur réencode de toute façon.
- Web (lot 6b) : la CSP autorise en `img-src` la seule origine du stockage (`S3_PUBLIC_ENDPOINT`, sinon `S3_ENDPOINT`), validée (`http`/`https`, origine seule).
- Documents de vérification d'identité : lot 10a, ci-dessous. ✅

Lot 10a (pièces d'identité, [ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md)) ✅ :

- **Bucket séparé** `S3_PRIVATE_BUCKET` (obligatoire, distinct de `S3_BUCKET`, refus au démarrage sinon), table `private_documents` distincte de `media` : une pièce ne peut jamais être jointe à une annonce ni lue par `/api/v1/media` (`404`).
- Même contrôle que les photos (URL d'envoi signée avec type et taille, type réel, réencodage JPEG **sans métadonnées**, original supprimé) ; 10 envois par jour et par utilisateur.
- Lecture uniquement par l'équipe (`verification:review`), par URL signée de **5 minutes**, et **chaque consultation est journalisée** (`VERIFICATION_DOCUMENTS_VIEWED`). L'utilisateur ne relit jamais ses pièces.
- **Consentement explicite** obligatoire (`consent: true`), enregistré avec la version du texte (`consent_version`, `consented_at`). TODO(verify) : texte définitif et liste des pièces acceptées.
- **Purge 30 jours après la décision** (objets supprimés, décision conservée), journalisée ; envois abandonnés purgés après 24 h.
- Lot 10b (back-office) ✅ : l'URL signée demande `Cache-Control: no-store` (`response-cache-control`), la fiche est rendue sans cache et affiche la pièce par un `<img>` direct (`referrerPolicy="no-referrer"`, sans `next/image`, qui en garderait une copie) ; après 5 minutes, l'image est retirée de la page et seul un rechargement (nouvelle consultation journalisée) l'affiche de nouveau. La CSP de l'admin autorise en `img-src` la seule origine du stockage (`S3_PUBLIC_ENDPOINT`, sinon `S3_ENDPOINT`, validée comme pour le web).
- En dev et en tests, le backend crée le bucket privé s'il manque (`app.storage.create-private-bucket`) ; en prod, il est provisionné à part, avec un accès restreint.

Lot 1 : le bucket de dev est privé, et l'accès anonyme comme les clés invalides sont refusés (403). ✅

## 5. Protection de l'API

| Mesure                | Détail                                                                                                                                                                                                                                                                                                                                                                                                                                                         | État                           |
| --------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------ |
| Rate limiting         | Bucket4j + Redis (API4:2023) : `RateLimiter` (clés Redis hachées, `429` + `Retry-After`). Authentification : voir le tableau ci-dessous. Création de contenu : annonces (lot 6), demandes d'achat (30 par heure et par utilisateur, lot 7), offres de négociation (60 par heure et par utilisateur, lot 8a) ; messages (30 par minute et par utilisateur, lot 9a) ; signalements (10 par heure), pièces d'identité (10 envois et 3 demandes par jour), lot 10a | ✅ auth (lot 2) · ✅ lots 6–9a |
| CORS                  | Restreint aux origines de `CORS_ALLOWED_ORIGINS` ; origine inconnue → 403                                                                                                                                                                                                                                                                                                                                                                                      | ✅ lot 1                       |
| En-têtes              | `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, HSTS (1 an, sous-domaines, en HTTPS), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`                                                                                                                                                                                                                                                        | ✅ lot 1                       |
| En-têtes web          | `apps/admin` : CSP avec nonce par requête (`script-src 'nonce-…' 'strict-dynamic'`, `style-src 'unsafe-inline'` pour les attributs `style` des composants), HSTS, nosniff, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, Permissions-Policy. `apps/web` : même politique (nonce par requête, `src/proxy.ts`), HSTS                                                                                                                                  | ✅ admin · ✅ web lot 4        |
| Actuator              | Seul `/actuator/health` est public, sans détails hors dev                                                                                                                                                                                                                                                                                                                                                                                                      | ✅ lot 1                       |
| Documentation OpenAPI | Swagger UI et `/v3/api-docs` uniquement en profil `dev`                                                                                                                                                                                                                                                                                                                                                                                                        | ✅ lot 1                       |
| CSRF                  | API sans état (jeton Bearer, pas de cookie de session) : CSRF désactivé sur le backend. Les BFF Next.js utilisent des cookies `SameSite=Strict` ; admin : server actions (contrôle d'origine de Next.js) ; web : route handlers qui **refusent** toute requête non-GET sans en-tête `Origin` ou d'une origine absente de `WEB_ALLOWED_ORIGINS` (403 `ORIGIN_REJECTED`)                                                                                         | ✅ admin · ✅ web lot 4        |

## 6. Audit et journalisation

- `audit_logs` (module `common`) : connexions et échecs, changements de rôles, suspensions, vérifications, modération et toute action admin. On y consigne qui, quoi, quand, l'IP et l'état avant/après (JSONB). Table et `AuditLogger` ✅ (lot 2) ; actions du back-office journalisées et consultables (`AuditLogReader`, `GET /api/v1/admin/audit-logs`) ✅ (lot 3).
- Lot 10a ✅ : dépôt et décisions de vérification, consultation des pièces, purge, consultation des messages signalés (message et 5 précédents), classement des signalements, retrait d'annonce, masquage de message, suspension sur signalement, clôture des litiges (avec la conclusion depuis le lot 10b).
- Lot 10b ✅ : `ModerationAccessIntegrationTest` vérifie chaque endpoint de modération pour chaque rôle interne (`403` sans la permission), un jeton utilisateur (`403`) et l'absence de jeton (`401`) ; les tests de refus, de retrait et de clôture contrôlent l'acteur, l'IP, l'avant/après et le motif de l'entrée d'audit. Le back-office n'affiche une page et une action qu'avec la permission correspondante ; le backend reste seul juge.
- Les logs ne contiennent jamais d'OTP, de mot de passe ni de jeton, ni de numéro de téléphone complet en clair en production (masquage, par ex. `+228 90 •• •• 56`).
- En production, logs structurés (ECS) sur la sortie standard. ✅ configuration lot 1

## 7. Secrets

- Uniquement par variables d'environnement. `.env.example` est versionné (valeurs de dev non sensibles) ; `.env` est ignoré par Git. ✅
- Aucun secret dans le code ni dans l'historique : **gitleaks** en CI sur tout l'historique. ✅
- `.gitleaks.toml` exclut seulement `.agents/` : les skills tierces contiennent des exemples volontairement vulnérables, sans vrais secrets.
- Le profil `prod` n'a aucune valeur par défaut pour les secrets.
- Push (ADR 0013) : compte de service Firebase lu depuis le fichier `FIREBASE_CREDENTIALS`, jamais dans le dépôt ; `google-services.json` ignoré par Git, fourni au build par `GOOGLE_SERVICES_JSON`. `PUSH_PROVIDER=console` refusé en `prod`. ✅ lot 9c

## 8. Chaîne d'approvisionnement

- Versions figées (`pnpm-lock.yaml`, `save-exact`, versions Maven explicites) et vérifiées avant ajout.
- pnpm bloque les scripts d'installation par défaut. Seuls ceux listés dans `allowBuilds` (`pnpm-workspace.yaml`) s'exécutent.
- Actions GitHub épinglées par SHA de commit.
- CI : Trivy (mode fs : vulnérabilités, secrets, mauvaises configurations, HIGH/CRITICAL), `pnpm audit --audit-level high`. ✅
- Scan OWASP ZAP baseline sur la préproduction : lot 11. ⏳

## 9. Données personnelles

Collecte minimale. Consentement explicite et traçable (table `consents`) pour tout partage, par exemple avec un partenaire financier. Export (`GET /api/v1/me/export`) et suppression du compte possibles. Les données transmises aux partenaires sont uniquement agrégées et anonymisées. Lot 2 et suivants. ⏳

## 10. Mobile

- Jetons et `deviceId` dans `expo-secure-store` (`AFTER_FIRST_UNLOCK_THIS_DEVICE_ONLY`), jamais dans AsyncStorage (non installé). ✅ lot 4
- Un seul rafraîchissement à la fois (`src/auth/token-manager.ts`) : les 401 simultanés attendent la même promesse ; la nouvelle paire est enregistrée avant toute requête rejouée. Refresh refusé → jetons effacés et retour à la connexion avec un message ; échec réseau → jetons conservés (période de grâce de l'ADR 0004). ✅ lot 4
- Données des parcours (mot de passe, code) en mémoire uniquement, effacées à la fin ou à l'abandon. ✅ lot 4
- Position (lot 6b) : permission demandée seulement au toucher (« Près de moi », « Ajouter ma position ») ; la position d'une recherche n'est ni persistée ni envoyée avec plus de 3 décimales. Le point exact d'une annonce n'est visible que du vendeur. ✅
- Brouillons (lot 6b) : SQLite et dossier `documents` de l'application (bac à sable), rattachés au compte ; un autre compte connecté sur le même téléphone ne les voit pas. Aucune donnée sensible (pas de jeton ni de mot de passe). ✅
- Aucune action engageante n'est confirmée localement : une annonce en file reste « en attente d'envoi » jusqu'à la réponse du serveur. ✅
- Aucun secret embarqué dans l'application : seules des variables `EXPO_PUBLIC_*` non sensibles.
- Push (lot 9c, ADR 0013) : autorisation demandée seulement depuis « Compte », après explication ; texte générique sur l'écran verrouillé (jamais le contenu d'un message, un prix ni un numéro) ; jeton FCM jamais renvoyé par l'API ni écrit en entier dans les logs ; appareil retiré à la déconnexion, et push envoyés uniquement aux sessions actives ; données d'un push vérifiées (sujet connu, UUID) avant d'ouvrir un écran. ✅
- HTTP en clair autorisé **uniquement** en développement (Expo Go, réseau local). Les builds de test et de production utilisent HTTPS (lot 11).

## 11. Revue

La revue ASVS niveau 2 complète (exigence, état, preuve, action) sera produite au lot 11 dans `docs/security-review.md`.
