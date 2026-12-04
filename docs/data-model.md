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

_(Lot 6, migration V11, [ADR 0007](adr/0007-photos-lecture-publique-et-localisation-des-annonces.md).)_

| Table   | Contenu                                                                                                                                                                                                                        |
| ------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `media` | UUID, `owner_id` (FK `users`, indexée), `status` (`PENDING` / `READY`), type et taille déclarés, dimensions et tailles après réencodage, `confirmed_at`, colonnes communes. Index partiel sur les `PENDING` (purge après 24 h) |

- Objets S3 dérivés de l'identifiant, jamais d'un nom fourni par le client : `uploads/{id}` (fichier envoyé, supprimé après traitement), `media/{id}/display.jpg`, `media/{id}/thumbnail.jpg`.

| Table               | Contenu                                                                                                                                                                                                                                                                                           |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `private_documents` | _(Lot 10a, V18, [ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md).)_ Photos de pièces d'identité, **bucket séparé** (`S3_PRIVATE_BUCKET`) : `owner_id`, `status` (`PENDING` / `READY` / `PURGED`), type et taille déclarés, dimensions, `confirmed_at`, `purged_at` |

- Objets du bucket privé : `identity-uploads/{id}` (envoi, supprimé après réencodage sans métadonnées), `identity/{id}.jpg`. Purge : objets supprimés, la ligne reste (`PURGED`).

### catalog

_(Lot 5, migrations V8 à V10, [ADR 0006](adr/0006-referentiels-geographiques-et-libelles-multilingues.md).)_

| Table        | Contenu                                                                                                                                                                                                                                                                                           |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `regions`    | Clé = code stable (`MARITIME`, `PLATEAUX`, `CENTRALE`, `KARA`, `SAVANES`), `name_fr`/`name_ee`/`name_kbp`, ordre. Données officielles insérées par migration, **lecture seule**                                                                                                                   |
| `units`      | Clé = code stable (`KG`, `TONNE`, `BAG_50KG`, `BAG_100KG`, `BASIN`, `HEAP`, `PIECE`, `LITRE`), libellés, `kg_factor NUMERIC(14,3)` **nullable** et **immuable** (kg = 1, tonne = 1000, sacs = 50/100 ; bassine, tas, unité, litre : aucune conversion fiable), ordre, `active`, colonnes communes |
| `categories` | UUID, `code` unique immuable, libellés, ordre, `active`, colonnes communes                                                                                                                                                                                                                        |
| `products`   | UUID, `category_id` (FK indexée), `code` unique immuable, libellés, ordre, `active`, colonnes communes                                                                                                                                                                                            |

- Les annonces (lot 6) référencent `products.id`, `units.code` (`unit_code`) et `regions.code`.
- Aucune suppression : `active = false`. Un produit actif appartient à une catégorie active ; le catalogue public exclut les produits d'une catégorie désactivée.
- Libellés : `name_fr` obligatoire, `name_ee` et `name_kbp` facultatifs, aucune traduction inventée.
- **Pas de préfectures ni de localités** (`TODO(verify)`) : table `localities` créée à l'import d'une source officielle.
- Historique : chaque modification du back-office est dans `audit_logs` (`CATEGORY_*`, `PRODUCT_*`, `UNIT_*`, avant/après ; pour une unité, le code figure dans l'état faute d'UUID).

### marketplace

_(Lot 6, migrations V12 et V13 ; lot 7, V14.)_

| Table                    | Contenu                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| ------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `listings`               | UUID (fourni par le client hors ligne ou généré), `seller_id`, `product_id`, `description`, `quantity NUMERIC(14,3)`, `unit_code`, `quantity_base NUMERIC(20,3)` (kg, NULL sans conversion fiable), `price_xof BIGINT` (prix **demandé** par unité), `negotiable`, `available_from`/`available_until`, `region_code`, `locality`, `location geography(Point,4326)` (GIST), `status`, `published_at`, `expires_at`, `deleted_at`, colonnes communes |
| `listing_photos`         | `(listing_id, position)` → `media_id` ; 1 à 5 photos ; `media_id` unique (contrainte différée, pour réordonner)                                                                                                                                                                                                                                                                                                                                    |
| `listing_status_history` | De quel statut vers lequel, par qui (NULL : expiration automatique), quand ; `DELETED` pour la suppression logique                                                                                                                                                                                                                                                                                                                                 |

