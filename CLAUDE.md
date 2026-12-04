# CLAUDE.md — AgriConnect Togo

> Contexte permanent du projet. À lire **entièrement** au début de chaque session, puis lire `docs/progress.md`.
> Référence fonctionnelle complète : `docs/synthese-projet.md`. En cas de doute sur un besoin métier, c'est ce document qui fait foi.

---

## 1. Le projet

AgriConnect Togo est un **écosystème numérique agricole** qui connecte les acteurs de la chaîne de valeur agricole au Togo : producteurs, acheteurs, fournisseurs d'intrants, transporteurs, coopératives, experts agricoles et partenaires financiers.

Vision : « L'agriculture togolaise, connectée et intelligente. »

**Principe fondamental : un seul backend, une seule base de données, trois interfaces.**

| Composant | Public | Technologie | Dossier |
|---|---|---|---|
| Application mobile | Producteurs, utilisateurs terrain (Android d'abord, iOS ensuite) | React Native + Expo + TypeScript | `apps/mobile` |
| Application web utilisateurs | Acheteurs pro, grossistes, coopératives, fournisseurs, transporteurs, experts | Next.js + TypeScript | `apps/web` |
| Back-office | Administrateurs et équipes AgriConnect **uniquement** | Next.js + TypeScript | `apps/admin` |
| Backend | — | Java + Spring Boot, monolithe modulaire, API REST | `backend` |
| Service IA | Phase 6 uniquement | Python + FastAPI | `ai-service` (**ne pas créer avant la phase 6**) |

Contexte : développement **en solo**, budget limité → open source, infrastructure légère, simplicité, petites boucles livrables et vérifiables.

---

## 2. Phases et périmètre

La phase et le lot en cours sont indiqués dans `docs/progress.md`. **Ne jamais implémenter une fonctionnalité hors du lot en cours**, même si elle paraît rapide à faire.

| Phase | Contenu |
|---|---|
| 1 | Étude et conception (hors code) |
| 2 | Fondations : monorepo, infra, backend, authentification, rôles/permissions, base de données, squelettes des 3 interfaces, premier back-office |
| 3 | MVP commercial : référentiels, annonces, recherche/filtres, demandes d'achat, négociation, commandes, messagerie, notifications, vérification des utilisateurs, brouillons hors ligne |
| 4 | Pilote terrain : corrections UX, métriques |
| 5 | Extension : exploitations (AgriFarm), coopératives (AgriGroup), transport, paiements via prestataires agréés, prix (AgriPrix), traçabilité |
| 6 | IA (AgriAI), assistance vocale, langues locales, partenariats |

**Interdit sauf décision contraire écrite dans un ADR** : microservices, Kafka, Spark, Kubernetes, blockchain, paiement réel, crédit, IA.

---

## 3. Structure du dépôt

```
AgriConnect/
├── CLAUDE.md
├── skills-lock.json             # verrou des skills installées — ne pas modifier
├── .agents/
│   └── skills/                  # contenu des skills (voir §11) — ne pas modifier
├── .claude/
│   └── skills/                  # liens vers .agents/skills/ — ne pas modifier
├── README.md
├── Makefile
├── .env.example
├── docs/
│   ├── synthese-projet.md       # référence fonctionnelle (ne pas modifier sans demande)
│   ├── progress.md              # journal d'avancement — tenu à jour par toi
│   ├── architecture.md
│   ├── data-model.md
│   ├── api-conventions.md
│   ├── security.md
│   └── adr/                     # Architecture Decision Records (0001-xxx.md, …)
├── backend/                     # Spring Boot
├── apps/
│   ├── mobile/                  # Expo
│   ├── web/                     # Next.js — utilisateurs
│   └── admin/                   # Next.js — back-office
├── packages/
│   ├── api-client/              # client TypeScript généré depuis l'OpenAPI
│   └── shared/                  # constantes, schémas zod, formatage, fichiers i18n
├── infra/
│   ├── docker-compose.yml       # dev : PostGIS, Redis, stockage S3, Mailpit
│   └── docker-compose.prod.yml  # plus tard (lot déploiement)
└── .github/workflows/
```

---

## 4. Stack et conventions techniques

### 4.1 Backend (`backend/`)

- **Versions** : dernière version stable de Spring Boot et version LTS de Java qu'elle supporte. Vérifie les versions au moment de l'initialisation : **ne devine jamais un numéro de version**. Build : Maven (wrapper `./mvnw`).
- **Dépendances** : Spring Web, Spring Security, Spring Data JPA + Hibernate Spatial, Bean Validation, Flyway, driver PostgreSQL, Spring Data Redis, Actuator, springdoc-openapi, Spring Modulith, MapStruct, Bucket4j (rate limiting), AWS SDK v2 S3, Testcontainers, JUnit 5, AssertJ. Firebase Admin SDK seulement au lot notifications.
- **Package racine** : `tg.agriconnect`. Un package par module métier. Chaque module expose une API publique minimale (services, DTO, événements) et garde ses entités et repositories internes. Frontières vérifiées par un test Spring Modulith (`ApplicationModules.of(...).verify()`).
- **Couches d'un module** : `api` (controllers + DTO), `application` (services, cas d'usage), `domain` (entités, règles métier), `infrastructure` (repositories, adaptateurs externes). Pas de logique métier dans les controllers. **Les entités JPA ne sortent jamais d'un controller** : toujours des DTO (records Java).
- **Communication entre modules** : appels aux services publics ou événements applicatifs Spring (`@ApplicationModuleListener`), jamais d'accès direct au repository d'un autre module.
- **Dépendances externes** (SMS, e-mail, stockage, push, paiement) : toujours derrière une interface (port), avec une implémentation `dev`/mock et une implémentation réelle activée par profil.
- **Profils** : `dev`, `test`, `prod`. Toute configuration sensible passe par des variables d'environnement.

