# Conventions d'API — AgriConnect Togo

Ces règles s'appliquent à tous les endpoints REST du backend. En cas de conflit, [`CLAUDE.md`](../CLAUDE.md) §4.3 fait foi.

## Généralités

- Préfixe : `/api/v1`. Back-office : `/api/v1/admin/**`, réservé aux rôles internes.
- JSON en **camelCase**. Les requêtes et les réponses sont des DTO (records Java) : une entité JPA ne sort jamais d'un controller.
- Ressources au pluriel, en anglais, en kebab-case dans les URL : `/api/v1/listings`, `/api/v1/purchase-requests/{id}`.
- Identifiants : UUID (v7 généré côté serveur, ou fourni par le client mobile pour une ressource créée hors ligne).
- Méthodes : `GET` (lecture), `POST` (création ou action), `PATCH` (modification partielle), `PUT` (remplacement complet, rare), `DELETE`.
- Actions métier : sous-ressource verbale en `POST`, par exemple `POST /api/v1/listings/{id}/publish` ou `POST /api/v1/orders/{id}/cancel`.

## Types de données

| Donnée             | Format JSON                                                            | Exemple                                  |
| ------------------ | ---------------------------------------------------------------------- | ---------------------------------------- |
| Date et heure      | ISO 8601 UTC                                                           | `"2026-11-27T14:05:00Z"`                 |
| Date seule         | ISO 8601                                                               | `"2026-12-15"`                           |
| Montant            | **nombre entier** JSON en FCFA (XOF), jamais une chaîne, suffixe `Xof` | `"priceXof": 150000`                     |
| Quantité           | chaîne décimale (3 décimales max) + unité                              | `"quantity": "12.500", "unitCode": "KG"` |
| Téléphone          | E.164                                                                  | `"+22890123456"`                         |
| Point géographique | `{ "latitude": 6.1319, "longitude": 1.2228 }`                          | WGS 84                                   |
| Énumération        | MAJUSCULES                                                             | `"status": "PUBLISHED"`                  |

L'affichage côté client se fait à l'heure de Lomé (`Africa/Lome`, UTC+0) avec `@agriconnect/shared`.

## Erreurs : Problem Details (RFC 9457)

