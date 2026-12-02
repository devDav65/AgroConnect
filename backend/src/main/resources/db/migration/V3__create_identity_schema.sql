-- Module identity : utilisateurs, mots de passe, rôles et permissions (RBAC), sessions par
-- appareil, refresh tokens (rotation + détection de réutilisation, ADR 0003), consentements.
--
-- Les rôles et permissions sont des référentiels insérés par migration (V4) : leur code stable
-- sert de clé primaire (il est utilisé tel quel dans le code, ex. @PreAuthorize("hasAuthority('profile:read')")).

CREATE TABLE roles (
    code       varchar(32) PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE permissions (
    code       varchar(64) PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT permissions_code_ck CHECK (code ~ '^[a-z][a-z-]*:[a-z][a-z-]*$')
);

CREATE TABLE role_permissions (
    role_code       varchar(32) NOT NULL REFERENCES roles (code),
    permission_code varchar(64) NOT NULL REFERENCES permissions (code),
    PRIMARY KEY (role_code, permission_code)
);
CREATE INDEX role_permissions_permission_idx ON role_permissions (permission_code);

CREATE TABLE users (
    id                  uuid         PRIMARY KEY,
    phone_e164          varchar(16)  NOT NULL,
    display_name        varchar(100) NOT NULL,
    account_status      varchar(16)  NOT NULL,
    verification_status varchar(16)  NOT NULL,
    phone_verified_at   timestamptz,
    last_login_at       timestamptz,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    version             bigint       NOT NULL,
    CONSTRAINT users_phone_e164_uk UNIQUE (phone_e164),
    CONSTRAINT users_phone_e164_ck CHECK (phone_e164 ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT users_account_status_ck CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'DELETED')),
    CONSTRAINT users_verification_status_ck
        CHECK (verification_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'REJECTED'))
);
CREATE INDEX users_account_status_idx ON users (account_status);
CREATE INDEX users_verification_status_idx ON users (verification_status);
CREATE INDEX users_created_at_idx ON users (created_at DESC);

-- Rôles d'un utilisateur (plusieurs possibles). L'historique des changements est dans audit_logs.
CREATE TABLE user_roles (
    user_id    uuid        NOT NULL REFERENCES users (id),
    role_code  varchar(32) NOT NULL REFERENCES roles (code),
    granted_at timestamptz NOT NULL,
    granted_by uuid,
    PRIMARY KEY (user_id, role_code)
);
CREATE INDEX user_roles_role_idx ON user_roles (role_code);

-- Mot de passe (Argon2id) à part de users : l'empreinte n'est jamais chargée avec le profil.
CREATE TABLE user_credentials (
    id                  uuid         PRIMARY KEY,
    user_id             uuid         NOT NULL REFERENCES users (id),
    password_hash       varchar(255) NOT NULL,
    password_changed_at timestamptz  NOT NULL,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    version             bigint       NOT NULL,
    CONSTRAINT user_credentials_user_uk UNIQUE (user_id)
);

-- Une session par appareil. Elle porte la famille de refresh tokens : la révoquer les invalide tous.
CREATE TABLE user_sessions (
    id            uuid         PRIMARY KEY,
    user_id       uuid         NOT NULL REFERENCES users (id),
    device_name   varchar(100),
    user_agent    varchar(512),
    ip_address    inet,
    last_used_at  timestamptz  NOT NULL,
    revoked_at    timestamptz,
    revoke_reason varchar(32),
    created_at    timestamptz  NOT NULL,
    updated_at    timestamptz  NOT NULL,
    created_by    uuid,
    version       bigint       NOT NULL,
    CONSTRAINT user_sessions_revocation_ck CHECK ((revoked_at IS NULL) = (revoke_reason IS NULL)),
    CONSTRAINT user_sessions_revoke_reason_ck CHECK (revoke_reason IN (
        'LOGOUT', 'REVOKED_BY_USER', 'PASSWORD_CHANGED', 'PASSWORD_RESET', 'TOKEN_REUSE', 'ACCOUNT_SUSPENDED'))
);
CREATE INDEX user_sessions_user_idx ON user_sessions (user_id);
CREATE INDEX user_sessions_user_active_idx ON user_sessions (user_id, last_used_at DESC) WHERE revoked_at IS NULL;

-- Refresh token opaque : seule son empreinte SHA-256 (hexadécimal) est stockée.
-- used_at renseigné = jeton déjà échangé ; s'il revient, c'est une réutilisation.
CREATE TABLE refresh_tokens (
    id         uuid        PRIMARY KEY,
    session_id uuid        NOT NULL REFERENCES user_sessions (id),
    token_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by uuid,
    version    bigint      NOT NULL,
    CONSTRAINT refresh_tokens_token_hash_uk UNIQUE (token_hash),
    CONSTRAINT refresh_tokens_token_hash_ck CHECK (token_hash ~ '^[0-9a-f]{64}$')
);
CREATE INDEX refresh_tokens_session_idx ON refresh_tokens (session_id);
CREATE INDEX refresh_tokens_expires_at_idx ON refresh_tokens (expires_at);

-- Consentements explicites et traçables (CGU à l'inscription ; partages avec des tiers plus tard).
CREATE TABLE consents (
    id               uuid        PRIMARY KEY,
    user_id          uuid        NOT NULL REFERENCES users (id),
    consent_type     varchar(48) NOT NULL,
    document_version varchar(32) NOT NULL,
    granted_at       timestamptz NOT NULL,
    revoked_at       timestamptz,
    ip_address       inet,
    created_at       timestamptz NOT NULL,
    updated_at       timestamptz NOT NULL,
    created_by       uuid,
    version          bigint      NOT NULL,
    CONSTRAINT consents_type_ck CHECK (consent_type IN ('TERMS_OF_SERVICE'))
);
CREATE INDEX consents_user_idx ON consents (user_id);
CREATE UNIQUE INDEX consents_user_type_active_uk ON consents (user_id, consent_type) WHERE revoked_at IS NULL;