| Module | Rôle | Phase |
|---|---|---|
| `common` | erreurs, pagination, audit, base des entités, utilitaires sécurité | 2 |
| `identity` | utilisateurs, inscription, OTP, sessions, rôles, permissions, consentements | 2 |
| `organization` | organisations et membres (gestion complète des coopératives en phase 5) | 2–3 |
| `storage` | fichiers et photos (URL pré-signées, miniatures) | 3 |
| `catalog` | catégories, produits, unités, régions/localités | 3 |
| `marketplace` | annonces, demandes d'achat, recherche | 3 |
| `trade` | offres/négociation, commandes, historique des statuts | 3 |
| `messaging` | conversations, messages | 3 |
| `notification` | notifications in-app, push, SMS, e-mail | 2–3 |
| `moderation` | vérifications, signalements, litiges, évaluations | 3 |
| `admin` | endpoints du back-office, statistiques | 2–3 |
| plus tard | `farm`, `cooperative`, `transport`, `payment`, `pricing`, `traceability`, `academy`, `credit` | 5–6 |

### 4.2 Base de données

- PostgreSQL + PostGIS. Schéma géré **uniquement** par Flyway (`backend/src/main/resources/db/migration`, `V{n}__description.sql`). `spring.jpa.hibernate.ddl-auto=validate`.
- **Ne jamais modifier une migration déjà commitée** : en créer une nouvelle.
- Clés primaires **UUID** générées par l'application (v7 de préférence). Les clients mobiles peuvent fournir l'UUID d'une ressource créée hors ligne.
- Colonnes communes : `id`, `created_at`, `updated_at` (`timestamptz`, UTC), `created_by`, `version` (verrouillage optimiste). Suppression logique (`deleted_at`) pour les contenus utilisateur (annonces, messages).
- Nommage : tables et colonnes en `snake_case` anglais, tables au pluriel (`users`, `listings`).
- **Argent** : FCFA (XOF), entier `BIGINT` (`price_xof`). Jamais de `float`/`double`, pas de décimales.
- **Quantités** : `NUMERIC(14,3)` + `unit_code` + quantité normalisée `quantity_base` (en kg pour les poids) quand la conversion est fiable. Table `units` avec facteur de conversion (nullable si aucune conversion fiable).
- **Géolocalisation** : `geography(Point, 4326)` + index GIST ; référence vers région et localité.
- **Téléphones** au format E.164 (`+228XXXXXXXX`), uniques.
- Index sur toutes les clés étrangères et sur les colonnes de filtre/tri.
- Données de référence (régions, catégories, produits, unités, rôles, permissions) insérées par migrations Flyway versionnées.
- Toute table métier importante a un historique (table `*_status_history` ou `audit_logs`).

