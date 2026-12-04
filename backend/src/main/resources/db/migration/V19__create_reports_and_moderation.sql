-- Signalements et modération (lot 10a, ADR 0012).

-- Annonce retirée par la modération : statut définitif, motif montré au vendeur.
ALTER TABLE listings DROP CONSTRAINT listings_status_ck;
ALTER TABLE listings ADD CONSTRAINT listings_status_ck
    CHECK (status IN ('PUBLISHED', 'PAUSED', 'CLOSED', 'EXPIRED', 'REMOVED'));
ALTER TABLE listings ADD COLUMN removal_reason varchar(300);
ALTER TABLE listings ADD CONSTRAINT listings_removal_reason_ck CHECK ((status = 'REMOVED') = (removal_reason IS NOT NULL));
ALTER TABLE listing_status_history DROP CONSTRAINT listing_status_history_to_ck;
ALTER TABLE listing_status_history ADD CONSTRAINT listing_status_history_to_ck
    CHECK (to_status IN ('PUBLISHED', 'PAUSED', 'CLOSED', 'EXPIRED', 'DELETED', 'REMOVED'));

-- Message masqué par la modération (distinct de la suppression par l'auteur).
ALTER TABLE messages ADD COLUMN hidden_at timestamptz;

CREATE TABLE reports (
    id               uuid         PRIMARY KEY,
    reporter_id      uuid         NOT NULL REFERENCES users (id),
    target_type      varchar(24)  NOT NULL,
    target_id        uuid         NOT NULL,
    reported_user_id uuid         NOT NULL REFERENCES users (id),
    reason           varchar(16)  NOT NULL,
    comment          varchar(500),
    status           varchar(16)  NOT NULL,
    resolution       varchar(24),
    resolution_note  varchar(500),
    resolved_at      timestamptz,
    resolved_by      uuid         REFERENCES users (id),
    created_at       timestamptz  NOT NULL,
    updated_at       timestamptz  NOT NULL,
    created_by       uuid,
    version          bigint       NOT NULL,
    CONSTRAINT reports_target_ck CHECK (target_type IN ('LISTING', 'PURCHASE_REQUEST', 'MESSAGE', 'USER')),
    CONSTRAINT reports_reason_ck CHECK (reason IN ('FRAUD', 'PROHIBITED', 'WRONG_INFO', 'SPAM', 'ABUSE', 'OTHER')),
    CONSTRAINT reports_status_ck CHECK (status IN ('OPEN', 'DISMISSED', 'ACTIONED')),
    CONSTRAINT reports_resolution_ck CHECK (resolution IS NULL
        OR resolution IN ('NONE', 'LISTING_REMOVED', 'MESSAGE_HIDDEN', 'USER_SUSPENDED')),
    CONSTRAINT reports_resolved_ck CHECK ((status = 'OPEN') = (resolved_at IS NULL)),
    CONSTRAINT reports_not_self_ck CHECK (reporter_id <> reported_user_id)
);
CREATE INDEX reports_queue_idx ON reports (status, created_at);
CREATE INDEX reports_target_idx ON reports (target_type, target_id);
CREATE INDEX reports_reporter_idx ON reports (reporter_id);
CREATE INDEX reports_reported_user_idx ON reports (reported_user_id);
CREATE INDEX reports_resolved_by_idx ON reports (resolved_by);
-- Un seul signalement ouvert par auteur et par contenu.
CREATE UNIQUE INDEX reports_open_uk ON reports (reporter_id, target_type, target_id) WHERE status = 'OPEN';

ALTER TABLE notifications DROP CONSTRAINT notifications_subject_ck;
ALTER TABLE notifications ADD CONSTRAINT notifications_subject_ck CHECK (subject_type IN
    ('PURCHASE_REQUEST', 'NEGOTIATION', 'ORDER', 'CONVERSATION', 'ACCOUNT', 'LISTING'));

INSERT INTO permissions (code) VALUES ('report:create'), ('report:review');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('PRODUCER', 'report:create'),
    ('BUYER', 'report:create'),
    ('SUPPLIER', 'report:create'),
    ('TRANSPORTER', 'report:create'),
    ('COOPERATIVE_MANAGER', 'report:create'),
    ('EXPERT', 'report:create'),
    ('FINANCIAL_PARTNER', 'report:create'),
    ('SUPER_ADMIN', 'report:review'),
    ('ADMIN', 'report:review'),
    ('MODERATOR', 'report:review');
