# Modèle de données — AgriConnect Togo

> Schéma géré **uniquement** par Flyway : `backend/src/main/resources/db/migration/V{n}__description.sql`. Une migration commitée n'est jamais modifiée : on en crée une nouvelle. Règles complètes : [`CLAUDE.md`](../CLAUDE.md) §4.2.

## Conventions

| Sujet             | Règle                                                                                                                                      |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Nommage           | Tables et colonnes en `snake_case` anglais, tables au pluriel (`users`, `listings`)                                                        |
| Clé primaire      | `id uuid`, UUID v7 généré par l'application (`UuidV7`) ou fourni par le client mobile                                                      |
| Colonnes communes | `created_at timestamptz`, `updated_at timestamptz` (UTC), `created_by uuid`, `version bigint` (verrouillage optimiste) — voir `BaseEntity` |
| Suppression       | Logique (`deleted_at timestamptz`) pour les contenus utilisateur (annonces, messages)                                                      |
| Argent            | FCFA en entier `BIGINT`, colonne suffixée `_xof` (`price_xof`)                                                                             |
| Quantités         | `NUMERIC(14,3)` + `unit_code`, et `quantity_base` (kg) quand la conversion est fiable                                                      |
| Géolocalisation   | `geography(Point, 4326)` + index GIST, plus une référence vers la région et la localité                                                    |
| Téléphones        | E.164 (`+228XXXXXXXX`), uniques                                                                                                            |
| Index             | Sur toutes les clés étrangères et les colonnes de filtre ou de tri                                                                         |
| Historique        | `*_status_history` ou `audit_logs` pour toute table métier importante                                                                      |
| Référentiels      | Régions, catégories, produits, unités, rôles et permissions insérés par migrations versionnées                                             |

## Migrations

| Version | Description                                                                                                                                                       | Lot |
| ------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- | --- |
| V1      | Extension `postgis`                                                                                                                                               | 1   |
| V2      | Table `audit_logs`                                                                                                                                                | 2   |
| V3      | Schéma `identity` (utilisateurs, rôles, sessions, refresh tokens, consentements)                                                                                  | 2   |
| V4      | Référentiel : 11 rôles, 4 permissions, matrice rôles × permissions                                                                                                | 2   |
| V5      | Période de grâce du refresh token : `device_id`, `replaced_by_id`, `revoked_at` (ADR 0004)                                                                        | 3   |
| V6      | Back-office : sessions admin (`session_type`, `absolute_expires_at`), `must_change_password`, `admin_mfa`, `admin_backup_codes`, `user_status_history` (ADR 0005) | 3   |
| V7      | Permissions du back-office et matrice des rôles internes                                                                                                          | 3   |

## Diagramme

```mermaid
erDiagram
    users ||--o{ user_roles : "a"
    roles ||--o{ user_roles : "attribué"
    roles ||--o{ role_permissions : "donne"
    permissions ||--o{ role_permissions : ""
    users ||--|| user_credentials : "mot de passe"
    users ||--o{ user_sessions : "appareils"
    user_sessions ||--o{ refresh_tokens : "famille"
    users ||--o{ consents : "accepte"
```

`audit_logs` n'a volontairement aucune clé étrangère (voir module `common`).

## Tables par module

### common

**`audit_logs`** — journal d'audit, en ajout seul (aucune ligne modifiée ni supprimée par l'application). Écrit par `AuditLogger` (module `common`), dans sa propre transaction : une action refusée reste journalisée même si la transaction de l'appelant est annulée.

