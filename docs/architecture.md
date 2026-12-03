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

_(Lot 4.)_
