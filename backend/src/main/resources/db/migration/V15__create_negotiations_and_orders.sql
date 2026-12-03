-- Module trade (lot 8a, ADR 0010) : négociations, offres, commandes ; réservation du stock des annonces.

-- Annonce épuisée par des commandes : close avec une quantité nulle, republiée si une commande est
-- annulée (ADR 0010, décision 5).
ALTER TABLE listings ADD COLUMN sold_out boolean NOT NULL DEFAULT false;
ALTER TABLE listings DROP CONSTRAINT listings_quantity_ck;
ALTER TABLE listings ADD CONSTRAINT listings_quantity_ck
    CHECK (quantity > 0 OR (quantity = 0 AND sold_out AND status = 'CLOSED'));
ALTER TABLE listings DROP CONSTRAINT listings_quantity_base_ck;
ALTER TABLE listings ADD CONSTRAINT listings_quantity_base_ck CHECK (quantity_base IS NULL OR quantity_base >= 0);

-- Négociation entre l'acheteur d'une demande et le vendeur d'une annonce. Une seule par paire
-- (demande, annonce). Une seule transition OPEN → statut final : ended_at et ended_by en gardent
-- la trace ; les offres (immuables) forment l'historique de la discussion.
CREATE TABLE negotiations (
    id                  uuid         PRIMARY KEY,
    purchase_request_id uuid         NOT NULL REFERENCES purchase_requests (id),
    listing_id          uuid         NOT NULL REFERENCES listings (id),
    buyer_id            uuid         NOT NULL REFERENCES users (id),
    seller_id           uuid         NOT NULL REFERENCES users (id),
    product_id          uuid         NOT NULL REFERENCES products (id),
    unit_code           varchar(32)  NOT NULL REFERENCES units (code),
    status              varchar(16)  NOT NULL,
    last_offer_id       uuid,
    last_offer_by       uuid,
    offer_count         integer      NOT NULL,
    expires_at          timestamptz  NOT NULL,
    ended_at            timestamptz,
    ended_by            uuid,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    version             bigint       NOT NULL,
    CONSTRAINT negotiations_status_ck CHECK (status IN ('OPEN', 'AGREED', 'BROKEN', 'EXPIRED')),
    CONSTRAINT negotiations_parties_ck CHECK (buyer_id <> seller_id),
    CONSTRAINT negotiations_ended_ck CHECK ((status = 'OPEN') = (ended_at IS NULL)),
    CONSTRAINT negotiations_source_uk UNIQUE (purchase_request_id, listing_id)
);
CREATE INDEX negotiations_listing_idx ON negotiations (listing_id);
CREATE INDEX negotiations_buyer_idx ON negotiations (buyer_id, updated_at DESC);
CREATE INDEX negotiations_seller_idx ON negotiations (seller_id, updated_at DESC);
CREATE INDEX negotiations_product_idx ON negotiations (product_id);
CREATE INDEX negotiations_unit_idx ON negotiations (unit_code);
CREATE INDEX negotiations_expiry_idx ON negotiations (expires_at) WHERE status = 'OPEN';

-- Offre : prix PROPOSÉ par unité pendant la négociation (FCFA entiers). Immuable.
CREATE TABLE offers (
    id             uuid           PRIMARY KEY,
    negotiation_id uuid           NOT NULL REFERENCES negotiations (id) ON DELETE CASCADE,
    sequence       integer        NOT NULL,
    author_id      uuid           NOT NULL REFERENCES users (id),
    quantity       numeric(14, 3) NOT NULL,
    quantity_base  numeric(20, 3),
    unit_price_xof bigint         NOT NULL,
    delivery_date  date,
    note           varchar(300),
    created_at     timestamptz    NOT NULL,
    CONSTRAINT offers_quantity_ck CHECK (quantity > 0),
    CONSTRAINT offers_quantity_base_ck CHECK (quantity_base IS NULL OR quantity_base > 0),
    CONSTRAINT offers_price_ck CHECK (unit_price_xof > 0),
    CONSTRAINT offers_sequence_uk UNIQUE (negotiation_id, sequence)
);
CREATE INDEX offers_author_idx ON offers (author_id);
ALTER TABLE negotiations ADD CONSTRAINT negotiations_last_offer_fk
    FOREIGN KEY (last_offer_id) REFERENCES offers (id) DEFERRABLE INITIALLY DEFERRED;
