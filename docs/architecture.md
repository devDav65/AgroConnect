# Architecture — AgriConnect Togo

> Référence fonctionnelle : [`synthese-projet.md`](synthese-projet.md). Contexte technique permanent : [`../CLAUDE.md`](../CLAUDE.md).

## Principe

**Un seul backend, une seule base de données, trois interfaces.** Le backend est un monolithe modulaire Spring Boot ([ADR 0001](adr/0001-monolithe-modulaire.md)) ; le code JS/TS vit dans un monorepo pnpm + Turborepo ([ADR 0002](adr/0002-monorepo-pnpm-turborepo.md)).

## Composants

```mermaid
flowchart LR
    subgraph Clients
        M["📱 apps/mobile<br/>Expo / React Native<br/>(producteurs, terrain)"]
        W["🖥️ apps/web<br/>Next.js<br/>(acheteurs, coopératives…)"]
        A["🛡️ apps/admin<br/>Next.js<br/>(équipes AgriConnect)"]
    end

    subgraph BFF["Serveurs Next.js (BFF)"]
        WS["web : route handlers<br/>cookies httpOnly"]
        AS["admin : proxy + server actions<br/>cookies httpOnly + MFA"]
    end

    subgraph Backend["backend — Spring Boot (monolithe modulaire)"]
        API["API REST /api/v1<br/>Problem Details, OpenAPI"]
        MOD["Modules : identity, organization, storage,<br/>catalog, marketplace, trade, messaging,<br/>notification, moderation, admin<br/>+ common (partagé)"]
    end

    subgraph Infra["Infrastructure"]
        PG[("PostgreSQL + PostGIS")]
        R[("Redis<br/>OTP, rate limiting, cache")]
        S3[("Stockage S3<br/>SeaweedFS en dev")]
        SMTP["SMTP<br/>Mailpit en dev"]
    end

    EXT["Prestataires externes<br/>(SMS, push, paiement — phases 3 à 5)<br/>derrière des ports"]

    M -- "HTTPS + JWT<br/>(expo-secure-store)" --> API
    W --> WS -- "HTTPS + JWT" --> API
    A --> AS -- "HTTPS + JWT" --> API
    API --> MOD
    MOD --> PG
    MOD --> R
    MOD --> S3
    MOD --> SMTP
    MOD -.-> EXT
    M -. "upload/lecture par<br/>URL pré-signée" .-> S3
```

| Composant        | Dossier                    | Rôle                                                                                                                                                                                                                                                                                            |
| ---------------- | -------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Backend          | `backend/`                 | Java 25, Spring Boot 4.2, API REST `/api/v1`, seul détenteur des règles métier et de l'accès aux données                                                                                                                                                                                        |
| Web utilisateurs | `apps/web/`                | Next.js 16 (App Router). Les route handlers servent de BFF et gardent les jetons en cookies `httpOnly`                                                                                                                                                                                          |
| Back-office      | `apps/admin/`              | Next.js 16, application séparée sur son propre sous-domaine, jamais liée depuis `apps/web`. BFF : `src/proxy.ts` (CSP à nonce, rafraîchissement des jetons) et server actions ; jetons en cookies `__Host-` httpOnly (ADR 0005). `cacheComponents` désactivé (incompatible avec la CSP à nonce) |
| Mobile           | `apps/mobile/`             | Expo SDK 58, Expo Router. Cible Android modeste, mode hors ligne (outbox) à partir du lot 6                                                                                                                                                                                                     |
| Partagé          | `packages/shared/`         | Formatage FCFA, +228, dates Africa/Lome, schémas zod, langues                                                                                                                                                                                                                                   |
| Client API       | `packages/api-client/`     | Types générés depuis l'OpenAPI (`openapi-typescript`) + `openapi-fetch`                                                                                                                                                                                                                         |
| Infra de dev     | `infra/docker-compose.yml` | PostGIS, Redis, SeaweedFS (S3), Mailpit                                                                                                                                                                                                                                                         |

