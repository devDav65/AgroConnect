# AgriConnect Togo

> L'agriculture togolaise, connectée et intelligente.

AgriConnect Togo est un écosystème numérique agricole qui relie producteurs, acheteurs, fournisseurs d'intrants, transporteurs, coopératives, experts et partenaires financiers.

**Un seul backend, une seule base de données, trois interfaces.**

| Composant                    | Dossier                | Technologie                                |
| ---------------------------- | ---------------------- | ------------------------------------------ |
| Backend (API REST)           | `backend/`             | Java 25 + Spring Boot, monolithe modulaire |
| Application web utilisateurs | `apps/web/`            | Next.js + TypeScript                       |
| Back-office                  | `apps/admin/`          | Next.js + TypeScript                       |
| Application mobile           | `apps/mobile/`         | React Native + Expo + TypeScript           |
| Utilitaires partagés         | `packages/shared/`     | TypeScript                                 |
| Client API généré            | `packages/api-client/` | openapi-typescript + openapi-fetch         |
| Infrastructure de dev        | `infra/`               | Docker Compose                             |

Documentation : [`docs/`](docs/) — architecture, conventions d'API, sécurité, ADR et journal d'avancement (`docs/progress.md`).

## Prérequis

- Docker + Docker Compose v2
- JDK 25 (le wrapper Maven `./mvnw` est fourni)
- Node.js 26 (voir `.nvmrc`) et pnpm (version fixée dans `package.json`)
- GNU Make
- Pour le mobile : l'application **Expo Go** sur un téléphone Android, sur le même réseau Wi-Fi que la machine de développement

## Démarrage rapide

```bash
cp .env.example .env     # variables de développement
pnpm install             # dépendances JS
make up                  # PostgreSQL/PostGIS, Redis, stockage S3, Mailpit
make backend             # API sur http://localhost:8080 (Swagger : /swagger-ui.html)
make web                 # http://localhost:3000
make admin               # http://localhost:3001/login (back-office, MFA TOTP)
make mobile              # QR code à scanner avec Expo Go
```

En dev, les SMS ne partent pas : le code OTP est écrit dans les logs du backend (`[SMS console]`). Parcours d'authentification à tester avec `curl` : voir `docs/progress.md`.

Back-office : le premier super-admin est créé au démarrage du backend à partir de `BOOTSTRAP_ADMIN_PHONE` et `BOOTSTRAP_ADMIN_PASSWORD` ; à sa première connexion, il enrôle une application d'authentification (Aegis, FreeOTP…). `MFA_ENCRYPTION_KEY` est obligatoire ([ADR 0005](docs/adr/0005-authentification-du-back-office.md)).

Vérifications : `make test`, `make lint`, `make gen-api`. Toutes les commandes sont listées dans `CLAUDE.md` §10 et `docs/progress.md`.