CREATE INDEX negotiations_last_offer_idx ON negotiations (last_offer_id);

-- Commande : prix OBTENU (unit_price_xof, total_xof), distinct du prix demandé (annonce) et du
-- prix proposé (demande, offres). Paiement hors plateforme, seulement déclaré puis confirmé.
CREATE TABLE orders (
    id                   uuid           PRIMARY KEY,
    negotiation_id       uuid           NOT NULL REFERENCES negotiations (id),
    offer_id             uuid           NOT NULL REFERENCES offers (id),
    listing_id           uuid           NOT NULL REFERENCES listings (id),
    buyer_id             uuid           NOT NULL REFERENCES users (id),
    seller_id            uuid           NOT NULL REFERENCES users (id),
    product_id           uuid           NOT NULL REFERENCES products (id),
    quantity             numeric(14, 3) NOT NULL,
    unit_code            varchar(32)    NOT NULL REFERENCES units (code),
    quantity_base        numeric(20, 3),
    unit_price_xof       bigint         NOT NULL,
    total_xof            bigint         NOT NULL,
    delivery_date        date,
    status               varchar(16)    NOT NULL,
    payment_status       varchar(16)    NOT NULL,
    cancel_reason        varchar(300),
    cancelled_by         uuid,
    created_at           timestamptz    NOT NULL,
    updated_at           timestamptz    NOT NULL,
    created_by           uuid,
    version              bigint         NOT NULL,
    CONSTRAINT orders_status_ck CHECK (status IN ('CONFIRMED', 'DELIVERED', 'RECEIVED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT orders_payment_status_ck CHECK (payment_status IN ('NONE', 'DECLARED', 'CONFIRMED')),
    CONSTRAINT orders_quantity_ck CHECK (quantity > 0),
    CONSTRAINT orders_price_ck CHECK (unit_price_xof > 0 AND total_xof > 0),
    CONSTRAINT orders_parties_ck CHECK (buyer_id <> seller_id),
    CONSTRAINT orders_cancel_ck CHECK ((status = 'CANCELLED') = (cancel_reason IS NOT NULL)),
    CONSTRAINT orders_negotiation_uk UNIQUE (negotiation_id),
    CONSTRAINT orders_offer_uk UNIQUE (offer_id)
);
CREATE INDEX orders_listing_idx ON orders (listing_id);
CREATE INDEX orders_buyer_idx ON orders (buyer_id, created_at DESC);
CREATE INDEX orders_seller_idx ON orders (seller_id, created_at DESC);
CREATE INDEX orders_product_idx ON orders (product_id);
CREATE INDEX orders_unit_idx ON orders (unit_code);
CREATE INDEX orders_status_idx ON orders (status);

-- Historique des commandes : chaque événement (statut ou paiement), par qui, quand.
CREATE TABLE order_status_history (
    id             uuid         PRIMARY KEY,
    order_id       uuid         NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    event          varchar(24)  NOT NULL,
    status         varchar(16)  NOT NULL,
    payment_status varchar(16)  NOT NULL,
    changed_by     uuid,
    changed_at     timestamptz  NOT NULL,
    CONSTRAINT order_status_history_event_ck CHECK (event IN
        ('CONFIRMED', 'DELIVERED', 'RECEIVED', 'PAYMENT_DECLARED', 'PAYMENT_CONFIRMED', 'CANCELLED'))
);
CREATE INDEX order_status_history_order_idx ON order_status_history (order_id, changed_at);
CREATE INDEX order_status_history_changed_by_idx ON order_status_history (changed_by);

INSERT INTO permissions (code) VALUES ('negotiation:write'), ('order:write');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('BUYER', 'negotiation:write'),
    ('BUYER', 'order:write'),
    ('PRODUCER', 'negotiation:write'),
    ('PRODUCER', 'order:write');