## Flux principaux

### Requête d'une application

```mermaid
sequenceDiagram
    participant U as Utilisateur
    participant N as Next.js (BFF)
    participant B as Backend
    participant DB as PostgreSQL
    U->>N: Requête (cookie httpOnly)
    N->>B: /api/v1/... + Authorization: Bearer <access token>
    B->>B: Spring Security (JWT, @PreAuthorize, contrôle de propriété)
    B->>DB: Requête paramétrée (JPA)
    DB-->>B: Données
    B-->>N: JSON (DTO) ou Problem Details
    N-->>U: Page / JSON
```

Le mobile appelle directement le backend : les jetons sont stockés dans `expo-secure-store`.

### Authentification (lot 2)

```mermaid
sequenceDiagram
    participant C as Client (mobile)
    participant B as Backend (identity)
    participant R as Redis
    participant S as SmsSender
    participant DB as PostgreSQL
    C->>B: POST /auth/otp {phone, SIGNUP}
    B->>R: délai 60 s, limites, HMAC du code (TTL 5 min)
    B->>S: SMS avec le code (console en dev)
    B-->>C: 202
    C->>B: POST /auth/register {phone, otp, password, roles…}
    B->>R: vérifie et consomme le code
    B->>DB: users, user_credentials (Argon2id), consents, user_sessions, refresh_tokens (SHA-256)
    B-->>C: 201 {accessToken (JWT 15 min), refreshToken (opaque, 30 j)}
    C->>B: requêtes + Authorization: Bearer
    C->>B: POST /auth/refresh {refreshToken}
    B->>DB: jeton consommé, nouveau jeton (rotation) ; réutilisation → session révoquée
    B-->>C: 200 {nouveaux jetons}
```

### Jetons côté clients (lot 4)

**Mobile** (`apps/mobile/src/auth/token-manager.ts`) :

```mermaid
sequenceDiagram
    participant S1 as Requête A
    participant S2 as Requête B
    participant TM as token-manager
    participant SS as expo-secure-store
    participant B as Backend
    S1->>B: Bearer (ancien jeton) → 401
    S2->>B: Bearer (ancien jeton) → 401
    S1->>TM: refreshOnce()
    S2->>TM: refreshOnce() (même promesse)
    TM->>B: POST /auth/refresh {refreshToken, deviceId}
    B-->>TM: nouvelle paire
    TM->>SS: enregistre la paire (await)
    TM-->>S1: jeton
    TM-->>S2: jeton
    S1->>B: rejouée une fois
    S2->>B: rejouée une fois
```

- Access token expiré d'après `accessTokenExpiresAt` → rafraîchi **avant** l'envoi (évite un aller-retour 401 sur réseau lent).
- Refresh refusé (`400`/`401`) → jetons effacés, `signOutReason = sessionExpired`, écran de connexion avec message. Échec réseau → jetons conservés, erreur `NETWORK`.
- `deviceId` : UUID créé au premier lancement (`expo-crypto`), stocké dans SecureStore, envoyé à `register`, `login` et `refresh`.

**Web** (`apps/web`) : le navigateur ne voit jamais de jeton.

```mermaid
sequenceDiagram
    participant N as Navigateur
    participant P as proxy.ts (Next)
    participant H as Route handler / page serveur
    participant B as Backend
    N->>P: GET /account (cookies __Host-)
    P->>B: POST /auth/refresh si l'access token expire (dédupliqué)
    P-->>N: Set-Cookie (nouvelle paire) + CSP à nonce
    P->>H: requête avec le nouveau jeton
    H->>B: GET /me (Bearer)
    N->>H: POST /api/auth/login (Origin vérifiée, zod)
    H->>B: POST /auth/login {…, deviceId du cookie}
    H-->>N: { ok } + Set-Cookie httpOnly
```

### Contrat d'API

