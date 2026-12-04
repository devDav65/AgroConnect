-- Module messaging (lot 9a, ADR 0011) : conversations liées à une demande d'achat, entre
-- l'acheteur et un vendeur ; messages texte avec suppression logique ; accusés de lecture.

-- Une conversation par paire (demande, vendeur). last_message_at sert au tri des listes ; il est
-- mis à jour sans verrou optimiste (deux parties peuvent écrire en même temps).
CREATE TABLE conversations (
    id                  uuid         PRIMARY KEY,
    purchase_request_id uuid         NOT NULL REFERENCES purchase_requests (id),
    buyer_id            uuid         NOT NULL REFERENCES users (id),
    seller_id           uuid         NOT NULL REFERENCES users (id),
    product_id          uuid         NOT NULL REFERENCES products (id),
    last_message_at     timestamptz,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    version             bigint       NOT NULL,
    CONSTRAINT conversations_parties_ck CHECK (buyer_id <> seller_id),
    CONSTRAINT conversations_source_uk UNIQUE (purchase_request_id, seller_id)
);
CREATE INDEX conversations_buyer_idx ON conversations (buyer_id);
CREATE INDEX conversations_seller_idx ON conversations (seller_id);
CREATE INDEX conversations_product_idx ON conversations (product_id);

-- Participants : une ligne par partie ; last_read_at = accusé de lecture.
CREATE TABLE conversation_participants (
    conversation_id uuid         NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id         uuid         NOT NULL REFERENCES users (id),
    last_read_at    timestamptz,
    PRIMARY KEY (conversation_id, user_id)
);
CREATE INDEX conversation_participants_user_idx ON conversation_participants (user_id);

CREATE TABLE messages (
    id              uuid          PRIMARY KEY,
    conversation_id uuid          NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    author_id       uuid          NOT NULL REFERENCES users (id),
    body            varchar(1000) NOT NULL,
    deleted_at      timestamptz,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    created_by      uuid,
    version         bigint        NOT NULL,
    CONSTRAINT messages_body_ck CHECK (length(btrim(body)) > 0)
);
CREATE INDEX messages_conversation_idx ON messages (conversation_id, created_at DESC);
CREATE INDEX messages_author_idx ON messages (author_id);

INSERT INTO permissions (code) VALUES ('message:write');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('BUYER', 'message:write'),
    ('PRODUCER', 'message:write');