| Colonne        | Type           | Remarque                                                                               |
| -------------- | -------------- | -------------------------------------------------------------------------------------- |
| `id`           | `uuid`         | UUID v7                                                                                |
| `occurred_at`  | `timestamptz`  | UTC                                                                                    |
| `actor_id`     | `uuid`         | auteur ; `NULL` si anonyme. Pas de clé étrangère (survit à la suppression d'un compte) |
| `action`       | `varchar(64)`  | code stable (`AuditAction`), ex. `LOGIN_FAILED`                                        |
| `target_type`  | `varchar(64)`  | type de la ressource visée, avec `target_id` (les deux ou aucun)                       |
| `target_id`    | `uuid`         |                                                                                        |
| `ip_address`   | `inet`         | IP du client (`X-Forwarded-For` derrière le proxy en prod)                             |
| `user_agent`   | `varchar(512)` | tronqué                                                                                |
| `before_state` | `jsonb`        | état avant (jamais de secret)                                                          |
| `after_state`  | `jsonb`        | état après ou détails (jamais de secret ni de numéro complet)                          |

Exception assumée aux colonnes communes : ni `updated_at`, ni `created_by`, ni `version` (ligne jamais modifiée ; `occurred_at` et `actor_id` en tiennent lieu). Index : date, auteur, cible, action.

### identity

| Table                 | Rôle                                                                                                                                                                                                                     |
| --------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `users`               | Téléphone E.164 unique, nom affiché, statut de compte (`ACTIVE`, `SUSPENDED`, `DELETED`), statut de vérification, date de vérification du téléphone, dernière connexion                                                  |
| `user_credentials`    | Empreinte Argon2id du mot de passe (une par utilisateur), séparée de `users` pour ne jamais la charger avec le profil                                                                                                    |
| `roles`               | Référentiel (V4). **Clé primaire = code** (`PRODUCER`…), utilisé tel quel dans le code                                                                                                                                   |
| `permissions`         | Référentiel (V4). **Clé primaire = code** `ressource:action` (vérifié par contrainte), utilisé dans `@PreAuthorize`                                                                                                      |
| `role_permissions`    | Matrice rôles × permissions (voir `docs/security.md`)                                                                                                                                                                    |
| `user_roles`          | Rôles d'un utilisateur (plusieurs possibles), avec date et auteur de l'attribution. Historique des changements dans `audit_logs`                                                                                         |
| `user_sessions`       | Une session par appareil : identifiant d'appareil déclaré (`device_id`, UUID facultatif, ADR 0004), nom de l'appareil, user-agent, IP, dernière utilisation, révocation (date + motif, ensemble ou aucun)                |
| `refresh_tokens`      | Empreinte SHA-256 hexadécimale (unique), expiration, date d'usage, successeur (`replaced_by_id`), révocation par rejeu toléré (`revoked_at`) — rotation, période de grâce et détection de réutilisation (ADR 0003, 0004) |
| `admin_mfa`           | Secret TOTP chiffré (AES-256-GCM) d'un compte interne, date d'enrôlement, dernier pas accepté (anti-rejeu) ; un par compte                                                                                               |
| `admin_backup_codes`  | Codes de secours (Argon2id), date d'usage                                                                                                                                                                                |
| `user_status_history` | Suspensions et réactivations : statut avant/après, motif obligatoire (3–500 caractères), auteur, date                                                                                                                    |
| `consents`            | Type, version du document, date, IP ; un seul consentement actif par utilisateur et par type (index unique partiel)                                                                                                      |

Exception assumée : `roles` et `permissions` ont pour clé leur **code stable** plutôt qu'un UUID. Ce sont des référentiels insérés par migration, et le code est la valeur que le reste du système manipule (jetons, `@PreAuthorize`). Qui peut se donner quel rôle à l'inscription est une règle métier du code (`RoleCode`), pas une donnée.

Les utilisateurs ne sont jamais supprimés physiquement (statut `DELETED`) : les clés étrangères sont en `RESTRICT`.

### organization

_(Lots 2–3.)_

### storage

_(Lot 6.)_

### catalog

_(Lot 5.)_

### marketplace

_(Lots 6–7.)_

### trade

_(Lots 7–8.)_

### messaging

_(Lot 9.)_

### notification

_(Lot 9.)_

### moderation

_(Lot 10.)_