```mermaid
flowchart LR
    C["Controllers + DTO<br/>(backend)"] --> S["springdoc<br/>/v3/api-docs"]
    S -- "OpenApiExportTest<br/>(make gen-api)" --> J["packages/api-client/openapi.json"]
    J -- "openapi-typescript" --> T["packages/api-client/src/schema.d.ts"]
    T --> F["apps web, admin, mobile"]
```

La CI échoue si `openapi.json` ou `schema.d.ts` ne sont pas à jour.

### Hors ligne (mobile, à partir du lot 6)

Brouillons et file d'envoi (outbox) dans `expo-sqlite`. Chaque élément porte un UUID généré par le client et un en-tête `Idempotency-Key`. Une commande, une réservation de stock ou un paiement n'est jamais confirmé localement : seulement après la réponse du serveur.

Côté serveur (lot 6a) : `IdempotencyFilter` (module `common`), placé après Spring Security, mémorise dans Redis pendant 24 h la réponse d'un `POST` réussi par utilisateur et par clé, et la rejoue. Les modules déclarent leurs endpoints idempotents par un bean `IdempotentEndpoint`.

Côté mobile (lot 6b, [ADR 0008](adr/0008-annonces-mobiles-hors-ligne-et-medias.md)) :

- **Cache de lecture** : TanStack Query persisté dans `expo-sqlite/kv-store` (7 jours ; profil, catalogue, recherches, mes annonces). Une recherche « près de moi » n'est jamais écrite sur le disque. Le cache est vidé à la déconnexion.
- **Brouillons** : table `listing_drafts` d'`agriconnect.db` (`src/lib/drafts/`), un document JSON par brouillon, rattaché au compte (`owner_id`). Enregistré à chaque étape de l'assistant. Photos copiées dans `documents/drafts/<id>/` après réduction (1280 px, JPEG 0,7, sans EXIF).
- **Statuts locaux** : `draft` (en saisie) → `queued` (prête, en attente) → supprimée une fois créée sur le serveur ; `needsFix` si le serveur la refuse (erreur métier).
- **Outbox** (`src/lib/outbox/`) : logique pure `sync.ts` (dépendances injectées, testée), câblage réel `outbox.ts`. Un seul envoi à la fois, file la plus ancienne d'abord. Par photo : URL pré-signée, `PUT` du fichier (nouvelle URL si `403`), confirmation ; la progression est enregistrée, un envoi interrompu reprend à la photo suivante. Puis `POST /api/v1/listings` avec l'UUID du brouillon et sa clé d'idempotence stable. Erreur réseau, `429`, `5xx` ou session à renouveler : l'annonce reste en file. `LISTING_ALREADY_EXISTS` : déjà créée, considérée comme envoyée.
- **Déclencheurs** : ouverture de l'espace connecté, retour du réseau, retour au premier plan, bouton « Envoyer maintenant ».
- **Actions en ligne seulement** sur une annonce publiée : pause, reprise, clôture, suppression, modification de la quantité et du prix (`PUT` avec `version`).

### Photos (lot 6)

1. Le client demande une URL d'envoi : `POST /api/v1/media/uploads` crée un média `PENDING` et signe un `PUT` (type et taille inclus dans la signature).
2. Le client envoie le fichier **directement au stockage S3**, sans passer par le backend.
3. `POST /api/v1/media/{id}/confirmation` : le backend lit l'objet, vérifie le type réel, réencode l'image en deux JPEG sans métadonnées, supprime l'original et passe le média en `READY`.
4. Les annonces attachent des médias `READY` par leur identifiant (`MediaAttachments`, API publique de `storage`) et renvoient des URL de lecture signées de 15 min.

Port `ObjectStorage` (implémentation S3, AWS SDK v2 avec le client HTTP du JDK). Le présigneur utilise `S3_PUBLIC_ENDPOINT`, l'URL vue par les clients. Tests : SeaweedFS réel par Testcontainers.

### Recherche d'annonces (lot 6)

