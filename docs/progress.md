# Journal d'avancement — AgriConnect Togo

## État actuel

- **Phase** : 2 — Fondations
- **Lot en cours** : 1 — Monorepo, infrastructure, squelettes → **terminé côté code, en attente de ta validation** (test sur téléphone réel, puis CI après push)
- **Branche** : `phase2/lot1-foundations` (non poussée)
- **Prochain lot** : 2 — Identité (inscription, OTP, connexion, rôles et permissions)

## Lot 1 — fait

| Étape | Contenu                                                                                                                                                                                | Vérification                                                                                |
| ----- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| 0     | Inventaire des skills (CLAUDE.md §11)                                                                                                                                                  | —                                                                                           |
| 1     | Monorepo pnpm + Turborepo, editorconfig, prettier, `.env.example`, README                                                                                                              | `pnpm format:check`                                                                         |
| 2     | `infra/docker-compose.yml` : PostGIS 18-3.7, Redis 8.8, SeaweedFS 4.55 (S3), Mailpit 1.34                                                                                              | 4 services `healthy`, bucket privé (accès anonyme → 403)                                    |
| 3     | Backend Spring Boot 4.2.0 / Java 25 : profils, Flyway V1 (PostGIS), Problem Details, sécurité par défaut, CORS, en-têtes, springdoc (dev), Modulith (11 modules), `BaseEntity` UUID v7 | 22 tests verts (Testcontainers) ; `/actuator/health` UP en dev                              |
| 4     | `apps/web`, `apps/admin` : Next.js 16.4, Tailwind 4, shadcn/ui, next-intl (fr), page `/status`                                                                                         | lint, typecheck, build ; `/status` → « Le serveur fonctionne normalement »                  |
| 5     | `apps/mobile` : Expo SDK 58, Expo Router, i18next (fr), TanStack Query, écran de statut (chargement, OK, problème, injoignable, hors ligne)                                            | lint, typecheck, expo-doctor 20/20, export Android                                          |
| 6     | `packages/shared` (FCFA, +228, Africa/Lome, zod), `packages/api-client` (openapi-typescript + openapi-fetch)                                                                           | 23 tests Vitest ; `make gen-api`                                                            |
| 7     | Makefile                                                                                                                                                                               | toutes les cibles exécutées                                                                 |
| 8     | CI GitHub Actions (backend, JS, sécurité)                                                                                                                                              | actionlint OK ; gitleaks et Trivy verts en local ; **CI réelle non exécutée (pas de push)** |
| 9     | Docs : architecture, conventions d'API, sécurité, modèle de données, ADR 0001 et 0002                                                                                                  | —                                                                                           |

## Décisions du lot

- **Java 25** (LTS) ; **Spring Boot 4.2.0**, **Spring Modulith 2.2.0** et **springdoc 3.2.1** : versions stables et compatibles, vérifiées le 2026-11-27. Les métadonnées de start.spring.io proposaient encore Modulith 2.2.0-M1, mais la 2.2.0 GA est sur Maven Central depuis le 19/11.
- **JDK local** : Temurin 25.0.5.1+2 installé dans `~/.local/share/jdks/` (SHA-256 vérifié) faute de pouvoir exécuter `sudo` depuis Claude Code ; le Makefile le détecte. Le paquet Arch `jdk25-openjdk` reste possible.
- **Stockage S3 de dev : SeaweedFS 4.55** (`weed mini`) : MinIO communautaire est archivé depuis avril 2026. Le bucket est créé au démarrage (`-bucket`) au lieu d'un conteneur d'initialisation séparé.
- **pnpm en mode isolé** compatible avec Expo SDK 58 : `node-linker=hoisted` n'est pas nécessaire, donc pas d'ADR 0003.
- **URL de l'API sur mobile** : `EXPO_PUBLIC_API_URL`, sinon l'hôte du serveur Metro (même machine, port 8080). Vérifié : le manifeste Expo annonce l'IP LAN et le backend y répond.
- **TanStack Query** dès le lot 1 sur mobile (la règle React interdit un `setState` déclenché par un effet).
- **Next.js 16** avec Cache Components : `/status` est rendu à la requête (`connection()`).
- **gitleaks** : `.agents/` est exclu (exemples volontairement vulnérables dans les skills tierces).
- **Actions GitHub** épinglées par SHA ; Trivy en `offline-scan` après résolution des dépendances Maven (Maven Central renvoie 429 sinon).
- **Conventions d'API ajoutées** (à valider) : quantités en chaîne décimale, point géographique `{latitude, longitude}`, 404 plutôt que 403 pour une ressource d'autrui sensible.

## Commandes pour tout vérifier

```bash
cp -n .env.example .env && pnpm install
make up                          # 4 services healthy
make backend                     # puis, dans un autre terminal :
curl localhost:8080/actuator/health          # {"status":"UP",...}
xdg-open http://localhost:8080/swagger-ui.html
curl -i localhost:8080/api/v1/x              # 401 application/problem+json, code UNAUTHENTICATED
make web    # http://localhost:3000/status
make admin  # http://localhost:3001/status
make mobile # scanner le QR code avec Expo Go, ouvrir « État de connexion au serveur »
make test && make lint && make gen-api && git status   # rien à committer après gen-api
```

## Problèmes connus

- Skill `cybersecurity` : dossier réel dans `.claude/skills/` au lieu d'un lien vers `.agents/skills/`. Non corrigé : décision du propriétaire.
- Machine de dev : port Redis 6379 déjà pris par un autre projet (`.env` local en 6380) ; port 8081 pris par un autre conteneur, Metro utilise automatiquement 8082.
- Téléphone réel : si l'écran de statut affiche « injoignable », vérifier que le pare-feu de la machine autorise le port 8080 en entrée sur le Wi-Fi.
- `next dev` et le template Expo créent un `AGENTS.md` dans chaque app (versionné pour garder l'arbre propre).
- `pnpm audit` : 1 vulnérabilité modérée (sous le seuil « high » de la CI), à suivre.
- La CI GitHub n'a pas encore tourné : à vérifier après le premier push.

## Prochaine étape

1. Toi : tester `make mobile` sur un téléphone Android réel, relire, puis décider du push et de la fusion de la branche.
2. Lot 2 : module `identity` (`/clear` puis le prompt du lot 2).
