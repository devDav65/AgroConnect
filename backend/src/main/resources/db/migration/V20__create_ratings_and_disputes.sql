-- Évaluations et litiges (lot 10a, ADR 0012, décisions 5 et 6).

-- Évaluation d'une commande terminée par chaque partie : à l'aveugle, publiée quand les deux
-- parties ont évalué ou 14 jours après la fin de la commande.
CREATE TABLE ratings (
    id             uuid         PRIMARY KEY,
    order_id       uuid         NOT NULL REFERENCES orders (id),
    rater_id       uuid         NOT NULL REFERENCES users (id),
    rated_id       uuid         NOT NULL REFERENCES users (id),
    stars          smallint     NOT NULL,
    comment        varchar(300),
    order_ended_at timestamptz  NOT NULL,
    published_at   timestamptz,
    created_at     timestamptz  NOT NULL,
    updated_at     timestamptz  NOT NULL,
    created_by     uuid,
    version        bigint       NOT NULL,
    CONSTRAINT ratings_stars_ck CHECK (stars BETWEEN 1 AND 5),
    CONSTRAINT ratings_not_self_ck CHECK (rater_id <> rated_id),
    CONSTRAINT ratings_once_uk UNIQUE (order_id, rater_id)
);
CREATE INDEX ratings_rater_idx ON ratings (rater_id);
CREATE INDEX ratings_rated_published_idx ON ratings (rated_id, published_at DESC) WHERE published_at IS NOT NULL;
CREATE INDEX ratings_unpublished_idx ON ratings (order_ended_at) WHERE published_at IS NULL;

-- Litige sur une commande : médiation par le support, jamais de remboursement par la plateforme.
CREATE TABLE disputes (
    id          uuid          PRIMARY KEY,
    order_id    uuid          NOT NULL REFERENCES orders (id),
    opened_by   uuid          NOT NULL REFERENCES users (id),
    against_id  uuid          NOT NULL REFERENCES users (id),
    description varchar(1000) NOT NULL,
    status      varchar(16)   NOT NULL,
    conclusion  varchar(1000),
    closed_at   timestamptz,
    closed_by   uuid          REFERENCES users (id),
    created_at  timestamptz   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    created_by  uuid,
    version     bigint        NOT NULL,
    CONSTRAINT disputes_status_ck CHECK (status IN ('OPEN', 'RESOLVED', 'REJECTED')),
    CONSTRAINT disputes_closed_ck CHECK ((status = 'OPEN') = (closed_at IS NULL)),
    CONSTRAINT disputes_conclusion_ck CHECK (status = 'OPEN' OR conclusion IS NOT NULL),
    CONSTRAINT disputes_description_ck CHECK (length(btrim(description)) >= 10)
);
CREATE INDEX disputes_order_idx ON disputes (order_id);
CREATE INDEX disputes_opened_by_idx ON disputes (opened_by, created_at DESC);
CREATE INDEX disputes_against_idx ON disputes (against_id, created_at DESC);
CREATE INDEX disputes_queue_idx ON disputes (status, created_at);
CREATE INDEX disputes_closed_by_idx ON disputes (closed_by);
-- Un seul litige ouvert par commande.
CREATE UNIQUE INDEX disputes_open_uk ON disputes (order_id) WHERE status = 'OPEN';

ALTER TABLE notifications DROP CONSTRAINT notifications_subject_ck;
ALTER TABLE notifications ADD CONSTRAINT notifications_subject_ck CHECK (subject_type IN
    ('PURCHASE_REQUEST', 'NEGOTIATION', 'ORDER', 'CONVERSATION', 'ACCOUNT', 'LISTING', 'DISPUTE'));

INSERT INTO permissions (code) VALUES ('rating:write'), ('dispute:write'), ('dispute:manage');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('PRODUCER', 'rating:write'),
    ('BUYER', 'rating:write'),
    ('PRODUCER', 'dispute:write'),
    ('BUYER', 'dispute:write'),
    ('SUPER_ADMIN', 'dispute:manage'),
    ('ADMIN', 'dispute:manage'),
    ('SUPPORT', 'dispute:manage');