Requête SQL paramétrée (`ListingSearchQuery`) : PostGIS (`ST_DWithin`, `ST_Distance`) et `pg_trgm` ne s'expriment pas en JPQL. Fragments SQL fixes, valeurs uniquement en paramètres, tri par liste blanche. C'est une **requête de lecture** qui joint les tables du catalogue (noms des produits et catégories) et le statut du compte du vendeur : exception assumée à la règle « pas d'accès aux données d'un autre module », limitée à la lecture SQL ; les écritures passent par les API publiques (`CatalogLookup`, `PublicProfiles`, `MediaAttachments`). Les annonces trouvées sont ensuite chargées et présentées par le service (une requête par source, pas de N+1).

Web (lot 6b) : `/annonces` et `/annonces/[id]`, rendues côté serveur, filtres dans l'URL (formulaire `GET`, sans JavaScript ; valeurs invalides ignorées par `listing-search.ts`). Catalogue mis en cache 5 min côté serveur. Libellés du catalogue partagés avec le mobile (`catalogLabels` dans `@agriconnect/shared`).

Tâches planifiées (`@EnableScheduling`, module `common`) : purge des envois de photos abandonnés (toutes les heures), expiration des annonces (toutes les 15 min). Idempotentes, elles peuvent tourner sur plusieurs instances.

## Backend : modules

Un package par module sous `tg.agriconnect`. Les frontières sont vérifiées par Spring Modulith (`ModularityTest`).

| Module         | Rôle                                                                                                                                                                     | Phase |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----- |
| `common`       | Module partagé et ouvert : `BaseEntity` (UUID v7, audit, version), erreurs Problem Details, sécurité HTTP                                                                | 2     |
| `identity`     | Utilisateurs, OTP, sessions, rôles, permissions, consentements                                                                                                           | 2     |
| `organization` | Organisations et membres                                                                                                                                                 | 2–3   |
| `storage`      | Fichiers, URL pré-signées, miniatures                                                                                                                                    | 3     |
| `catalog`      | Catégories, produits, unités, régions, localités                                                                                                                         | 3     |
| `marketplace`  | Annonces, demandes d'achat, recherche                                                                                                                                    | 3     |
| `trade`        | Offres, négociation, commandes                                                                                                                                           | 3     |
| `messaging`    | Conversations, messages                                                                                                                                                  | 3     |
| `notification` | In-app, push, SMS, e-mail                                                                                                                                                | 2–3   |
| `moderation`   | Vérifications, signalements, litiges, évaluations                                                                                                                        | 3     |
| `admin`        | Endpoints du back-office, statistiques. S'appuie sur l'API publique d'`identity` (interfaces nommées `admin` et `codes`) et sur `common` (`AuditLogReader`, `PageQuery`) | 2–3   |