Toute erreur renvoie `Content-Type: application/problem+json` :

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "La requête contient des champs invalides.",
  "instance": "/api/v1/listings",
  "code": "VALIDATION_FAILED",
  "errors": [{ "field": "priceXof", "code": "Positive", "message": "doit être supérieur à 0" }]
}
```

- `code` : identifiant métier **stable**, toujours présent. Les clients traduisent l'erreur à partir de ce code, jamais à partir de `detail`.
- `errors` : uniquement pour la validation, avec un élément par champ.
- Aucune trace, aucun message technique interne, aucune donnée d'un autre utilisateur.
- Codes transverses (`CommonErrorCode`) :

| Code                     | Statut |
| ------------------------ | ------ |
| `VALIDATION_FAILED`      | 400    |
| `MALFORMED_REQUEST`      | 400    |
| `UNAUTHENTICATED`        | 401    |
| `ACCESS_DENIED`          | 403    |
| `NOT_FOUND`              | 404    |
| `METHOD_NOT_ALLOWED`     | 405    |
| `CONFLICT`               | 409    |
| `UNSUPPORTED_MEDIA_TYPE` | 415    |
| `TOO_MANY_REQUESTS`      | 429    |
| `INTERNAL_ERROR`         | 500    |

- Codes de module : chaque module définit un enum qui implémente `ErrorCode` (par exemple `OTP_EXPIRED` ou `LISTING_NOT_FOUND`) et lève une `BusinessException`.
- **404 ou 403** :
  - ressource que l'appelant n'a pas le droit de **voir** (ex. commande, brouillon ou conversation d'un autre utilisateur) → `404 NOT_FOUND`, exactement comme si elle n'existait pas (anti-énumération) ;
  - ressource **visible** par l'appelant (ex. annonce publiée) mais **action interdite** (ex. la modifier sans en être le propriétaire) → `403 ACCESS_DENIED`.

## Pagination, tri, filtres

Requête : `?page=0&size=20&sort=createdAt,desc`. `page` commence à 0, `size` vaut 20 par défaut et 100 au maximum.

Réponse :

```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```

Les filtres sont des paramètres nommés explicitement (`?regionCode=MARITIME&minPriceXof=1000`). Seuls les champs de tri autorisés (liste blanche) sont acceptés : un autre champ → `400 VALIDATION_FAILED`. Côté backend : `PageQuery` (reçu avec `@Valid @ParameterObject`) et `PageResponse` (module `common`).

## Idempotence

L'en-tête `Idempotency-Key` (UUID recommandé ; 1 à 100 caractères parmi lettres, chiffres, `-` et `_`) est accepté sur les `POST` sensibles déclarés par chaque module (lot 6 : `POST /api/v1/listings` ; plus tard offre, commande, message). C'est indispensable à la synchronisation hors ligne du mobile.

- Même utilisateur, même clé, **même corps** : la réponse d'origine (statut et corps) est rejouée pendant 24 h, avec l'en-tête `Idempotent-Replayed: true`, sans nouvelle création.
- Même clé, **autre corps** → `422 IDEMPOTENCY_KEY_REUSED`. Première requête encore en cours → `409 IDEMPOTENCY_REQUEST_IN_PROGRESS` (réessayer). Clé mal formée → `400 IDEMPOTENCY_KEY_INVALID`.
- Seuls les succès (2xx) sont mémorisés : après une erreur, le client peut réessayer avec la même clé.
- Redis ne contient ni la clé en clair (hachée) ni de donnée personnelle hors de la réponse elle-même.
- Le client peut aussi fournir l'UUID de la ressource créée hors ligne (`id`) : un UUID déjà utilisé → `409`.

## Concurrence

Les entités portent une `version`. Une modification concurrente renvoie `409 CONFLICT` : le client recharge la ressource puis réessaie.

## Authentification et sécurité

Principes : [ADR 0003](adr/0003-jetons-et-secrets-d-authentification.md) et [`security.md`](security.md).

- En-tête `Authorization: Bearer <access token>`. Le mobile garde ses jetons dans `expo-secure-store` ; le web et l'admin passeront par leur BFF (cookies `httpOnly`, lot 4).
- **Access token** : JWT de 15 min. **Refresh token** : chaîne opaque de 30 jours, **à usage unique** : chaque `/auth/refresh` en renvoie un nouveau, à conserver à la place de l'ancien. Présenter de nouveau un refresh token déjà utilisé révoque toute la session, sauf rejeu par le même appareil dans les 60 s tant que le successeur n'a pas servi ([ADR 0004](adr/0004-periode-de-grace-du-refresh-token.md)).
- **`deviceId`** : UUID facultatif généré par l'appareil à l'installation, envoyé à `/auth/register`, `/auth/login` et `/auth/refresh`. Sans lui, aucun rejeu n'est toléré. Une valeur qui n'est pas un UUID → `400 MALFORMED_REQUEST`. Les clients ne lancent qu'un rafraîchissement à la fois et enregistrent le nouveau refresh token avant toute autre requête.
- Toute route exige un jeton, sauf celles déclarées publiques par leur module. Un jeton invalide est refusé (`401`) même sur une route publique.
- Permissions `ressource:action` vérifiées sur chaque endpoint (`@PreAuthorize`), plus un contrôle de propriété sur chaque ressource. L'utilisateur courant vient toujours du jeton, jamais de l'URL ni du corps.
- Ne jamais faire confiance à un rôle, un identifiant d'utilisateur ou un prix envoyé par le client.
- Numéros de téléphone : E.164 togolais strict (`+228` + 8 chiffres). La normalisation d'une saisie (`90 12 34 56`) se fait côté client (`@agriconnect/shared`).

### Endpoints du module identity

| Méthode et chemin                  | Accès            | Effet                                                                                        |
| ---------------------------------- | ---------------- | -------------------------------------------------------------------------------------------- |
| `POST /api/v1/auth/otp`            | public           | Demande d'un code (`SIGNUP` ou `PASSWORD_RESET`) → `202`, que le numéro ait un compte ou non |
| `POST /api/v1/auth/register`       | public           | Numéro + OTP + mot de passe + nom + rôles libres + CGU → `201` + jetons                      |
| `POST /api/v1/auth/login`          | public           | Numéro + mot de passe → `200` + jetons (nouvelle session)                                    |
| `POST /api/v1/auth/refresh`        | public           | Refresh token → `200` + nouveaux jetons (rotation)                                           |
| `POST /api/v1/auth/password-reset` | public           | Numéro + OTP + nouveau mot de passe → `204`, toutes les sessions révoquées                   |
| `POST /api/v1/auth/logout`         | authentifié      | Révoque la session courante → `204`                                                          |
| `GET /api/v1/me`                   | `profile:read`   | Profil                                                                                       |
| `PATCH /api/v1/me`                 | `profile:update` | Nom affiché (champ absent = inchangé)                                                        |
| `PUT /api/v1/me/password`          | `profile:update` | Mot de passe actuel + nouveau → `204`, autres sessions révoquées                             |
| `GET /api/v1/me/sessions`          | `session:read`   | Sessions actives, la courante signalée                                                       |
| `DELETE /api/v1/me/sessions/{id}`  | `session:revoke` | Révoque une de ses sessions → `204` ; session d'un autre → `404`                             |

### Back-office (`/api/v1/admin/**`, jeton admin obligatoire, ADR 0005)

| Endpoint                                                             | Accès               | Rôle                                                                                                                           |
| -------------------------------------------------------------------- | ------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| `POST /api/v1/admin/auth/login`                                      | public              | Numéro + mot de passe → `{ nextStep, challengeToken, challengeExpiresAt }`                                                     |
| `POST /api/v1/admin/auth/password`                                   | public (défi)       | Remplace le mot de passe temporaire → étape suivante                                                                           |
| `POST /api/v1/admin/auth/mfa/enrollment`                             | public (défi)       | Nouveau secret TOTP : `otpauthUri` + `secret`                                                                                  |
| `POST /api/v1/admin/auth/mfa/enrollment/confirm`                     | public (défi)       | Premier code → jetons + 10 codes de secours                                                                                    |
| `POST /api/v1/admin/auth/mfa/verify`                                 | public (défi)       | Code TOTP ou code de secours → jetons                                                                                          |
| `POST /api/v1/admin/auth/refresh`                                    | public              | Rotation du refresh token d'une session admin                                                                                  |
| `POST /api/v1/admin/auth/logout`                                     | jeton admin         | Révoque la session admin → `204`                                                                                               |
| `GET /api/v1/admin/me`                                               | jeton admin         | Admin connecté, rôles, permissions                                                                                             |
| `GET /api/v1/admin/users`                                            | `user:read`         | Recherche (`q`, `role`, `status`, `verification`, pagination ; tri `createdAt`, `displayName`, `lastLoginAt`), numéros masqués |
| `GET /api/v1/admin/users/{id}`                                       | `user:read`         | Fiche (numéro complet, rôles, historique des statuts) ; compte interne → `404`                                                 |
| `POST /api/v1/admin/users/{id}/suspension` · `/reactivation`         | `user:suspend`      | Motif obligatoire (3–500 caractères)                                                                                           |
| `PUT` · `DELETE /api/v1/admin/users/{id}/roles/{role}`               | `user:manage-roles` | Rôles utilisateurs seulement ; idempotent ; dernier rôle non retirable                                                         |
| `GET` · `POST /api/v1/admin/admins`, `GET /api/v1/admin/admins/{id}` | `admin-user:manage` | Comptes internes ; création → `201` + mot de passe temporaire (une fois)                                                       |
| `POST /api/v1/admin/admins/{id}/deactivation` · `/reactivation`      | `admin-user:manage` | Motif obligatoire                                                                                                              |
| `PUT /api/v1/admin/admins/{id}/role`                                 | `admin-user:manage` | Nouveau rôle interne ; sessions révoquées                                                                                      |
| `POST /api/v1/admin/admins/{id}/mfa-reset`                           | `admin-user:manage` | Supprime secret et codes de secours ; sessions révoquées                                                                       |
| `GET /api/v1/admin/audit-logs`                                       | `audit:read`        | Filtres `actorId`, `action`, `targetType`, `targetId`, `from`, `to` (période `[from, to[`)                                     |
| `GET /api/v1/admin/dashboard/stats`                                  | `dashboard:read`    | Comptes non internes par rôle et par statut                                                                                    |

### Codes d'erreur du module identity

| Code                       | Statut | Signification pour le client                                                        |
| -------------------------- | ------ | ----------------------------------------------------------------------------------- |
| `OTP_INVALID`              | 400    | Code faux ; `remainingAttempts` indique les essais restants                         |
| `OTP_EXPIRED`              | 400    | Aucun code en cours (expiré, déjà utilisé ou jamais envoyé) : en redemander un      |
| `OTP_TOO_MANY_ATTEMPTS`    | 400    | 5 essais faux : le code est annulé, en redemander un                                |
| `OTP_RESEND_TOO_EARLY`     | 429    | Nouveau code trop tôt ; attendre `retryAfterSeconds`                                |
| `SMS_DELIVERY_FAILED`      | 503    | Le SMS n'a pas pu partir : réessayer                                                |
| `PASSWORD_TOO_WEAK`        | 400    | `reason` : `TOO_SHORT`, `TOO_LONG`, `TOO_COMMON`, `CONTAINS_PHONE_NUMBER`           |
| `ROLE_NOT_SELF_ASSIGNABLE` | 400    | Seuls `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER` se choisissent à l'inscription |
| `PHONE_ALREADY_REGISTERED` | 409    | Numéro déjà inscrit                                                                 |
| `INVALID_CREDENTIALS`      | 401    | Numéro ou mot de passe incorrect (sans préciser lequel)                             |
| `ACCOUNT_SUSPENDED`        | 403    | Compte suspendu                                                                     |
| `INVALID_REFRESH_TOKEN`    | 401    | Session terminée : se reconnecter                                                   |
| `REFRESH_TOKEN_REUSED`     | 401    | Session révoquée par sécurité : se reconnecter                                      |
| `CURRENT_PASSWORD_INVALID` | 400    | Mot de passe actuel incorrect (le client reste connecté)                            |
| `SESSION_NOT_FOUND`        | 404    | Session inconnue                                                                    |
| `USER_NOT_FOUND`           | 404    | Compte introuvable                                                                  |
| `ADMIN_CHALLENGE_INVALID`  | 401    | Connexion admin expirée ou étape incorrecte : recommencer                           |
| `MFA_CODE_INVALID`         | 401    | Code TOTP ou de secours faux ; `remainingAttempts`                                  |
| `PASSWORD_UNCHANGED`       | 400    | Nouveau mot de passe identique au mot de passe temporaire                           |
| `ACCOUNT_STATUS_CONFLICT`  | 409    | Action impossible dans le statut actuel ; `accountStatus`                           |
| `ROLE_NOT_ASSIGNABLE`      | 400    | Rôle interne côté utilisateurs, ou rôle utilisateur côté administrateurs            |
| `LAST_ROLE`                | 409    | Un compte garde au moins un rôle                                                    |
| `CANNOT_TARGET_SELF`       | 403    | Un admin n'agit pas ainsi sur son propre compte                                     |
| `LAST_SUPER_ADMIN`         | 409    | Le back-office garde au moins un `SUPER_ADMIN` actif                                |
| `PHONE_ALREADY_USED`       | 409    | Numéro déjà utilisé (création d'un compte interne)                                  |

### Référentiels (module catalog, lot 5)

| Endpoint                                                                           | Accès            | Rôle                                                                                                                                                                                                  |
| ---------------------------------------------------------------------------------- | ---------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/v1/catalog`                                                              | public           | Régions, unités actives, catégories actives et leurs produits actifs, en une réponse. `Cache-Control: public, max-age=300` et `ETag` : renvoyer `If-None-Match` → `304` sans corps si rien n'a changé |
| `GET` · `POST /api/v1/admin/catalog/categories`                                    | `catalog:manage` | Liste (actives et désactivées, avec `productCount`) ; création → `201`                                                                                                                                |
| `PUT /api/v1/admin/catalog/categories/{id}`                                        | `catalog:manage` | Libellés et ordre ; `version` obligatoire                                                                                                                                                             |
| `POST /api/v1/admin/catalog/categories/{id}/activation` · `/deactivation`          | `catalog:manage` | Idempotent ; désactiver retire aussi ses produits du catalogue public                                                                                                                                 |
| `GET` · `POST /api/v1/admin/catalog/products`                                      | `catalog:manage` | Liste (filtre `categoryId`) ; création dans une catégorie active                                                                                                                                      |
| `PUT /api/v1/admin/catalog/products/{id}` · `POST …/activation` · `…/deactivation` | `catalog:manage` | Catégorie, libellés, ordre ; activation seulement dans une catégorie active                                                                                                                           |
| `GET` · `POST /api/v1/admin/catalog/units`                                         | `catalog:manage` | Création avec `kgFactor` facultatif (chaîne décimale, 3 décimales)                                                                                                                                    |
| `PUT /api/v1/admin/catalog/units/{code}` · `POST …/activation` · `…/deactivation`  | `catalog:manage` | Libellés et ordre seulement : `kgFactor` est immuable                                                                                                                                                 |

Règles : **codes immuables** (`^[A-Z][A-Z0-9_]*$`, 48 caractères, 32 pour une unité) ; **libellés** `{ "fr": "Maïs", "ee": null, "kbp": null }` : le client affiche la langue demandée si elle est renseignée, sinon le français ([ADR 0006](adr/0006-referentiels-geographiques-et-libelles-multilingues.md)) ; **`kgFactor`** : nombre de kg pour une unité (`"50.000"`), `null` si aucune conversion n'est fiable (pas de `quantity_base`) ; on **désactive** au lieu de supprimer ; listes du back-office **non paginées** (référentiels courts). Régions en lecture seule ; pas encore de préfectures ni de localités.

### Codes d'erreur du module catalog

| Code                 | Statut | Signification pour le client                        |
| -------------------- | ------ | --------------------------------------------------- |
| `CATEGORY_NOT_FOUND` | 404    | Catégorie inconnue                                  |
| `PRODUCT_NOT_FOUND`  | 404    | Produit inconnu                                     |
| `UNIT_NOT_FOUND`     | 404    | Unité inconnue                                      |
| `CATALOG_CODE_TAKEN` | 409    | Code déjà utilisé dans ce référentiel               |
| `CATEGORY_INACTIVE`  | 409    | Produit actif demandé dans une catégorie désactivée |
| `CONFLICT`           | 409    | `version` périmée : recharger puis recommencer      |

### Photos (module storage, lot 6, [ADR 0007](adr/0007-photos-lecture-publique-et-localisation-des-annonces.md))

| Méthode et chemin                      | Permission     | Effet                                                                                                              |
| -------------------------------------- | -------------- | ------------------------------------------------------------------------------------------------------------------ |
| `POST /api/v1/media/uploads`           | `media:upload` | `{ contentType, sizeBytes }` → `201 { mediaId, uploadUrl, method: "PUT", headers, expiresAt }` (URL valable 5 min) |
| `POST /api/v1/media/{id}/confirmation` | `media:upload` | Vérifie le type réel, réencode (affichage 1280 px, miniature 320 px, JPEG sans EXIF) → photo `READY` ; rejouable   |
| `GET /api/v1/media/{id}`               | `media:upload` | Une de mes photos, avec des URL de lecture signées renouvelées (15 min)                                            |

Parcours client : demander l'URL, envoyer le fichier par `PUT` sur `uploadUrl` **avec exactement les en-têtes renvoyés** (`Content-Type`, `Content-Length` : ils sont signés), puis confirmer. Types acceptés : `image/jpeg`, `image/png`, 8 Mo au plus. La photo d'un autre utilisateur répond `404`.

| Code                     | Statut | Signification pour le client                                           |
| ------------------------ | ------ | ---------------------------------------------------------------------- |
| `MEDIA_NOT_FOUND`        | 404    | Photo inconnue ou d'un autre utilisateur                               |
| `MEDIA_TYPE_NOT_ALLOWED` | 400    | Type déclaré ou réel autre que JPEG/PNG (le fichier envoyé est effacé) |
| `MEDIA_TOO_LARGE`        | 400    | Plus de 8 Mo                                                           |
| `MEDIA_INVALID_IMAGE`    | 400    | Image illisible, tronquée ou de dimensions démesurées                  |
| `MEDIA_NOT_UPLOADED`     | 409    | Confirmation avant l'envoi (ou URL expirée) : renvoyer le fichier      |
| `MEDIA_NOT_READY`        | 409    | Photo pas encore confirmée                                             |

### Annonces (module marketplace, lot 6)

| Méthode et chemin                   | Accès                      | Effet                                                                                |
| ----------------------------------- | -------------------------- | ------------------------------------------------------------------------------------ |
| `POST /api/v1/listings`             | `listing:create`           | `{ id?, listing: {…} }` → `201`, statut `PUBLISHED` ; `Idempotency-Key` accepté      |
| `GET /api/v1/listings`              | public (limité par IP)     | Recherche paginée des annonces publiées (filtres ci-dessous)                         |
| `GET /api/v1/listings/{id}`         | public (limité par IP)     | Annonce publiée ; le vendeur voit aussi ses annonces en pause, clôturées ou expirées |
| `PUT /api/v1/listings/{id}`         | `listing:update` + vendeur | `{ listing: {…}, version }` ; prolonge aussi une annonce expirée                     |
| `POST /api/v1/listings/{id}/pause`  | `listing:update` + vendeur | `PUBLISHED` → `PAUSED`                                                               |
| `POST /api/v1/listings/{id}/resume` | `listing:update` + vendeur | `PAUSED` ou `EXPIRED` (prolongée) → `PUBLISHED`                                      |
| `POST /api/v1/listings/{id}/close`  | `listing:update` + vendeur | → `CLOSED` (définitif)                                                               |
| `DELETE /api/v1/listings/{id}`      | `listing:update` + vendeur | Suppression logique → `204`                                                          |
| `GET /api/v1/me/listings?status=`   | `listing:update`           | Mes annonces (tri `createdAt`, `updatedAt`, `priceXof`)                              |

Contenu (`listing`) : `productCode`, `unitCode`, `regionCode` (codes du catalogue actifs), `quantity` (chaîne, 3 décimales au plus, > 0), `priceXof` (prix **demandé** par unité, entier), `negotiable`, `availableFrom`, `availableUntil?` (absente : expiration après 60 jours ; un an au plus), `description?` (1000), `locality?` (100, texte libre), `location?` `{ latitude, longitude }`, `photoIds` (1 à 5 photos `READY` du vendeur, jamais attachées à une autre annonce).

Réponse : codes du produit et de sa catégorie, `quantity` et `quantityBaseKg` (chaînes à 3 décimales ; `quantityBaseKg` absente si l'unité n'a pas de conversion fiable), vendeur `{ id, displayName, verified }` (**jamais le téléphone**), photos avec URL signées (15 min), `status`, `publishedAt`, `expiresAt`, `version`, `mine`. `location` (point exact) n'est renvoyé **qu'au vendeur** ; `distanceKm` (arrondie au km) seulement si la position de l'acheteur est fournie.

Recherche : `q` (2 à 100 caractères ; produit, catégorie, description, lieu ; sans accents, tolère une faute de frappe), `categoryCode`, `productCode`, `regionCode`, `minPriceXof`, `maxPriceXof`, `minQuantityKg`, `availableBy` (date), `latitude` + `longitude` (ensemble), `radiusKm` (1 à 500, position requise), tri `publishedAt` (défaut, décroissant), `priceXof` ou `distance` (position requise ; annonces sans point en dernier).

Visibilité : annonce supprimée, en pause, clôturée, expirée (sauf pour le vendeur) ou d'un compte suspendu → `404`. Annonce publiée d'un autre → lisible, mais toute modification → `403 LISTING_NOT_OWNED`.

| Code                           | Statut | Signification pour le client                                         |
| ------------------------------ | ------ | -------------------------------------------------------------------- |
| `LISTING_NOT_FOUND`            | 404    | Annonce inexistante ou non visible                                   |
| `LISTING_NOT_OWNED`            | 403    | Annonce d'un autre vendeur                                           |
| `LISTING_ALREADY_EXISTS`       | 409    | `id` fourni par le client déjà utilisé                               |
| `LISTING_STATUS_CONFLICT`      | 409    | Changement de statut impossible (ex. reprendre une annonce clôturée) |
| `LISTING_EXPIRED`              | 409    | Reprise d'une annonce expirée : la prolonger d'abord (`PUT`)         |
| `LISTING_PRODUCT_INVALID`      | 400    | Produit inconnu, désactivé ou de catégorie désactivée                |
| `LISTING_UNIT_INVALID`         | 400    | Unité inconnue ou désactivée                                         |
| `LISTING_REGION_INVALID`       | 400    | Région inconnue                                                      |
| `LISTING_AVAILABILITY_INVALID` | 400    | Fin passée ou avant le début, horizon de plus d'un an                |
| `LISTING_PHOTOS_INVALID`       | 400    | Photo en double                                                      |
| `LISTING_PHOTO_IN_USE`         | 409    | Photo déjà attachée à une autre annonce                              |
| `CONFLICT`                     | 409    | `version` périmée : recharger puis recommencer                       |

### Demandes d'achat (module marketplace, lot 7, [ADR 0009](adr/0009-demandes-d-achat.md))

| Méthode et chemin                                   | Accès                                                        | Effet                                                                                                                                        |
| --------------------------------------------------- | ------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/purchase-requests`                    | `purchase-request:create`                                    | `{ id?, request: {…} }` → `201` ; `listingId` : demande ciblée (`PENDING`), sinon besoin (`OPEN`) ; `Idempotency-Key` accepté ; 30 par heure |
| `GET /api/v1/purchase-requests`                     | `purchase-request:respond`                                   | Besoins ouverts actifs (filtres `categoryCode`, `productCode`, `regionCode`), plus récents d'abord                                           |
| `GET /api/v1/purchase-requests/{id}`                | acheteur, vendeur ciblé, ou producteur pour un besoin ouvert | Demande ; `viewerRole` : `BUYER`, `SELLER` ou `PRODUCER`                                                                                     |
| `POST /api/v1/purchase-requests/{id}/accept`        | `purchase-request:respond` + vendeur ciblé                   | `PENDING` → `ACCEPTED` (aucun autre effet : offre et commande au lot 8)                                                                      |
| `POST /api/v1/purchase-requests/{id}/decline`       | `purchase-request:respond` + vendeur ciblé                   | `PENDING` → `DECLINED`                                                                                                                       |
| `POST /api/v1/purchase-requests/{id}/cancel`        | `purchase-request:create` + acheteur                         | `PENDING` → `CANCELLED`, ou `OPEN` → `CLOSED`                                                                                                |
| `GET /api/v1/me/purchase-requests?status=`          | `purchase-request:create`                                    | Mes demandes et besoins (tri `createdAt`, `updatedAt`)                                                                                       |
| `GET /api/v1/me/purchase-requests/received?status=` | `purchase-request:respond`                                   | Demandes ciblées reçues                                                                                                                      |

Contenu (`request`) : `listingId?`, `productCode` (besoin ; ignoré pour une demande ciblée), `quantity` (chaîne, 3 décimales au plus), `unitCode`, `proposedPriceXof?` (prix **proposé** par unité, entier), `neededBy?` (aujourd'hui à un an ; absente : 30 jours), `regionCode` (obligatoire pour un besoin), `message?` (500). Réponse : acheteur et vendeur `{ id, displayName, verified }` (**jamais le téléphone**), `quantity`, `quantityBaseKg`, `status`, `expiresAt`, `version`, `viewerRole`.

Visibilité : demande d'un tiers, besoin clos, expiré ou d'un compte suspendu → `404`. Annonce indisponible (en pause, clôturée, expirée) → `404 LISTING_NOT_FOUND`.

| Code                               | Statut | Signification pour le client                                        |
| ---------------------------------- | ------ | ------------------------------------------------------------------- |
| `PURCHASE_REQUEST_NOT_FOUND`       | 404    | Demande inexistante ou non visible                                  |
| `PURCHASE_REQUEST_NOT_ALLOWED`     | 403    | Action réservée à l'autre partie (ex. l'acheteur qui veut accepter) |
| `PURCHASE_REQUEST_ALREADY_EXISTS`  | 409    | `id` fourni par le client déjà utilisé                              |
| `PURCHASE_REQUEST_STATUS_CONFLICT` | 409    | Statut changé entre-temps (déjà acceptée, expirée…)                 |
| `PURCHASE_REQUEST_ALREADY_PENDING` | 409    | Une demande est déjà en attente sur cette annonce                   |
| `PURCHASE_REQUEST_OWN_LISTING`     | 422    | Demande sur sa propre annonce                                       |
| `PURCHASE_REQUEST_INVALID`         | 400    | Produit, unité, région ou date souhaitée invalide                   |

### Négociations et commandes (module trade, lot 8a, [ADR 0010](adr/0010-negociation-et-commandes.md))

| Méthode et chemin                                        | Accès                                                           | Effet                                                                                                                                                                                                                                   |
| -------------------------------------------------------- | --------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/negotiations`                              | `negotiation:write`                                             | `{ id?, purchaseRequestId, listingId?, offer }` → `201`. Demande ciblée **acceptée** (acheteur ou vendeur ; `listingId` facultatif) ou besoin ouvert (producteur, `listingId` = son annonce du même produit). `Idempotency-Key` accepté |
| `GET /api/v1/negotiations/{id}`                          | `negotiation:write` + partie                                    | Négociation et toutes ses offres ; `yourTurn`, `viewerRole`, `orderId` si conclue                                                                                                                                                       |
| `POST /api/v1/negotiations/{id}/offers`                  | `negotiation:write` + partie dont c'est le tour                 | `{ offer, version }` → `201` ; contre-offre ; `Idempotency-Key` accepté                                                                                                                                                                 |
| `POST /api/v1/negotiations/{id}/break`                   | `negotiation:write` + partie                                    | `{ version }` ; `OPEN` → `BROKEN`                                                                                                                                                                                                       |
| `POST /api/v1/negotiations/{id}/accept`                  | `negotiation:write` + `order:write` + partie dont c'est le tour | `{ offerId, version }` → `201` avec la **commande** ; réserve la quantité sur l'annonce (clôturée si épuisée)                                                                                                                           |
| `GET /api/v1/me/negotiations?status=&purchaseRequestId=` | `negotiation:write`                                             | Mes négociations (tri `updatedAt`, `createdAt`), dernière offre seulement                                                                                                                                                               |
| `GET /api/v1/orders/{id}`                                | `order:write` + partie                                          | Commande et historique                                                                                                                                                                                                                  |
| `POST /api/v1/orders/{id}/deliver`                       | `order:write` + vendeur                                         | `{ version }` ; `CONFIRMED` → `DELIVERED`                                                                                                                                                                                               |
| `POST /api/v1/orders/{id}/receive`                       | `order:write` + acheteur                                        | `DELIVERED` → `RECEIVED` (→ `COMPLETED` si le paiement est confirmé)                                                                                                                                                                    |
| `POST /api/v1/orders/{id}/declare-payment`               | `order:write` + acheteur                                        | Paiement hors plateforme déclaré : `NONE` → `DECLARED`                                                                                                                                                                                  |
| `POST /api/v1/orders/{id}/confirm-payment`               | `order:write` + vendeur                                         | `DECLARED` → `CONFIRMED` (→ `COMPLETED` si la commande est reçue)                                                                                                                                                                       |
| `POST /api/v1/orders/{id}/cancel`                        | `order:write` + partie                                          | `{ reason, version }` ; seulement `CONFIRMED` et paiement non confirmé ; rend la quantité à l'annonce (republiée si elle était épuisée)                                                                                                 |
| `GET /api/v1/me/orders?side=BUYER\|SELLER&status=`       | `order:write`                                                   | Mes commandes d'un côté (défaut `BUYER`), sans historique                                                                                                                                                                               |

Offre (`offer`) : `quantity` (chaîne, 3 décimales, unité de l'annonce), `unitPriceXof` (prix **proposé** par unité, entier ≥ 1), `deliveryDate?` (aujourd'hui à un an), `note?` (300). Réponse d'une offre : `author` (`BUYER` ou `SELLER`), `quantityBaseKg`, `totalXof` (arrondi au franc). Commande : `unitPriceXof` et `totalXof` sont le prix **obtenu**. Parties `{ id, displayName, verified }`, **jamais le téléphone**. Toute action d'écriture porte la `version` lue (sinon `409 CONFLICT`). 60 offres par heure et par utilisateur (ouverture et contre-offres).

Visibilité : négociation ou commande d'un tiers → `404`. Demande non visible → `404 PURCHASE_REQUEST_NOT_FOUND` ; annonce supprimée → `404 LISTING_NOT_FOUND` ; annonce en pause, clôturée ou expirée → `409 LISTING_UNAVAILABLE`.

| Code                          | Statut | Signification pour le client                                                                            |
| ----------------------------- | ------ | ------------------------------------------------------------------------------------------------------- |
| `NEGOTIATION_NOT_FOUND`       | 404    | Négociation inexistante ou non visible                                                                  |
| `NEGOTIATION_ALREADY_EXISTS`  | 409    | Déjà une négociation pour cette demande et cette annonce, ou `id` fourni déjà utilisé                   |
| `NEGOTIATION_SOURCE_INVALID`  | 409    | Demande non acceptée, besoin fermé ou échu, annonce d'un autre ou d'un autre produit, son propre besoin |
| `NEGOTIATION_STATUS_CONFLICT` | 409    | Négociation déjà conclue, rompue ou expirée                                                             |
| `NEGOTIATION_NOT_YOUR_TURN`   | 409    | Deux offres de suite, ou acceptation de sa propre offre                                                 |
| `NEGOTIATION_OFFER_OUTDATED`  | 409    | L'offre acceptée n'est plus la dernière                                                                 |
| `OFFER_INVALID`               | 400    | Date de livraison hors limites                                                                          |
| `LISTING_UNAVAILABLE`         | 409    | Annonce en pause, clôturée ou expirée                                                                   |
| `STOCK_INSUFFICIENT`          | 409    | Quantité restante de l'annonce insuffisante (rien n'est conclu, la négociation reste ouverte)           |
| `ORDER_NOT_FOUND`             | 404    | Commande inexistante ou non visible                                                                     |
| `ORDER_NOT_ALLOWED`           | 403    | Action réservée à l'autre partie (ex. l'acheteur qui déclare la livraison)                              |
| `ORDER_STATUS_CONFLICT`       | 409    | Étape impossible dans l'état actuel (annulation après livraison…)                                       |

### Messagerie (module messaging, lot 9a, [ADR 0011](adr/0011-messagerie-et-notifications.md))

| Méthode et chemin                                 | Accès                         | Effet                                                                                                                                                                      |
| ------------------------------------------------- | ----------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/conversations`                      | `message:write` + partie      | `{ purchaseRequestId, sellerId? }` → `201` (créée) ou `200` (existante). `sellerId` obligatoire pour l'acheteur d'un besoin ouvert (producteur qui a fait une proposition) |
| `GET /api/v1/conversations/{id}`                  | `message:write` + participant | Conversation : parties, `productCode`, dernier message, `unreadCount`, `otherLastReadAt` (accusé de lecture de l'autre partie)                                             |
| `GET /api/v1/conversations/{id}/messages`         | `message:write` + participant | Messages paginés, les plus récents d'abord ; `author` (`BUYER` ou `SELLER`), `mine`, `deleted` (sans `body`)                                                               |
| `POST /api/v1/conversations/{id}/messages`        | `message:write` + participant | `{ body }` (1 à 1 000 caractères) → `201` ; `Idempotency-Key` accepté ; 30 messages par minute                                                                             |
| `POST /api/v1/conversations/{id}/read`            | `message:write` + participant | `204` ; lu jusqu'au dernier message                                                                                                                                        |
| `DELETE /api/v1/messages/{id}`                    | `message:write` + auteur      | Suppression logique ; l'autre participant → `403 MESSAGE_NOT_ALLOWED`                                                                                                      |
| `GET /api/v1/me/conversations?purchaseRequestId=` | `message:write`               | Mes conversations, les plus récemment actives d'abord                                                                                                                      |

Conversation ou message d'un tiers → `404`. Parties `{ id, displayName, verified }`, **jamais le téléphone**.

| Code                          | Statut | Signification pour le client                                                                     |
| ----------------------------- | ------ | ------------------------------------------------------------------------------------------------ |
| `CONVERSATION_NOT_FOUND`      | 404    | Conversation inexistante ou non visible                                                          |
| `CONVERSATION_SOURCE_INVALID` | 409    | Pas partie de la demande, producteur sans proposition sur ce besoin, `sellerId` absent ou erroné |
| `MESSAGE_NOT_FOUND`           | 404    | Message inexistant ou non visible                                                                |
| `MESSAGE_NOT_ALLOWED`         | 403    | Suppression du message de l'autre partie                                                         |

### Notifications in-app (module notification, lot 9a)

| Méthode et chemin                           | Accès          | Effet                                                       |
| ------------------------------------------- | -------------- | ----------------------------------------------------------- |
| `GET /api/v1/me/notifications?unreadOnly=`  | `profile:read` | Mes notifications (les plus récemment mises à jour d'abord) |
| `GET /api/v1/me/notifications/unread-count` | `profile:read` | `{ count }` (pastille)                                      |
| `POST /api/v1/me/notifications/{id}/read`   | destinataire   | Notification lue ; celle d'un autre → `404 NOT_FOUND`       |
| `POST /api/v1/me/notifications/read-all`    | `profile:read` | `{ count }` notifications marquées lues                     |

Notification : `type`, `subjectType` (`PURCHASE_REQUEST`, `NEGOTIATION`, `ORDER`, `CONVERSATION` ; lot 10a : `ACCOUNT`, `LISTING`, `DISPUTE`) et `subjectId` (écran à ouvrir), `productCode`, `actorName`, `occurrences`, `read`. **Aucun texte** : le client le compose selon `type` ; le contenu des messages n'y figure jamais. Créées de façon asynchrone après l'action (quelques centaines de millisecondes).

### Confiance (module moderation, lot 10a, [ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md))

| Méthode et chemin                                               | Accès                            | Effet                                                                                                                                  |
| --------------------------------------------------------------- | -------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/v1/me/verification`                                   | `verification:request`           | Statut du compte, `consentVersion` (texte à afficher), dernière demande (`requestStatus`, `rejectionReason`). Jamais les pièces        |
| `POST /api/v1/me/verification/documents`                        | `verification:request`           | `{ contentType, sizeBytes }` → `201` URL d'envoi `PUT` de 5 min dans le **bucket privé** ; 10 par jour                                 |
| `POST /api/v1/me/verification`                                  | `verification:request`           | `{ frontDocumentId, backDocumentId?, consent: true }` → `201` ; pièces réencodées sans métadonnées, compte `PENDING` ; 3 par jour      |
| `POST /api/v1/reports`                                          | `report:create`                  | `{ targetType, targetId, reason, comment? }` → `201` ; contenu visible de l'appelant seulement (sinon `404` du contenu) ; 10 par heure |
| `POST /api/v1/orders/{orderId}/rating`                          | `rating:write` + partie          | `{ stars (1-5), comment? (≤ 300) }` → `201` ; commande `COMPLETED`, dans les 14 jours, une fois                                        |
| `GET /api/v1/orders/{orderId}/ratings`                          | `rating:write` + partie          | `{ canRate, rateUntil, mine, theirs }` ; `theirs` seulement une fois publiée (les deux ont évalué, ou 14 jours écoulés)                |
| `GET /api/v1/users/{userId}/ratings`                            | **public**                       | `{ count, average (au dixième), page }` : évaluations publiées reçues, nom de l'évaluateur                                             |
| `POST /api/v1/orders/{orderId}/disputes`                        | `dispute:write` + partie         | `{ description (10-1000) }` → `201` ; commande non annulée, jusqu'à 30 jours après sa fin ; un litige ouvert à la fois                 |
| `GET /api/v1/me/disputes`, `GET /api/v1/disputes/{id}`          | `dispute:write` + partie         | Litiges ouverts par moi ou contre moi (`mine`), conclusion du support                                                                  |
| `GET /api/v1/admin/verifications?status=`                       | `verification:review`            | File (en attente : les plus anciennes d'abord)                                                                                         |
| `GET /api/v1/admin/verifications/{id}`                          | `verification:review`            | Fiche et URL des pièces (5 min, **consultation journalisée**) ; `null` après la purge                                                  |
| `POST /api/v1/admin/verifications/{id}/approval` · `/rejection` | `verification:review`            | Décision (refus : `{ reason }` 3-300, montré à l'utilisateur) ; compte `VERIFIED` ou `REJECTED`, notifié, audité                       |
| `GET /api/v1/admin/reports?status=&targetType=`                 | `report:review`                  | File des signalements                                                                                                                  |
| `GET /api/v1/admin/reports/{id}`                                | `report:review`                  | Fiche : contenu signalé ; message signalé et ses **5 précédents** (consultation journalisée) ; `openReportsOnTarget`                   |
| `POST /api/v1/admin/reports/{id}/dismissal`                     | `report:review`                  | `{ note? }` : sans suite                                                                                                               |
| `POST /api/v1/admin/reports/{id}/listing-removal`               | `report:review`                  | `{ reason }` : annonce `REMOVED` (définitif), vendeur notifié, motif dans `removalReason` (vendeur seulement)                          |
| `POST /api/v1/admin/reports/{id}/message-hiding`                | `report:review`                  | `{ reason }` : message masqué (`hidden: true`, sans `body`, pour les participants)                                                     |
| `POST /api/v1/admin/reports/{id}/user-suspension`               | `report:review` + `user:suspend` | `{ reason }` : compte suspendu, sessions révoquées                                                                                     |
| `GET /api/v1/admin/disputes?status=`, `GET …/{id}`              | `dispute:manage`                 | File ; fiche avec la commande (montant, statut, date de fin)                                                                           |
| `POST /api/v1/admin/disputes/{id}/resolution` · `/rejection`    | `dispute:manage`                 | `{ conclusion }` : clos `RESOLVED` ou `REJECTED`, deux parties notifiées, audité                                                       |

Une mesure (retrait, masquage, suspension) clôt **tous** les signalements ouverts du même contenu. La personne signalée ne connaît jamais l'auteur du signalement.

| Code                            | Statut | Signification pour le client                              |
| ------------------------------- | ------ | --------------------------------------------------------- |
| `VERIFICATION_CONSENT_REQUIRED` | 400    | Consentement non donné                                    |
| `VERIFICATION_ALREADY_PENDING`  | 409    | Une demande est déjà en cours                             |
| `VERIFICATION_ALREADY_VERIFIED` | 409    | Compte déjà vérifié                                       |
| `VERIFICATION_NOT_FOUND`        | 404    | (back-office) Demande inexistante                         |
| `VERIFICATION_ALREADY_DECIDED`  | 409    | (back-office) Demande déjà traitée                        |
| `REPORT_ALREADY_EXISTS`         | 409    | Déjà signalé par l'appelant, en cours de traitement       |
| `REPORT_TARGET_INVALID`         | 422    | Son propre contenu ou son propre compte                   |
| `REPORT_NOT_FOUND`              | 404    | (back-office) Signalement inexistant                      |
| `REPORT_ALREADY_RESOLVED`       | 409    | (back-office) Signalement déjà traité                     |
| `REPORT_ACTION_INVALID`         | 409    | (back-office) Action sans rapport avec le type de contenu |
| `RATING_NOT_ALLOWED`            | 409    | Commande pas terminée ou délai de 14 jours dépassé        |
| `RATING_ALREADY_EXISTS`         | 409    | Commande déjà évaluée par l'appelant                      |
| `DISPUTE_NOT_ALLOWED`           | 409    | Commande annulée ou terminée depuis plus de 30 jours      |
| `DISPUTE_ALREADY_OPEN`          | 409    | Un litige est déjà ouvert sur cette commande              |
| `DISPUTE_NOT_FOUND`             | 404    | Litige inexistant ou non visible                          |
| `DISPUTE_ALREADY_CLOSED`        | 409    | (back-office) Litige déjà clos                            |

Annonces : nouveau statut `REMOVED` et champ `removalReason` ; messages : champ `hidden`.

### Limitation de débit

Dépassement → `429 TOO_MANY_REQUESTS` avec la propriété `retryAfterSeconds` et l'en-tête standard `Retry-After` (secondes). Valeurs : [`security.md`](security.md#limites-de-débit-de-lauthentification-lot-2).

## Contrat OpenAPI et client TypeScript

- springdoc génère le contrat. Swagger UI n'est disponible qu'en profil `dev` : http://localhost:8080/swagger-ui.html.
- `make gen-api` exporte `packages/api-client/openapi.json`, puis génère `packages/api-client/src/schema.d.ts`.
- Ne jamais écrire à la main un type qui duplique l'API. Régénérer après chaque changement d'API et committer les deux fichiers : la CI vérifie qu'ils sont à jour.

## Santé

`GET /actuator/health` est public et renvoie `{"status":"UP"}`. C'est le seul endpoint Actuator exposé.