### 4.3 API REST

- Préfixe `/api/v1`. Back-office : `/api/v1/admin/**`, réservé aux rôles d'administration.
- JSON en camelCase. Dates en ISO 8601 UTC ; affichage côté client en heure de Lomé (`Africa/Lome`, UTC+0).
- **Erreurs** : RFC 9457 (Problem Details), avec un champ `code` métier stable (ex. `OTP_EXPIRED`, `LISTING_NOT_FOUND`) et les erreurs de validation champ par champ.
- **Pagination** : `?page=&size=&sort=` → `{ items, page, size, totalElements, totalPages }`, `size` max 100.
- **Montants** : FCFA en nombre entier JSON (`"priceXof": 150000`), jamais une chaîne ni un décimal.
- **Quantités** : chaîne décimale, 3 décimales max, avec l'unité (`"quantity": "12.500", "unitCode": "KG"`).
- **Points GPS** : `{ "latitude": 6.1319, "longitude": 1.2228 }` (WGS 84).
- **404 ou 403** : ressource que l'appelant n'a pas le droit de voir → `404` (comme si elle n'existait pas) ; ressource visible mais action interdite (ex. modifier l'annonce publique d'un autre) → `403`.
- **Idempotence** : en-tête `Idempotency-Key` accepté sur les POST sensibles (annonce, offre, commande, message). C'est indispensable pour la synchronisation hors ligne.
- **Contrat** : OpenAPI généré par springdoc, puis client TypeScript généré dans `packages/api-client` (openapi-typescript + openapi-fetch). **Ne jamais écrire à la main un type qui duplique l'API**. Régénérer le client après chaque changement d'API.

### 4.4 Frontends web (`apps/web`, `apps/admin`)

- Next.js (App Router), TypeScript strict, Tailwind CSS, shadcn/ui, TanStack Query, react-hook-form + zod, next-intl (français par défaut).
- **Authentification** : jamais de jeton dans `localStorage`. Les route handlers Next.js servent de BFF et gardent les jetons en cookies `httpOnly`, `Secure`, `SameSite=Strict`.
- `apps/admin` : application distincte, déployée sur son propre sous-domaine, jamais liée depuis `apps/web`. TanStack Table pour les listes, Recharts pour les graphiques.
- Accessibilité : contrastes suffisants, navigation clavier, libellés explicites.

### 4.5 Mobile (`apps/mobile`)

- Expo (SDK stable le plus récent), Expo Router, TypeScript strict, TanStack Query (cache persisté), Zustand (état local léger), react-hook-form + zod, i18next, `expo-secure-store` (jetons), `expo-sqlite` (brouillons et file de synchronisation), `expo-image-manipulator` (compression des photos), `expo-notifications`, FlashList.
- Passer à un *development build* (`expo-dev-client`) dès que des modules natifs l'exigent (notifications push).
- **Cible : Android modeste** (2 Go de RAM, réseau 2G/3G instable). Concrètement :
  - bundle léger, listes virtualisées, pas d'animations lourdes ;
  - photos compressées avant envoi (≤ 1280 px, JPEG ~0,7), miniatures dans les listes ;
  - **supprimer les métadonnées EXIF (dont le GPS) des photos avant envoi** ;
  - zones tactiles ≥ 48 dp, textes lisibles, respect de la taille de police système ;
  - icônes toujours accompagnées d'un libellé, parcours courts, formulaires découpés en étapes ;
  - états vides, de chargement, d'erreur et hors ligne toujours gérés.
- **Hors ligne** : consulter les données déjà chargées, préparer des annonces en brouillon, enregistrer certaines saisies, puis une file d'attente (outbox) synchronisée au retour du réseau avec `Idempotency-Key` et UUID générés côté client. **Une commande, une réservation de stock ou un paiement n'est jamais confirmé localement** : seulement après la réponse du serveur.

### 4.6 Packages partagés

- `packages/api-client` : client généré et fonctions d'appel typées.
- `packages/shared` : constantes, schémas zod réutilisables, formatage FCFA, numéros +228 et dates, fichiers de traduction.
- **Langues** : français maintenant. Structure prête pour l'Ewe (`ee`) et le Kabyè (`kbp`), **sans traduction inventée** : les clés non traduites retombent sur le français.

### 4.7 Outillage

- pnpm workspaces + Turborepo pour le JS/TS. Si Expo pose problème avec pnpm, utiliser `node-linker=hoisted` dans `.npmrc` et documenter le choix dans un ADR.
- ESLint + Prettier (JS/TS), Spotless ou équivalent (Java).
- `infra/docker-compose.yml` pour le développement : PostgreSQL+PostGIS, Redis, stockage compatible S3, Mailpit. Pour le stockage S3 : MinIO si son image communautaire est toujours maintenue, sinon une alternative maintenue (SeaweedFS, Garage). Vérifie avant de choisir. Le backend et les fronts tournent en local hors Docker pendant le développement.
- `Makefile` racine : `up`, `down`, `logs`, `backend`, `web`, `admin`, `mobile`, `test`, `lint`, `gen-api`.
- CI GitHub Actions : build + tests backend, lint + typecheck + tests JS, contrôle que le client API est à jour, scans de sécurité (gitleaks, Trivy en mode fs, audit des dépendances).

---

## 5. Sécurité (non négociable)

Références : OWASP ASVS niveau 2, OWASP API Security Top 10.

- **Mots de passe** : Argon2id (ou bcrypt coût ≥ 12). Politique raisonnable : longueur minimale, pas de règles absurdes.
- **OTP** : 6 chiffres via `SecureRandom`, stocké **haché** dans Redis (TTL 5 min), 5 tentatives max, délai de renvoi de 60 s, limites par numéro et par IP, comparaison en temps constant. En `dev`, l'OTP est écrit dans les logs (fournisseur `console`) ; **jamais en `prod`**.
- **Jetons** : access token JWT court (15 min) ; refresh token opaque, haché en base, avec **rotation à chaque usage et détection de réutilisation** (révocation de toute la famille). Sessions par appareil, révocables. Déconnexion = révocation.
- **Back-office** : authentification séparée, **MFA TOTP obligatoire** pour tout compte admin, sessions courtes, aucune auto-inscription. Le premier super-admin est créé au démarrage depuis des variables d'environnement (de façon idempotente).
- **Autorisation** : RBAC (rôles → permissions `ressource:action`) vérifié côté serveur sur chaque endpoint (`@PreAuthorize`), **plus un contrôle de propriété sur chaque ressource** (anti-IDOR/BOLA). Ne jamais faire confiance à un rôle, un id d'utilisateur ou un prix envoyé par le client.
- **Entrées** : validation systématique (Bean Validation côté serveur, zod côté client), requêtes paramétrées uniquement (JPA/Criteria), jamais de concaténation SQL.
- **Fichiers** : upload par URL pré-signée, type MIME réel et taille vérifiés côté serveur, noms générés, bucket privé, lecture par URL signée à durée courte. Documents de vérification d'identité dans un bucket séparé à accès restreint.
- **Rate limiting** (Bucket4j + Redis) sur l'authentification, l'OTP, la création de contenu et la messagerie.
- **En-têtes** : CSP, HSTS, `X-Content-Type-Options`, `frame-ancestors`. CORS restreint aux origines configurées.
- **Audit** (`audit_logs`) : connexions et échecs, changements de rôles, suspensions, vérifications, modération, toute action admin (qui, quoi, quand, IP, avant/après).
- **Logs** : jamais d'OTP, de mot de passe, de jeton ni de numéro complet en clair en production.
- **Secrets** : uniquement par variables d'environnement. `.env.example` versionné, `.env` ignoré. Aucun secret dans le code ni dans l'historique Git.
- **Données personnelles** : collecte minimale, consentement explicite et traçable pour tout partage (ex. partenaire financier), export et suppression du compte possibles, données transmises aux partenaires uniquement agrégées et anonymisées.
- Actuator : seul `/actuator/health` est public.

---

## 6. Règles métier transversales

- Un utilisateur peut avoir **plusieurs rôles** (ex. producteur et acheteur).
- Rôles utilisateurs : `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER`, `COOPERATIVE_MANAGER`, `EXPERT`, `FINANCIAL_PARTNER`. Rôles internes : `SUPER_ADMIN`, `ADMIN`, `MODERATOR`, `SUPPORT`.
- Statut de compte (`ACTIVE`, `SUSPENDED`, `DELETED`) distinct du statut de vérification (`UNVERIFIED`, `PENDING`, `VERIFIED`, `REJECTED`).
- **Trois types de prix à ne jamais mélanger** : prix observé sur les marchés (AgriPrix, phase 5), prix demandé (annonce), prix réellement obtenu (commande finalisée).
- Une déclaration (production, traçabilité) n'est **jamais** présentée comme une certification officielle.
- AgriConnect **ne détient pas de fonds** et **n'est pas un établissement de crédit**. Les paiements passent par des prestataires autorisés (phase 5). En MVP, le paiement se fait hors plateforme et il est seulement déclaré puis confirmé par les parties.
- Résultats d'IA (phase 6) : toujours afficher leurs limites et leur niveau de confiance. Les recommandations phytosanitaires sont encadrées par des experts.

---

## 7. Façon de travailler

1. **Début de session** : lire `CLAUDE.md`, `docs/progress.md` et les documents concernés par le lot, puis repérer les skills utiles au lot (§11).
2. **Plan d'abord** : pour toute tâche touchant plus d'un fichier, présenter un plan (fichiers créés/modifiés, migrations, endpoints, écrans, tests, commandes de vérification) et **attendre ma validation**.
3. **Petites étapes** : après chaque étape, compiler, lancer les tests, le lint et le typecheck. **Ne jamais déclarer une tâche terminée si quelque chose est rouge**, et ne jamais désactiver un test pour le faire passer.
4. **Commits** : un commit par étape verte, en Conventional Commits (`feat(identity): ...`, `fix(...)`, `chore(...)`), petits et cohérents. Pas de `git push` sans demande explicite.
5. **Fonctionnalité verticale complète** : migration → domaine → service → endpoint → tests → OpenAPI → client TS régénéré → écran(s) → textes i18n → documentation.
6. **Décision non couverte par ce fichier** : présenter 2 ou 3 options avec leurs compromis, recommander, puis écrire un ADR dans `docs/adr/` après validation.
7. **Ne jamais inventer** : clés API, URL ou contrats de prestataires (SMS, paiement, mobile money), données officielles (prix, statistiques, découpage administratif détaillé), versions de bibliothèques. Utiliser une abstraction + un mock et marquer `TODO(verify)`.
8. **Fin de session** : mettre à jour `docs/progress.md` (fait, reste à faire, problèmes connus, prochaine étape) et donner les commandes pour tester ce qui a été livré.
9. Si une de mes instructions contredit ce fichier, me le signaler **avant** d'agir.
10. **Simplicité** : pas d'abstraction « pour plus tard », pas de nouvelle dépendance sans justification.
11. **Langue** : code, identifiants et messages de commit en anglais. Interface, documentation et échanges avec moi en français.
12. **Branches et PR** : une branche par lot, créée depuis `main` à jour. Le lot se termine par une PR vers `main`, fusionnée seulement quand la CI est verte. Une fois la PR fusionnée, plus aucun commit sur cette branche : tout correctif va sur une nouvelle branche.
13. **Journal avant la PR** : avant d'ouvrir la PR d'un lot, le dernier commit met `docs/progress.md` à jour avec le numéro de la PR et l'état « terminé, fusion après CI verte », pour que `main` soit exact dès la fusion.

---

## 8. Definition of Done

- [ ] Compile ; tests unitaires et d'intégration (Testcontainers) verts
- [ ] Règles d'autorisation testées (accès refusé à un autre utilisateur et à un rôle non autorisé)
- [ ] Entrées validées ; erreurs au format Problem Details avec code métier
- [ ] OpenAPI à jour, client TS régénéré
- [ ] Interface en français via i18n ; états vide, chargement, erreur et hors ligne gérés
- [ ] Lint et typecheck OK
- [ ] `docs/progress.md` mis à jour

---

## 9. Données de référence initiales

- **Régions du Togo** : Maritime, Plateaux, Centrale, Kara, Savanes. Préfectures et localités : à importer depuis une source officielle fournie plus tard, **ne pas les inventer** (`TODO(verify)`).
- **Catégories et produits** (liste initiale modifiable par l'admin) :
  - Céréales : maïs, sorgho, mil, riz, fonio
  - Légumineuses et oléagineux : soja, niébé, arachide, sésame
  - Racines et tubercules : manioc, igname, patate douce, taro
  - Cultures de rente : café, cacao, coton, anacarde, karité
  - Fruits : ananas, mangue, banane, agrumes
  - Légumes : tomate, piment, oignon, gombo, légumes feuilles
  - Produits transformés : gari, tapioca, farines
- **Unités** : kg, tonne, sac de 50 kg, sac de 100 kg, bassine, tas, unité, litre. Une unité sans conversion fiable vers le kg n'a pas de `quantity_base`.

---

## 10. Commandes utiles

Prérequis : Docker, JDK 25 (le Makefile utilise `JAVA_HOME` s'il est défini, sinon `/usr/lib/jvm/java-25-openjdk` ou `~/.local/share/jdks/jdk-25*`), Node 26 (`.nvmrc`), pnpm (version fixée dans `package.json`). Première fois : `cp .env.example .env && pnpm install`.

| Commande | Effet |
|---|---|
| `make help` | Liste des cibles |
| `make up` / `make down` / `make logs` | Infra de dev (PostGIS, Redis, SeaweedFS S3, Mailpit) ; `up` attend les healthchecks |
| `make backend` | Backend en profil `dev` : http://localhost:8080, Swagger http://localhost:8080/swagger-ui.html |
| `make web` / `make admin` | http://localhost:3000 / http://localhost:3001 (page `/status`) |
| `make mobile` | Expo (QR code pour Expo Go, même Wi-Fi ; URL de l'API déduite de l'hôte Metro ou `EXPO_PUBLIC_API_URL`) |
| `make test` | `./mvnw verify` (Testcontainers, Docker requis) + `pnpm test` |
| `make lint` | Spotless check + ESLint + typecheck + Prettier |
| `make format` | Spotless apply + Prettier |
| `make gen-api` | Exporte l'OpenAPI (`OpenApiExportTest`) puis régénère `packages/api-client` — à lancer après tout changement d'API et à committer |
| `pnpm --filter @agriconnect/<app> <script>` | Script d'un seul paquet JS |
| Mailpit | http://localhost:8025 |

---

## 11. Skills du projet

Les skills sont installées dans `.agents/skills/`, avec des liens dans `.claude/skills/` et un fichier de verrouillage `skills-lock.json`. Elles font partie de l'outillage du projet.

- **Inventaire au lot 1** : pour chaque skill, relève son nom, son rôle (d'après sa description), les lots concernés, les scripts fournis et ses `allowed-tools`. Remplis le tableau ci-dessous et signale-moi toute skill qui demande un accès large (shell, réseau, secrets) ou qui exécute des scripts.
- **Utilisation** : avant une tâche couverte par une skill, charge-la et suis ses instructions.
- **Conflit** : si une skill contredit ce fichier, CLAUDE.md l'emporte. Signale-moi le conflit.
- **Ne modifie pas** une skill sans demande explicite.
- **Scripts** : ne lance jamais un script fourni par une skill sans l'avoir lu. Signale tout script qui accède au réseau, à des secrets ou à des fichiers hors du dépôt.
- **Git** : `.agents/`, `.claude/skills/`, `skills-lock.json` et `.claude/settings.json` sont versionnés ; `.claude/settings.local.json` est ignoré. Ne jamais déplacer, renommer ni supprimer ces fichiers, même pour « ranger » le dépôt.

| Skill | Rôle | Lots concernés | Scripts / accès | Remarques |
|---|---|---|---|---|
| springboot-best-practices | Patterns Spring Boot 4 / Java 25 | 1–11 | exemples .java seulement |  |
| clean-architecture | Couches, ports/adaptateurs | 1–3 | aucun | frontières des modules |
| api-design-principles | Conception REST | 1–3 | `assets/rest-api-template.py` (gabarit, non exécuté) | |
| postgres-best-practices | Schéma, index, migrations | 1–3+ | aucun | |
| database-design | Conception BD | 2–3 | `scripts/schema_validator.py` (local) | |
| database-optimization | Tuning des requêtes | 6+ | aucun | |
| docker-best-practices | Dockerfile / Compose | 1, 11 | aucun | utilisée pour docker-compose |
| devops | Cloudflare, GCP, K8s, Docker | 11 | **`cloudflare_deploy.py` (réseau + jetons API Cloudflare via .env)**, `docker_optimize.py` | ⚠️ accès réseau + secrets ; K8s interdit (§2) : usage limité à Docker |
| ci-cd | CI/CD **.NET** | — | aucun | ⚠️ hors stack ; seuls les principes GitHub Actions s'appliquent |
| secrets-management | Secrets en CI | 1, 11 | aucun | gitleaks, .env |
| dependency-audit | Audit des dépendances | 1, 11 | aucun | |
| owasp-security | Codage sécurisé OWASP | 1–11 | aucun | en-têtes, Security |
| owasp-security-audit | Audit ASVS/MASVS | 11 | **`scripts/quick_scan.py`** (scan local ; `references/owasp-urls.json` contient des URL) | lire le script avant tout usage |
| cybersecurity | Pentest, SAST OSS | 11 | références seulement | Dossier réel versionné dans `.claude/skills/cybersecurity/` (pas de lien vers `.agents/skills/`, absente de `.agents/skills/` mais listée dans skills-lock.json) : **conservé tel quel par décision du propriétaire**, ne pas transformer en lien |
| api-security-testing | Pentest API avec Strix | 11 | **outil externe Strix (agents autonomes, exploitation réelle, réseau, clé LLM)** | ⚠️ accès large : uniquement sur un environnement de test, avec accord explicite |
| threat-modeling | Modèle de menaces / DFD | 1–2, 11 | aucun | |
| caching-strategies | Cache multi-niveaux | 5 | aucun ; `allowed-tools: Read,Write,Edit,Grep,Glob` | |
| query-caching-strategies | Cache de requêtes | 5 | `scripts/validate-schema.sh` | à lire avant usage |
| performance-optimization | Performance | 4, 11 | aucun | |
| vercel-react-best-practices | React/Next performance | 1, 3–4 | aucun | utilisée pour web et admin |
| frontend-design | Direction visuelle | 4 | aucun | |
| ui-ux-pro-max | UI/UX + données design | 4 | **scripts Python (search, design_system…)**, données locales | à lire avant usage |
| web-design-guidelines | Revue UI | 3–4 | aucun | |
| accessibility | WCAG 2.2 | 3–4 | aucun | |
| core-web-vitals | LCP / INP / CLS | 11 | aucun | |
| webapp-testing | Playwright | 3, 11 | **`with_server.py` (lance des serveurs via subprocess)** | à lire avant usage |
| unit-testing | Jest / Vitest | 1+ | aucun | tests de packages/shared |
| test-driven-development | TDD | 2+ | aucun | |
| systematic-debugging | Débogage méthodique | tous | `find-polluter.sh` (local) | |
| verification-before-completion | Preuves avant « terminé » | tous | aucun | avant chaque commit |
| writing-plans | Rédaction de plans | tous | aucun |  |
| brainstorming | Exploration créative | 4 | **serveur HTTP local Node** (`server.cjs`, 127.0.0.1 par défaut) | ⚠️ ouvre un port local |
| code-review | Revue Standards + Spec | tous | `agents/openai.yaml` | |
| django-best-practices | Django | — | `allowed-tools: Bash(python:*) Bash(pip:*)` | ⚠️ hors stack ; shell large |
| fastapi | FastAPI | 6 | aucun | seulement à la phase 6 |

**Points signalés (inventaire du 2026-11-27)** : `cybersecurity` reste un dossier réel dans `.claude/skills/` (décision du 2026-11-28) ; `ci-cd` (.NET) et `django-best-practices` sont hors stack ; `devops`, `api-security-testing`, `brainstorming`, `django-best-practices` demandent un accès large (réseau, secrets, shell ou serveur local).