Chaque module est découpé en couches : `api` (controllers, DTO), `application` (cas d'usage), `domain` (entités, règles) et `infrastructure` (repositories, adaptateurs). Seuls le package racine et les sous-packages `@NamedInterface` sont publics. Les modules communiquent par appels de services publics ou par événements applicatifs (`@ApplicationModuleListener`), jamais par le repository d'un autre module.

La documentation générée des modules (PlantUML) se trouve dans `backend/target/spring-modulith-docs` après `make test-backend`.

## Profils et configuration

| Profil | Usage               | Particularités                                                                             |
| ------ | ------------------- | ------------------------------------------------------------------------------------------ |
| `dev`  | Machine locale      | Lit `../.env`, écoute sur `0.0.0.0` (téléphone sur le Wi-Fi), Swagger UI, détails de santé |
| `test` | Tests automatisés   | PostGIS et Redis fournis par Testcontainers                                                |
| `prod` | Production (lot 11) | Logs structurés ECS, `X-Forwarded-*` derrière le proxy TLS, aucun secret par défaut        |

## Choix d'infrastructure de développement

| Service              | Image                                    | Remarque                                                                                                                                                    |
| -------------------- | ---------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| PostgreSQL + PostGIS | `postgis/postgis:18-3.7-alpine`          |                                                                                                                                                             |
| Redis                | `redis:8.8.4-alpine`                     | mot de passe obligatoire                                                                                                                                    |
| Stockage S3          | `chrislusf/seaweedfs:4.55` (`weed mini`) | MinIO communautaire est archivé depuis avril 2026. SeaweedFS est maintenu, tourne en un seul conteneur et crée le bucket au démarrage. Accès anonyme refusé |
| SMTP                 | `axllent/mailpit:v1.34.0`                | interface : http://localhost:8025                                                                                                                           |

Tous les ports sont liés à `127.0.0.1`. Le téléphone n'a besoin que du backend (port 8080).

## Design system

Minimal et **provisoire** (lot 4) : palette vert / terre en attendant le logo et la charte. Les couleurs, la police et les espacements sont définis **à un seul endroit par plateforme** ; aucun composant ne contient de valeur en dur.

### Jetons

| Jeton                          | Valeur                          | Usage                                                 |
| ------------------------------ | ------------------------------- | ----------------------------------------------------- |
| `primary`                      | `#1B5E20` (vert)                | boutons principaux, liens, focus                      |
| `secondary`                    | `#5D4037` (terre)               | informations, accents                                 |
| `background` / `surface`       | `#F5F5F2` / `#FFFFFF`           | fond d'écran / cartes et champs                       |
| `text` / `textMuted`           | `#1B1B1B` / `#4A4A4A`           | texte principal / secondaire                          |
| `border`                       | `#8A8A8A`                       | bordure des champs (≥ 3:1)                            |
| `danger`, `warning`, `offline` | `#B3261E`, `#8A5A00`, `#37474F` | erreurs, avertissements, hors ligne (+ fonds `*Soft`) |

Contrastes vérifiés (WCAG 2.2 AA) : texte ≥ 4,5:1 sur ses fonds, bordures de champs ≥ 3:1. Espacements sur une grille de 4 ; zone tactile minimale **48** ; texte de base 17 pt sur mobile (qui suit la taille de police du système).

### Où changer la charte

|        | Couleurs, espacements, typographie                                                      | Police                                                                                                                  |
| ------ | --------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Mobile | `apps/mobile/src/theme/tokens.ts` (seul fichier)                                        | constante `fontFamily` du même fichier (police système par défaut ; une police de la charte se charge avec `expo-font`) |
| Web    | variables `--brand-*` de `apps/web/src/app/globals.css` (les jetons shadcn en dérivent) | `apps/web/src/app/fonts.ts` (`next/font`)                                                                               |

Les deux palettes portent les mêmes valeurs : les modifier ensemble.

### Composants de base

| Composant                                                 | Mobile (`src/components/ui`)               | Web (`src/components`)                |
| --------------------------------------------------------- | ------------------------------------------ | ------------------------------------- |
| Bouton (principal, secondaire, texte ; chargement)        | `Button`                                   | `ui/button` (shadcn, 48 px)           |
| Champ (libellé, aide, erreur annoncée)                    | `TextField`                                | `ui/input` (`Input`, `FormField`)     |
| Code OTP (6 grandes cases, remplissage du SMS)            | `OtpInput`                                 | `otp-field`                           |
| Carte                                                     | `Card`                                     | `ui/card`                             |
| Bandeau (erreur, avertissement, info, succès, hors ligne) | `Banner`                                   | `ui/alert`                            |
| Bannière d'état réseau                                    | `components/network-banner`                | `network-banner`                      |
| États vide / erreur / chargement                          | `EmptyState`, `ErrorState`, `LoadingState` | `states` (`EmptyState`, `ErrorState`) |
| Conteneur d'écran (zones sûres, clavier)                  | `Screen`                                   | —                                     |

Règles : icône **toujours** accompagnée d'un libellé ; textes via i18n ; erreurs affichées par code métier (voir « Erreurs affichées »).
