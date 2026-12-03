-- Back-office (lot 3, ADR 0005) : sessions admin, MFA TOTP, mot de passe temporaire,
-- historique des statuts de compte.

-- Sessions : type (utilisateur ou back-office) et durée absolue (sessions admin de 8 h).
ALTER TABLE user_sessions ADD COLUMN session_type varchar(8) NOT NULL DEFAULT 'USER';
ALTER TABLE user_sessions ALTER COLUMN session_type DROP DEFAULT;
ALTER TABLE user_sessions ADD CONSTRAINT user_sessions_session_type_ck CHECK (session_type IN ('USER', 'ADMIN'));
ALTER TABLE user_sessions ADD COLUMN absolute_expires_at timestamptz;
ALTER TABLE user_sessions DROP CONSTRAINT user_sessions_revoke_reason_ck;
ALTER TABLE user_sessions ADD CONSTRAINT user_sessions_revoke_reason_ck CHECK (revoke_reason IN (
    'LOGOUT', 'REVOKED_BY_USER', 'PASSWORD_CHANGED', 'PASSWORD_RESET', 'TOKEN_REUSE', 'ACCOUNT_SUSPENDED',
    'MFA_RESET', 'ROLE_CHANGED'));

-- Mot de passe temporaire d'un admin créé par un SUPER_ADMIN : à changer à la première connexion.
ALTER TABLE user_credentials ADD COLUMN must_change_password boolean NOT NULL DEFAULT false;

-- Secret TOTP chiffré (AES-256-GCM, clé MFA_ENCRYPTION_KEY) : un par compte interne enrôlé.
CREATE TABLE admin_mfa (
    id                uuid        PRIMARY KEY,
    user_id           uuid        NOT NULL REFERENCES users (id),
    secret_ciphertext bytea       NOT NULL,
    enrolled_at       timestamptz NOT NULL,
    -- Dernier pas TOTP accepté (anti-rejeu).
    last_used_step    bigint,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    created_by        uuid,
    version           bigint      NOT NULL,
    CONSTRAINT admin_mfa_user_uk UNIQUE (user_id)
);

-- Codes de secours (Argon2id), à usage unique.
CREATE TABLE admin_backup_codes (
    id         uuid         PRIMARY KEY,
    user_id    uuid         NOT NULL REFERENCES users (id),
    code_hash  varchar(255) NOT NULL,
    used_at    timestamptz,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    version    bigint       NOT NULL
);
CREATE INDEX admin_backup_codes_user_idx ON admin_backup_codes (user_id);

-- Historique des statuts de compte (suspension, réactivation), motif obligatoire.
CREATE TABLE user_status_history (
    id          uuid         PRIMARY KEY,
    user_id     uuid         NOT NULL REFERENCES users (id),
    from_status varchar(16)  NOT NULL,
    to_status   varchar(16)  NOT NULL,
    reason      varchar(500) NOT NULL,
    changed_by  uuid         REFERENCES users (id),
    changed_at  timestamptz  NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    created_by  uuid,
    version     bigint       NOT NULL,
    CONSTRAINT user_status_history_from_ck CHECK (from_status IN ('ACTIVE', 'SUSPENDED', 'DELETED')),
    CONSTRAINT user_status_history_to_ck CHECK (to_status IN ('ACTIVE', 'SUSPENDED', 'DELETED')),
    CONSTRAINT user_status_history_reason_ck CHECK (length(btrim(reason)) >= 3)
);
CREATE INDEX user_status_history_user_idx ON user_status_history (user_id, changed_at DESC);
CREATE INDEX user_status_history_changed_by_idx ON user_status_history (changed_by);

-- Tri de la liste des utilisateurs du back-office par nom. La recherche « contient » (ILIKE) se
-- fait sans index tant que pg_trgm n'est pas introduit (V1 : prévu au lot 6).
CREATE INDEX users_display_name_idx ON users (lower(display_name));
