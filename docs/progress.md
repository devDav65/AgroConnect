# Journal d'avancement — AgriConnect Togo

## État actuel

- **Phase** : 2 — Fondations
- **Lot en cours** : 2 — Identité (backend seul) → **terminé côté code** (2026-12-03), en attente de ta validation, puis PR `phase2/lot2-identity` → `main` (fusion quand la CI est verte)
- **Branche** : `phase2/lot2-identity`, créée depuis `main` à jour (après fusion de la PR #2), poussée sur `origin` le 2026-12-03 ; PR vers `main` à ouvrir (`gh` absent de la machine de dev)
- **Lot précédent** : 1 — Monorepo, infrastructure, squelettes → terminé et fusionné (PR #1 et #2)
- **Prochain lot** : 3 — Back-office : authentification admin séparée avec MFA TOTP, gestion des utilisateurs et des rôles (à confirmer)

## Lot 2 — fait

Choix validés (2026-12-02) : connexion par numéro + mot de passe (OTP seulement pour l'inscription et la réinitialisation), téléphone seul (pas d'e-mail), rôles libres à l'inscription `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER` (les autres sont attribués par un admin au lot 3), **backend seul** (écrans au lot 4). Jetons et secrets : [ADR 0003](adr/0003-jetons-et-secrets-d-authentification.md).

| Étape | Contenu                                                                                                                                                         | Vérification                                                  |
| ----- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| 1     | ADR 0003, variables d'environnement (`JWT_SECRET`, `OTP_PEPPER`, `SMS_PROVIDER`, `BOOTSTRAP_ADMIN_*`)                                                           | gitleaks : clés de dev tolérées, vraie clé détectée           |
| 2     | `common` : `audit_logs` (V2), `AuditLogger`, `AuditorAware` (`created_by`), `RateLimiter` (Bucket4j + Redis)                                                    | Redis de test protégé par mot de passe, contre-essai `NOAUTH` |
| 3     | `identity` : schéma (V3), référentiel 11 rôles / 4 permissions (V4), entités, repositories                                                                      | mapping validé par `ddl-auto=validate`, contraintes testées   |
| 4     | OTP (HMAC dans Redis, Lua, usage unique, 5 essais, 60 s), port `SmsSender` + fournisseur `console` refusé en `prod`                                             | démarrage `dev` réel                                          |
| 5     | `/auth/otp`, `/register`, `/login`, `/refresh`, `/logout` ; JWT HS256, refresh avec rotation et détection de réutilisation, Argon2id, politique de mot de passe | parcours `curl` sur le backend `dev`                          |
| 6     | `/auth/password-reset`, `GET`/`PATCH /me`, `PUT /me/password`, `GET /me/sessions`, `DELETE /me/sessions/{id}`                                                   | 401 / 403 / 404 testés par endpoint                           |
| 7     | Super-admin créé au démarrage, idempotent                                                                                                                       | 2 démarrages `dev` réels : créé puis « déjà présent »         |
| 8     | Limites de débit de l'authentification (`AuthRateLimits`)                                                                                                       | 429 + `Retry-After` testés                                    |
| 9     | Docs (api-conventions, architecture, security, data-model, README), vérification complète, journal                                                              | voir ci-dessous                                               |

**Vérification finale (2026-12-03)** : `make test` → 122 tests backend (Testcontainers) + tests JS verts ; `make lint` (Spotless, ESLint, typecheck, Prettier) vert ; `make gen-api` sans écart ; gitleaks sans fuite sur tout l'historique ; Trivy (HIGH/CRITICAL, comme la CI) sans résultat ; `pnpm audit --audit-level high` vert après la mise à jour de `cross-spawn`.

### Décisions du lot 2

- **Dépendances** (versions vérifiées sur Maven Central) : Bucket4j **8.23.0** (`bucket4j_jdk17-core` + `-lettuce`), `spring-boot-starter-security-oauth2-resource-server` (géré par Spring Boot 4.2.0 ; l'ancien nom est déprécié), `bcprov-jdk18on` **1.87** (requis par Argon2).
- **Mots de passe courants** : SecLists `10k-most-common.txt` (licence MIT, commit `913b327`), 2 087 entrées de 8 caractères ou plus, dans `backend/src/main/resources/security/common-passwords.txt`.
- **Clés de dev** (`JWT_SECRET`, `OTP_PEPPER`) : Base64 d'un texte `dev-only-…` ; `.gitleaks.toml` n'exclut que ce préfixe. Mots de passe fictifs des tests marqués `// gitleaks:allow` ligne par ligne.
- **Référentiels** : `roles` et `permissions` ont pour clé primaire leur code stable (exception documentée dans `data-model.md`). Libre / attribué par un admin / interne : règle du code (`RoleCode`).
- **`audit_logs`** : ajout seul, sans `updated_at` / `version` / clé étrangère ; écriture JDBC dans sa propre transaction (une action refusée reste consignée).
- **Endpoints publics** déclarés par chaque module (`PublicEndpoint`) : `common` ne connaît pas leurs URL.
- **SMS** en français **sans accents** (alphabet GSM 7 bits : 160 caractères par SMS au lieu de 70). Traductions ewe et kabyè : TODO(verify).
- **Codes d'erreur** : mot de passe actuel faux → `400 CURRENT_PASSWORD_INVALID` (pas 401, pour ne pas déconnecter le client) ; réinitialisation pour un numéro inconnu, suspendu ou interne → `OTP_EXPIRED` (anti-énumération).
- **Limites de débit** dans les cas d'usage (la limite par numéro a besoin du corps), plus une limite par utilisateur sur le changement de mot de passe. Valeurs dans `security.md`.
- **Super-admin** : idempotence par numéro ; un compte existant non super-admin n'est jamais élevé (le démarrage échoue).
- **CGU** : version `draft-2026-12` (`TERMS_VERSION`), TODO(verify) : CGU à rédiger.
- **`cross-spawn` 7.0.6 → 7.1.2** (lockfile seul, commit `chore(deps)` séparé, validé le 2026-12-03) : avis critique GHSA-ghv9-86vm-4v8m (injection de commande sous Windows) apparu pendant le lot ; toutes les plages acceptaient `^7.0.x`, même mainteneur et mêmes dépendances.

### Tester le lot 2

```bash
# .env : copier les nouvelles variables de .env.example (JWT_SECRET, OTP_PEPPER, SMS_PROVIDER, BOOTSTRAP_ADMIN_*)
make up && make backend          # Swagger : http://localhost:8080/swagger-ui.html (bouton Authorize = access token)
P=+22890000001; B=localhost:8080/api/v1/auth
curl -s -H 'Content-Type: application/json' -d "{\"phone\":\"$P\",\"purpose\":\"SIGNUP\"}" $B/otp -w '%{http_code}\n'   # 202
# code : ligne « [SMS console] » dans les logs du backend
curl -s -H 'Content-Type: application/json' -d "{\"phone\":\"$P\",\"otp\":\"<CODE>\",\"password\":\"igname-de-kara-2026\",\"displayName\":\"Test\",\"roles\":[\"PRODUCER\"],\"acceptTerms\":true}" $B/register
curl -s -H "Authorization: Bearer <accessToken>" localhost:8080/api/v1/me
curl -s -H 'Content-Type: application/json' -d '{"refreshToken":"<refreshToken>"}' $B/refresh   # 2e fois avec le même : REFRESH_TOKEN_REUSED
make test && make lint && make gen-api && git status   # rien à committer après gen-api
```

Hors lot : écrans (lot 4), connexion et MFA du back-office, gestion des utilisateurs et des rôles par un admin (lot 3), e-mail, organisations, export et suppression du compte.

## Lot 1 — fait

| Étape | Contenu                                                                                                                                                                                | Vérification                                                                                                                  |
| ----- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 0     | Inventaire des skills (CLAUDE.md §11)                                                                                                                                                  | —                                                                                                                             |
| 1     | Monorepo pnpm + Turborepo, editorconfig, prettier, `.env.example`, README                                                                                                              | `pnpm format:check`                                                                                                           |
| 2     | `infra/docker-compose.yml` : PostGIS 18-3.7, Redis 8.8, SeaweedFS 4.55 (S3), Mailpit 1.34                                                                                              | 4 services `healthy`, bucket privé (accès anonyme → 403)                                                                      |
| 3     | Backend Spring Boot 4.2.0 / Java 25 : profils, Flyway V1 (PostGIS), Problem Details, sécurité par défaut, CORS, en-têtes, springdoc (dev), Modulith (11 modules), `BaseEntity` UUID v7 | 22 tests verts (Testcontainers) ; `/actuator/health` UP en dev                                                                |
| 4     | `apps/web`, `apps/admin` : Next.js 16.4, Tailwind 4, shadcn/ui, next-intl (fr), page `/status`                                                                                         | lint, typecheck, build ; `/status` → « Le serveur fonctionne normalement »                                                    |
| 5     | `apps/mobile` : Expo SDK 58, Expo Router, i18next (fr), TanStack Query, écran de statut (chargement, OK, problème, injoignable, hors ligne)                                            | lint, typecheck, expo-doctor 20/20, export Android                                                                            |
| 6     | `packages/shared` (FCFA, +228, Africa/Lome, zod), `packages/api-client` (openapi-typescript + openapi-fetch)                                                                           | 23 tests Vitest ; `make gen-api`                                                                                              |
| 7     | Makefile                                                                                                                                                                               | toutes les cibles exécutées                                                                                                   |
| 8     | CI GitHub Actions (backend, JS, sécurité)                                                                                                                                              | actionlint OK ; gitleaks et Trivy verts en local ; branche poussée ; résultat de la CI sur la PR à confirmer (onglet Actions) |
| 9     | Docs : architecture, conventions d'API, sécurité, modèle de données, ADR 0001 et 0002                                                                                                  | —                                                                                                                             |

## Décisions du lot 1

- **Java 25** (LTS) ; **Spring Boot 4.2.0**, **Spring Modulith 2.2.0** et **springdoc 3.2.1** : versions stables et compatibles, vérifiées le 2026-11-27. Les métadonnées de start.spring.io proposaient encore Modulith 2.2.0-M1, mais la 2.2.0 GA est sur Maven Central depuis le 19/11.
- **JDK local** : Temurin 25.0.5.1+2 installé dans `~/.local/share/jdks/` (SHA-256 vérifié) faute de pouvoir exécuter `sudo` depuis Claude Code. Le Makefile utilise `JAVA_HOME` en priorité, et ce dossier seulement en repli. La CI utilise Temurin 25 (`actions/setup-java`) avec `./mvnw`. Le paquet Arch `jdk25-openjdk` reste possible.
- **Stockage S3 de dev : SeaweedFS 4.55** (`weed mini`) : MinIO communautaire est archivé depuis avril 2026. Le bucket est créé au démarrage (`-bucket`) au lieu d'un conteneur d'initialisation séparé.
- **pnpm en mode isolé** compatible avec Expo SDK 58 : `node-linker=hoisted` n'est pas nécessaire, donc pas d'ADR 0003.
- **URL de l'API sur mobile** : `EXPO_PUBLIC_API_URL`, sinon l'hôte du serveur Metro (même machine, port 8080). Vérifié : le manifeste Expo annonce l'IP LAN et le backend y répond.
- **TanStack Query** dès le lot 1 sur mobile (la règle React interdit un `setState` déclenché par un effet).
- **Next.js 16** avec Cache Components : `/status` est rendu à la requête (`connection()`).
- **gitleaks** : `.agents/` est exclu (exemples volontairement vulnérables dans les skills tierces).
- **Actions GitHub** épinglées par SHA ; Trivy en `offline-scan` après résolution des dépendances Maven (Maven Central renvoie 429 sinon).
- **Conventions d'API validées** (2026-11-28, reprises dans CLAUDE.md §4.3) : montants FCFA en nombre entier JSON ; quantités en chaîne décimale ; points GPS `{latitude, longitude}` ; `404` pour une ressource que l'appelant ne peut pas voir, `403` pour une action interdite sur une ressource visible.

## Commandes pour tout vérifier (lot 1)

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

- **Refresh sur réseau instable (à décider)** : si la réponse d'un `/auth/refresh` se perd (2G/3G) et que l'application renvoie l'ancien refresh token, c'est traité comme une réutilisation et la session est révoquée (l'utilisateur doit se reconnecter). C'est la règle stricte de CLAUDE.md §5. Une tolérance courte (ex. 30 s) éviterait ces déconnexions au prix d'une petite fenêtre de réutilisation ; elle demanderait un amendement de l'ADR 0003.

- **`.env` local à compléter** : le backend ne démarre plus en `dev` sans `JWT_SECRET` et `OTP_PEPPER`. Copier les nouvelles variables de `.env.example`.
- **Pas de fournisseur SMS réel** (TODO(verify)) : le profil `prod` ne peut pas démarrer tant qu'un fournisseur n'est pas choisi et intégré derrière `SmsSender`.
- **Base locale** : les vérifications du lot 2 ont créé un utilisateur de test et un super-admin de test dans la base `dev` (sans conséquence pour le code).
- **Révocation non immédiate** (ADR 0003) : après déconnexion, suspension ou changement de mot de passe, un access token déjà émis reste valable 15 min au plus.
- **CGU** : version `draft-2026-12` tant que le document n'existe pas.

- Skill `cybersecurity` : dossier réel versionné dans `.claude/skills/` (16 fichiers suivis par Git), conservé tel quel par décision du propriétaire.
- Machine de dev : port Redis 6379 déjà pris par un autre projet (`.env` local en 6380) ; port 8081 pris par un autre conteneur, Metro utilise automatiquement 8082.
- Téléphone réel : si l'écran de statut affiche « injoignable », vérifier que le pare-feu de la machine autorise le port 8080 en entrée sur le Wi-Fi.
- `next dev` et le template Expo créent un `AGENTS.md` dans chaque app (versionné pour garder l'arbre propre).
- `pnpm audit` : 2 vulnérabilités **modérées** dans `minimatch` 10.2.6 : [GHSA-g3hv-75wg-m249](https://github.com/advisories/GHSA-g3hv-75wg-m249) (déni de service par amplification de motifs glob) et, apparue pendant le lot 2, [GHSA-c859-jr93-m5j4](https://github.com/advisories/GHSA-c859-jr93-m5j4) (`minimatch.escape()`, corrigée en 11.0.8 seulement). Même analyse pour les deux : Dépendance **transitive de prod** de `apps/mobile` (`expo` → `@expo/fingerprint` → `minimatch`), mais `@expo/fingerprint` est un outil Node.js de la CLI Expo (empreinte du projet natif) : il ne fait pas partie du bundle de l'application et ne traite que des motifs du projet. **Pas de correctif sans rupture** au 2026-11-28 : le correctif n'existe qu'en `minimatch` 11.0.1 (version majeure), alors que la dernière version de `@expo/fingerprint` (avec Expo 58.1.0) exige `^10.2.6`, et 10.2.6 est la dernière 10.x. Forcer la 11 par un `override` casserait la plage déclarée par Expo. À revoir à chaque mise à jour d'Expo (`pnpm audit`). Sous le seuil « high » de la CI.
- CI GitHub : elle ne se déclenche que sur une pull request ou sur `main` ; résultat à confirmer dans l'onglet Actions (`gh` non installé sur la machine de dev).
- Réseau local : l'iPhone n'a d'abord pas pu joindre la machine (Safari ne chargeait ni Metro ni le backend), puis l'a fait lors du test suivant. Si le problème revient : même Wi-Fi sans isolation des appareils, autorisation « Réseau local » pour Expo Go, ou partage de connexion de l'iPhone.

## Prochaine étape

1. Toi : relire le lot 2, compléter ton `.env`, tester (section « Tester le lot 2 »), puis me demander de pousser la branche et ouvrir la PR `phase2/lot2-identity` → `main` ; fusion quand la CI est verte.
2. Décider de la tolérance de réutilisation du refresh token sur réseau instable (voir Problèmes connus).
3. Lot 3 : back-office (connexion admin séparée + MFA TOTP, gestion des utilisateurs, rôles, suspensions) — `/clear` puis le prompt du lot 3.
