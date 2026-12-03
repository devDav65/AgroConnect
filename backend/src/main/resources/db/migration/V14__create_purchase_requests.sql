-- Module marketplace (lot 7, ADR 0009) : demandes d'achat.
-- TARGETED : adressée au vendeur d'une annonce (visible de l'acheteur et du vendeur seulement).
-- OPEN : besoin publié par un acheteur (visible des producteurs).
-- proposed_price_xof : prix PROPOSÉ par l'acheteur (FCFA entier par unité), jamais confondu avec
-- le prix demandé (annonce), observé (AgriPrix) ou obtenu (commande).

CREATE TABLE purchase_requests (
    id                 uuid           PRIMARY KEY,
    kind               varchar(16)    NOT NULL,
    buyer_id           uuid           NOT NULL REFERENCES users (id),
    listing_id         uuid           REFERENCES listings (id),
    seller_id          uuid           REFERENCES users (id),
    product_id         uuid           NOT NULL REFERENCES products (id),
    quantity           numeric(14, 3) NOT NULL,
    unit_code          varchar(32)    NOT NULL REFERENCES units (code),
    quantity_base      numeric(20, 3),
    proposed_price_xof bigint,
    needed_by          date,
    region_code        varchar(32)    REFERENCES regions (code),
    message            varchar(500),
    status             varchar(16)    NOT NULL,
    expires_at         timestamptz    NOT NULL,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    version            bigint         NOT NULL,
    CONSTRAINT purchase_requests_kind_ck CHECK (kind IN ('TARGETED', 'OPEN')),
    CONSTRAINT purchase_requests_status_ck
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'OPEN', 'CLOSED', 'EXPIRED')),
    -- Une demande ciblée a une annonce et un vendeur ; un besoin ouvert a une région et aucun vendeur.
    CONSTRAINT purchase_requests_shape_ck CHECK (
        (kind = 'TARGETED' AND listing_id IS NOT NULL AND seller_id IS NOT NULL)
        OR (kind = 'OPEN' AND listing_id IS NULL AND seller_id IS NULL AND region_code IS NOT NULL)),
    CONSTRAINT purchase_requests_buyer_not_seller_ck CHECK (seller_id IS NULL OR seller_id <> buyer_id),
    CONSTRAINT purchase_requests_quantity_ck CHECK (quantity > 0),
    CONSTRAINT purchase_requests_quantity_base_ck CHECK (quantity_base IS NULL OR quantity_base > 0),
    CONSTRAINT purchase_requests_price_ck CHECK (proposed_price_xof IS NULL OR proposed_price_xof > 0)
);
CREATE INDEX purchase_requests_buyer_idx ON purchase_requests (buyer_id, created_at DESC);
CREATE INDEX purchase_requests_seller_idx ON purchase_requests (seller_id, created_at DESC) WHERE seller_id IS NOT NULL;
CREATE INDEX purchase_requests_listing_idx ON purchase_requests (listing_id) WHERE listing_id IS NOT NULL;
CREATE INDEX purchase_requests_product_idx ON purchase_requests (product_id);
CREATE INDEX purchase_requests_unit_idx ON purchase_requests (unit_code);
CREATE INDEX purchase_requests_region_idx ON purchase_requests (region_code);
-- Besoins ouverts visibles, les plus récents d'abord.
CREATE INDEX purchase_requests_open_idx ON purchase_requests (created_at DESC) WHERE status = 'OPEN';
-- Expiration planifiée.
CREATE INDEX purchase_requests_expiry_idx ON purchase_requests (expires_at) WHERE status IN ('PENDING', 'OPEN');
-- Une seule demande en attente par acheteur et par annonce.
CREATE UNIQUE INDEX purchase_requests_pending_uk ON purchase_requests (buyer_id, listing_id) WHERE status = 'PENDING';

-- Historique des statuts (CLAUDE.md §4.2).
CREATE TABLE purchase_request_status_history (
    id                  uuid         PRIMARY KEY,
    purchase_request_id uuid         NOT NULL REFERENCES purchase_requests (id) ON DELETE CASCADE,
    from_status         varchar(16),
    to_status           varchar(16)  NOT NULL,
    changed_by          uuid,
    changed_at          timestamptz  NOT NULL
);
CREATE INDEX purchase_request_status_history_request_idx ON purchase_request_status_history (purchase_request_id, changed_at);
CREATE INDEX purchase_request_status_history_changed_by_idx ON purchase_request_status_history (changed_by);

INSERT INTO permissions (code) VALUES ('purchase-request:create'), ('purchase-request:respond');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('BUYER', 'purchase-request:create'),
    ('PRODUCER', 'purchase-request:respond');
