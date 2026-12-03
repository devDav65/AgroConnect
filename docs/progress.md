# Journal d'avancement — AgriConnect Togo

## État actuel

- **Phase** : 2 — Fondations
- **Lot en cours** : 2 — Identité (backend seul) → **en cours**, étape 8/9
- **Branche** : `phase2/lot2-identity`, créée depuis `main` à jour (après fusion de la PR #2)
- **Lot précédent** : 1 — Monorepo, infrastructure, squelettes → **terminé**, validé sur appareil réel et fusionné dans `main` (PR #1 et #2)

## Lot 2 — plan validé (2026-12-02)

Choix fonctionnels : connexion par numéro + mot de passe (OTP seulement pour l'inscription et la réinitialisation), téléphone seul (pas d'e-mail), rôles libres à l'inscription `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER` (les autres sont attribués par un admin au lot 3), **backend seul** (écrans au lot 4). Jetons et secrets : [ADR 0003](adr/0003-jetons-et-secrets-d-authentification.md).

| Étape | Contenu                                                                                          | État |
| ----- | ------------------------------------------------------------------------------------------------ | ---- |
| 1     | ADR 0003, journal, variables d'environnement (`JWT_SECRET`, `OTP_PEPPER`, `SMS_PROVIDER`, admin) | ✅   |
| 2     | `common` : `audit_logs` (V2), service d'audit, `AuditorAware`, socle de rate limiting            | ✅   |
| 3     | `identity` : schéma (V3), référentiel rôles/permissions (V4), entités, repositories              | ✅   |
| 4     | OTP : Redis (HMAC), port `SmsSender` + fournisseur `console`, garde en `prod`                    | ✅   |
| 5     | Inscription, connexion, JWT, sessions, refresh (rotation + réutilisation), déconnexion           | ✅   |
| 6     | Mot de passe oublié, changement de mot de passe, `/me`, sessions                                 | ✅   |
| 7     | Création idempotente du super-admin au démarrage                                                 | ✅   |
| 8     | Rate limiting sur `/auth/**`                                                                     | ✅   |
| 9     | `make gen-api`, docs (security, data-model, api-conventions), journal                            | ⏳   |

Décisions de l'étape 1 :

- Clés de dev (`JWT_SECRET`, `OTP_PEPPER`) dans `.env.example` : Base64 d'un texte `dev-only-…`. `.gitleaks.toml` n'exclut que ce préfixe (`ZGV2LW9ubHkt`) ; une vraie clé (`openssl rand -base64 32`) reste détectée (vérifié).
- Étape 2 : **Bucket4j 8.23.0** (`bucket4j_jdk17-core` + `-lettuce`, vérifiée sur Maven Central le 2026-12-02), branché sur le client Lettuce de Spring Data Redis (même hôte et mot de passe). Remplissage par intervalle ; clés Redis `rate-limit:<politique>:<sha256 du sujet>` qui expirent une fois le seau plein. `AuditLogger` écrit en JDBC (`JdbcClient`, requêtes paramétrées) dans une transaction `REQUIRES_NEW`. `Retry-After` envoyé pour toute `BusinessException` portant `retryAfterSeconds`.
- Tests : le Redis des tests exige désormais un mot de passe (comme en dev/prod) ; contre-essai fait (sans mot de passe → `NOAUTH`). Annotation `@IntegrationTest` partagée (un seul contexte Spring, donc un seul jeu de conteneurs).
- Étape 3 : `roles` et `permissions` ont pour clé primaire leur code stable (référentiels, exception documentée dans `data-model.md`). Le caractère libre / attribué par un admin / interne d'un rôle est une règle du code (`RoleCode`), pas une colonne. Le domaine refuse un numéro qui n'est pas `+228` + 8 chiffres ; la base n'impose que le format E.164 générique. Rôles chargés avec l'utilisateur (`@ElementCollection` EAGER, quelques lignes au plus).
- Étape 4 : OTP selon `docs/security.md` (HMAC, Lua, limites 60 s / 5 par heure et par numéro / 30 par 10 min et par IP). SMS en français **sans accents** (alphabet GSM 7 bits : 160 caractères par SMS au lieu de 70). `Hashes` (SHA-256, HMAC, comparaison en temps constant) et `PhoneMasker` (`+228 90 •• •• 56`) dans `common`. Tests : `RecordingSmsSender` remplace le fournisseur SMS. Démarrage en `dev` vérifié (migrations V2 à V4 appliquées, fournisseur `console` actif).
- Étape 5 : dépendances `spring-boot-starter-security-oauth2-resource-server` (géré par Spring Boot 4.2.0 ; l'ancien nom `spring-boot-starter-oauth2-resource-server` est déprécié) et `bcprov-jdk18on` **1.87** (Maven Central, 2026-11-11). Liste de mots de passe courants : SecLists `10k-most-common.txt` (licence MIT vérifiée, commit `913b327`), entrées ≥ 8 caractères. Version des CGU : `draft-2026-12` (`TERMS_VERSION`, TODO(verify) : CGU à rédiger). `PublicEndpoint` : chaque module déclare ses endpoints publics, `common` ne connaît pas leurs URL. Parcours vérifié de bout en bout avec `curl` sur le backend `dev` (un utilisateur de test a été créé dans la base locale).
- Étape 6 : `POST /auth/password-reset` (public, 204, l'utilisateur se reconnecte ensuite), `GET`/`PATCH /me`, `PUT /me/password` (mot de passe actuel faux → `400 CURRENT_PASSWORD_INVALID`, pas 401, pour ne pas déconnecter le client), `GET /me/sessions`, `DELETE /me/sessions/{id}`. Réinitialisation pour un numéro inconnu, suspendu ou interne → `OTP_EXPIRED` (aucun code n'a été envoyé), comme un code expiré.
- Étape 7 : super-admin créé par un `ApplicationRunner` (une erreur fait échouer le démarrage). Idempotence par numéro (voir `docs/security.md`). Vérifié sur le backend `dev` réel : création au premier démarrage effectif, « déjà présent » au suivant, mot de passe absent des logs (un super-admin de test existe dans la base locale).
- Étape 8 : limites centralisées dans `AuthRateLimits` (y compris celles de l'OTP, déplacées), appliquées dans les cas d'usage plutôt que par un filtre HTTP (la limite par numéro a besoin du corps de la requête). Ajout d'une limite par utilisateur sur le changement de mot de passe (devinette du mot de passe actuel avec un access token volé). Tableau des valeurs dans `docs/security.md`.
- `BOOTSTRAP_ADMIN_PHONE` et `BOOTSTRAP_ADMIN_PASSWORD` sont vides par défaut : aucun numéro inventé ; super-admin non créé tant qu'ils ne sont pas renseignés.

Hors lot : écrans (lot 4), connexion et MFA du back-office et gestion des utilisateurs par un admin (lot 3), e-mail, organisations, export et suppression du compte.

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

## Décisions du lot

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

- **Refresh sur réseau instable (à décider)** : si la réponse d'un `/auth/refresh` se perd (2G/3G) et que l'application renvoie l'ancien refresh token, c'est traité comme une réutilisation et la session est révoquée (l'utilisateur doit se reconnecter). C'est la règle stricte de CLAUDE.md §5. Une tolérance courte (ex. 30 s) éviterait ces déconnexions au prix d'une petite fenêtre de réutilisation ; elle demanderait un amendement de l'ADR 0003.

- **`.env` local à compléter** : le backend ne démarre plus en `dev` sans `OTP_PEPPER` (et bientôt `JWT_SECRET`). Copier les nouvelles variables de `.env.example`.
- **Pas de fournisseur SMS réel** (TODO(verify)) : le profil `prod` ne peut pas démarrer tant qu'un fournisseur n'est pas choisi et intégré derrière `SmsSender`.

- Skill `cybersecurity` : dossier réel versionné dans `.claude/skills/` (16 fichiers suivis par Git), conservé tel quel par décision du propriétaire.
- Machine de dev : port Redis 6379 déjà pris par un autre projet (`.env` local en 6380) ; port 8081 pris par un autre conteneur, Metro utilise automatiquement 8082.
- Téléphone réel : si l'écran de statut affiche « injoignable », vérifier que le pare-feu de la machine autorise le port 8080 en entrée sur le Wi-Fi.
- `next dev` et le template Expo créent un `AGENTS.md` dans chaque app (versionné pour garder l'arbre propre).
- `pnpm audit` : 1 vulnérabilité **modérée**, [GHSA-g3hv-75wg-m249](https://github.com/advisories/GHSA-g3hv-75wg-m249) (déni de service par amplification de motifs glob) dans `minimatch` 10.2.6. Dépendance **transitive de prod** de `apps/mobile` (`expo` → `@expo/fingerprint` → `minimatch`), mais `@expo/fingerprint` est un outil Node.js de la CLI Expo (empreinte du projet natif) : il ne fait pas partie du bundle de l'application et ne traite que des motifs du projet. **Pas de correctif sans rupture** au 2026-11-28 : le correctif n'existe qu'en `minimatch` 11.0.1 (version majeure), alors que la dernière version de `@expo/fingerprint` (avec Expo 58.1.0) exige `^10.2.6`, et 10.2.6 est la dernière 10.x. Forcer la 11 par un `override` casserait la plage déclarée par Expo. À revoir à chaque mise à jour d'Expo (`pnpm audit`). Sous le seuil « high » de la CI.
- CI GitHub : elle ne se déclenche que sur une pull request ou sur `main` ; résultat à confirmer dans l'onglet Actions (`gh` non installé sur la machine de dev).
- Réseau local : l'iPhone n'a d'abord pas pu joindre la machine (Safari ne chargeait ni Metro ni le backend), puis l'a fait lors du test suivant. Si le problème revient : même Wi-Fi sans isolation des appareils, autorisation « Réseau local » pour Expo Go, ou partage de connexion de l'iPhone.

## Prochaine étape

Lot 2, étape 9 : docs finales (api-conventions, data-model, security), vérification complète, journal ; puis PR vers `main`.
