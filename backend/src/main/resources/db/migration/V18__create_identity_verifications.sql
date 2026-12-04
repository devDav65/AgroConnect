-- Vérification d'identité (lot 10a, ADR 0012).

-- Module storage : documents privés (photos de pièces d'identité) dans un bucket séparé. La ligne
-- reste après la purge des objets (statut PURGED) comme trace.
CREATE TABLE private_documents (
    id                    uuid         PRIMARY KEY,
    owner_id              uuid         NOT NULL REFERENCES users (id),
    status                varchar(16)  NOT NULL,
    declared_content_type varchar(32)  NOT NULL,
    declared_size_bytes   bigint       NOT NULL,
    width                 integer,
    height                integer,
    confirmed_at          timestamptz,
    purged_at             timestamptz,
    created_at            timestamptz  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    created_by            uuid,
    version               bigint       NOT NULL,
    CONSTRAINT private_documents_status_ck CHECK (status IN ('PENDING', 'READY', 'PURGED')),
    CONSTRAINT private_documents_size_ck CHECK (declared_size_bytes > 0)
);
CREATE INDEX private_documents_owner_idx ON private_documents (owner_id);
CREATE INDEX private_documents_pending_idx ON private_documents (created_at) WHERE status = 'PENDING';

-- Module moderation : demandes de vérification ; historique des décisions d'un compte.
CREATE TABLE identity_verifications (
    id                  uuid         PRIMARY KEY,
    user_id             uuid         NOT NULL REFERENCES users (id),
    status              varchar(16)  NOT NULL,
    front_document_id   uuid         NOT NULL REFERENCES private_documents (id),
    back_document_id    uuid         REFERENCES private_documents (id),
    consent_version     varchar(32)  NOT NULL,
    consented_at        timestamptz  NOT NULL,
    decided_at          timestamptz,
    decided_by          uuid         REFERENCES users (id),
    rejection_reason    varchar(300),
    documents_purged_at timestamptz,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    version             bigint       NOT NULL,
    CONSTRAINT identity_verifications_status_ck CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT identity_verifications_decided_ck CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CONSTRAINT identity_verifications_reason_ck CHECK (status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);
CREATE INDEX identity_verifications_user_idx ON identity_verifications (user_id, created_at DESC);
CREATE INDEX identity_verifications_status_idx ON identity_verifications (status, created_at);
CREATE INDEX identity_verifications_front_idx ON identity_verifications (front_document_id);
CREATE INDEX identity_verifications_back_idx ON identity_verifications (back_document_id);
CREATE INDEX identity_verifications_decided_by_idx ON identity_verifications (decided_by);
CREATE INDEX identity_verifications_purge_idx ON identity_verifications (decided_at)
    WHERE decided_at IS NOT NULL AND documents_purged_at IS NULL;
-- Une seule demande en attente par compte.
CREATE UNIQUE INDEX identity_verifications_pending_uk ON identity_verifications (user_id) WHERE status = 'PENDING';

-- Notifications : décision de vérification (sujet ACCOUNT).
ALTER TABLE notifications DROP CONSTRAINT notifications_subject_ck;
ALTER TABLE notifications ADD CONSTRAINT notifications_subject_ck CHECK (subject_type IN
    ('PURCHASE_REQUEST', 'NEGOTIATION', 'ORDER', 'CONVERSATION', 'ACCOUNT'));

INSERT INTO permissions (code) VALUES ('verification:request'), ('verification:review');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('PRODUCER', 'verification:request'),
    ('BUYER', 'verification:request'),
    ('SUPPLIER', 'verification:request'),
    ('TRANSPORTER', 'verification:request'),
    ('COOPERATIVE_MANAGER', 'verification:request'),
    ('EXPERT', 'verification:request'),
    ('FINANCIAL_PARTNER', 'verification:request'),
    ('SUPER_ADMIN', 'verification:review'),
    ('ADMIN', 'verification:review'),
    ('MODERATOR', 'verification:review');