- Index : clés étrangères, index partiels des annonces publiées (date, prix, quantité en kg), index d'expiration, GIST sur `location`, GIN trigrammes sur le texte propre à l'annonce (`f_unaccent(lower(description || locality))`).
- V13 : extensions `unaccent` et `pg_trgm` (prévues au V1) ; `f_unaccent(text)`, enveloppe `IMMUTABLE` d'`unaccent` à dictionnaire fixe.
- Expiration : tâche planifiée (toutes les 15 min) qui passe en `EXPIRED` les annonces publiées ou en pause dont `expires_at` est dépassé (fin du jour `available_until`, ou 60 jours sans date de fin).
- **Demandes d'achat** (lot 7, V14, [ADR 0009](adr/0009-demandes-d-achat.md)) :
  - `purchase_requests` : UUID (fourni par le client ou généré), `kind` (`TARGETED` vers le vendeur d'une annonce, `OPEN` pour un besoin visible des producteurs), `buyer_id`, `listing_id` et `seller_id` (demande ciblée seulement), `product_id`, `quantity NUMERIC(14,3)`, `unit_code`, `quantity_base` (kg, NULL sans conversion fiable), `proposed_price_xof BIGINT` (prix **proposé** par l'acheteur, facultatif, distinct du prix demandé de l'annonce), `needed_by`, `region_code` (obligatoire pour un besoin), `message` (500), `status`, `expires_at`, colonnes communes. Contraintes `CHECK` sur la forme (ciblée ou ouverte), acheteur ≠ vendeur, quantités et prix positifs.
  - Index : clés étrangères, besoins ouverts récents (partiel), expiration (partiel), **unicité d'une demande `PENDING` par acheteur et annonce** (index unique partiel).
  - `purchase_request_status_history` : de quel statut vers lequel, par qui (NULL : expiration), quand.
  - Expiration planifiée (15 min) : fin du jour `needed_by`, sinon 30 jours.
  - Permissions : `purchase-request:create` (BUYER), `purchase-request:respond` (PRODUCER).

### trade

_(Lot 8a, migration V15, [ADR 0010](adr/0010-negociation-et-commandes.md).)_

| Table                  | Contenu                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| ---------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `negotiations`         | UUID (fourni par le client ou généré), `purchase_request_id`, `listing_id`, `buyer_id`, `seller_id`, `product_id`, `unit_code` (unité de l'annonce), `status` (`OPEN`, `AGREED`, `BROKEN`, `EXPIRED`), `last_offer_id`, `last_offer_by`, `offer_count`, `expires_at` (14 jours après la dernière offre), `ended_at`, `ended_by` (NULL : expiration), colonnes communes. **Unique `(purchase_request_id, listing_id)`** ; acheteur ≠ vendeur ; `ended_at` renseigné si et seulement si le statut n'est plus `OPEN` |
| `offers`               | Immuables : `negotiation_id`, `sequence` (unique par négociation), `author_id`, `quantity NUMERIC(14,3)`, `quantity_base` (kg), `unit_price_xof BIGINT` (prix **proposé**), `delivery_date`, `note` (300), `created_at`. Servent d'historique de la négociation                                                                                                                                                                                                                                                   |
| `orders`               | `negotiation_id` et `offer_id` (uniques), `listing_id`, `buyer_id`, `seller_id`, `product_id`, `quantity`, `unit_code`, `quantity_base`, `unit_price_xof` et `total_xof` (prix **obtenu**), `delivery_date`, `status` (`CONFIRMED`, `DELIVERED`, `RECEIVED`, `COMPLETED`, `CANCELLED`), `payment_status` (`NONE`, `DECLARED`, `CONFIRMED`), `cancel_reason` (300, obligatoire si annulée), `cancelled_by`, colonnes communes                                                                                      |
| `order_status_history` | `order_id`, `event` (`CONFIRMED`, `DELIVERED`, `RECEIVED`, `PAYMENT_DECLARED`, `PAYMENT_CONFIRMED`, `CANCELLED`), `status` et `payment_status` après l'événement, `changed_by`, `changed_at`                                                                                                                                                                                                                                                                                                                      |

- `listings.sold_out` (V15) : annonce clôturée parce que les commandes ont épuisé sa quantité (`quantity = 0` autorisé dans ce seul cas). Une annulation rend la quantité et republie l'annonce si elle n'est pas échue.
- Réservation du stock : verrou `SELECT … FOR UPDATE` sur l'annonce dans la transaction d'acceptation (pas de survente). Les changements de statut de l'annonce dus aux commandes sont tracés dans `listing_status_history`.
- Index : clés étrangères, expiration des négociations ouvertes (partiel), commandes par acheteur et par vendeur.
- Expiration planifiée (15 min) des négociations sans offre depuis 14 jours.
- Permissions : `negotiation:write` et `order:write` (PRODUCER et BUYER).

### messaging

_(Lot 9a, migration V16, [ADR 0011](adr/0011-messagerie-et-notifications.md).)_

| Table                       | Contenu                                                                                                                                                                                                                                                    |
| --------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `conversations`             | `purchase_request_id`, `buyer_id`, `seller_id`, `product_id`, `last_message_at`, colonnes communes. **Unique `(purchase_request_id, seller_id)`** ; acheteur ≠ vendeur                                                                                     |
| `conversation_participants` | Clé `(conversation_id, user_id)`, `last_read_at` (accusé de lecture, ne recule jamais). Deux lignes par conversation                                                                                                                                       |
| `messages`                  | `conversation_id`, `author_id`, `body varchar(1000)` (non vide), `deleted_at` (suppression logique par l'auteur : le texte n'est plus renvoyé), `hidden_at` (masqué par la modération, V19), colonnes communes. Index `(conversation_id, created_at DESC)` |

- Demande ciblée : conversation entre l'acheteur et le vendeur de l'annonce ; besoin ouvert : entre l'acheteur et chaque producteur qui y a ouvert une négociation.
- Permission : `message:write` (BUYER et PRODUCER).

### notification

_(Lot 9a, migration V17, [ADR 0011](adr/0011-messagerie-et-notifications.md).)_

| Table                                            | Contenu                                                                                                                                                                                                                                                                                                                                                                                  |
| ------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `notifications`                                  | `recipient_id`, `type` (12 types au lot 9a : demande reçue, acceptée, refusée ; offre reçue ; négociation conclue, rompue ; commande livrée, reçue, paiement déclaré, confirmé, annulée ; message reçu ; 7 de plus au lot 10a, voir moderation), `subject_type` et `subject_id` (écran à ouvrir), `product_code` et `actor_name` (recopiés), `occurrences`, `read_at`, colonnes communes |
| `event_publication`, `event_publication_archive` | Registre d'événements de Spring Modulith 2.2 (schéma officiel « v2 » PostgreSQL)                                                                                                                                                                                                                                                                                                         |

- Index unique partiel : **une seule notification `MESSAGE_RECEIVED` non lue par conversation** et destinataire (`occurrences` compte les messages regroupés).
- Index : `(recipient_id, updated_at DESC)`, non lues (partiel), `created_at` (purge quotidienne des notifications de plus de 90 jours).

### moderation

_(Lot 10a, migrations V18 à V20, [ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md).)_

| Table                    | Contenu                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `identity_verifications` | `user_id`, `status` (`PENDING` / `APPROVED` / `REJECTED`), `front_document_id`, `back_document_id` (FK `private_documents`), `consent_version` et `consented_at` (consentement explicite), `decided_at`, `decided_by`, `rejection_reason` (≤ 300), `documents_purged_at`. **Une seule demande `PENDING` par compte** (index unique partiel). Historique des décisions d'un compte                                                                                             |
| `reports`                | `reporter_id`, `target_type` (`LISTING`, `PURCHASE_REQUEST`, `MESSAGE`, `USER`), `target_id`, `reported_user_id`, `reason` (`FRAUD`, `PROHIBITED`, `WRONG_INFO`, `SPAM`, `ABUSE`, `OTHER`), `comment` (≤ 500), `status` (`OPEN` / `DISMISSED` / `ACTIONED`), `resolution` (`NONE`, `LISTING_REMOVED`, `MESSAGE_HIDDEN`, `USER_SUSPENDED`), `resolution_note`, `resolved_at`, `resolved_by`. **Un seul signalement ouvert par auteur et contenu** ; auteur ≠ personne signalée |
| `ratings`                | `order_id`, `rater_id`, `rated_id`, `stars` (1 à 5), `comment` (≤ 300), `order_ended_at`, `published_at` (`NULL` tant que l'évaluation est cachée). **Unique `(order_id, rater_id)`** ; non modifiable                                                                                                                                                                                                                                                                        |
| `disputes`               | `order_id`, `opened_by`, `against_id`, `description` (10 à 1 000), `status` (`OPEN` / `RESOLVED` / `REJECTED`), `conclusion` (obligatoire à la clôture), `closed_at`, `closed_by`. **Un seul litige ouvert par commande**                                                                                                                                                                                                                                                     |

- `listings` (V19) : statut `REMOVED` (retrait définitif par la modération) et `removal_reason` (obligatoire si et seulement si `REMOVED`) ; `listing_status_history` accepte `REMOVED`.
- `notifications` : sujets `ACCOUNT` (V18), `LISTING` (V19), `DISPUTE` (V20) ; types `VERIFICATION_APPROVED`, `VERIFICATION_REJECTED`, `LISTING_REMOVED`, `RATING_RECEIVED`, `RATING_PUBLISHED`, `DISPUTE_OPENED`, `DISPUTE_CLOSED`.
- Tâches planifiées : purge des pièces d'identité 30 jours après la décision (toutes les 6 h) ; publication des évaluations 14 jours après la fin de la commande (toutes les heures) ; purge des envois de pièces abandonnés (24 h).
- Permissions : `verification:request`, `report:create` (tous les rôles utilisateurs) ; `rating:write`, `dispute:write` (PRODUCER, BUYER) ; `verification:review`, `report:review` (SUPER_ADMIN, ADMIN, MODERATOR) ; `dispute:manage` (SUPER_ADMIN, ADMIN, SUPPORT).
