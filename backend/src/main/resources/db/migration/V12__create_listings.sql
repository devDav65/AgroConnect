-- Module marketplace (lot 6, ADR 0007) : annonces de vente.
-- Prix demandé par unité (FCFA entier) : ne jamais le confondre avec un prix observé (AgriPrix)
-- ni avec un prix obtenu (commande). quantity_base : quantité en kg, seulement si l'unité a un
-- facteur de conversion fiable (NULL sinon). Le point GPS exact n'est jamais renvoyé par l'API.

CREATE TABLE listings (
    id              uuid                   PRIMARY KEY,
    seller_id       uuid                   NOT NULL REFERENCES users (id),
    product_id      uuid                   NOT NULL REFERENCES products (id),
    description     varchar(1000),
    quantity        numeric(14, 3)         NOT NULL,
    unit_code       varchar(32)            NOT NULL REFERENCES units (code),
    quantity_base   numeric(20, 3),
    price_xof       bigint                 NOT NULL,
    negotiable      boolean                NOT NULL,
    available_from  date                   NOT NULL,
    available_until date,
    region_code     varchar(32)            NOT NULL REFERENCES regions (code),
    locality        varchar(100),
    location        geography(Point, 4326),
    status          varchar(16)            NOT NULL,
    published_at    timestamptz            NOT NULL,
    expires_at      timestamptz            NOT NULL,
    deleted_at      timestamptz,
    created_at      timestamptz            NOT NULL,
    updated_at      timestamptz            NOT NULL,
    created_by      uuid,
    version         bigint                 NOT NULL,
    CONSTRAINT listings_status_ck CHECK (status IN ('PUBLISHED', 'PAUSED', 'CLOSED', 'EXPIRED')),
    CONSTRAINT listings_quantity_ck CHECK (quantity > 0),
    CONSTRAINT listings_quantity_base_ck CHECK (quantity_base IS NULL OR quantity_base > 0),
    CONSTRAINT listings_price_ck CHECK (price_xof > 0),
    CONSTRAINT listings_availability_ck CHECK (available_until IS NULL OR available_until >= available_from)
);
CREATE INDEX listings_seller_idx ON listings (seller_id, created_at DESC);
CREATE INDEX listings_product_idx ON listings (product_id);
CREATE INDEX listings_unit_idx ON listings (unit_code);
CREATE INDEX listings_region_idx ON listings (region_code);
-- Recherche publique : annonces publiées non supprimées, triées par date ou prix.
CREATE INDEX listings_public_published_idx ON listings (published_at DESC) WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
CREATE INDEX listings_public_price_idx ON listings (price_xof) WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
-- Expiration planifiée.
CREATE INDEX listings_expiry_idx ON listings (expires_at) WHERE status IN ('PUBLISHED', 'PAUSED') AND deleted_at IS NULL;
CREATE INDEX listings_location_idx ON listings USING gist (location);

-- Photos (1 à 5), dans l'ordre d'affichage. Une photo n'appartient qu'à une annonce.
CREATE TABLE listing_photos (
    listing_id uuid     NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    position   integer  NOT NULL,
    media_id   uuid     NOT NULL REFERENCES media (id),
    PRIMARY KEY (listing_id, position),
    -- Différée : réordonner les photos permute temporairement des valeurs.
    CONSTRAINT listing_photos_media_uk UNIQUE (media_id) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT listing_photos_position_ck CHECK (position BETWEEN 0 AND 4)
);

-- Historique des statuts (CLAUDE.md §4.2) : qui, quand, de quoi vers quoi.
CREATE TABLE listing_status_history (
    id          uuid         PRIMARY KEY,
    listing_id  uuid         NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    from_status varchar(16),
    to_status   varchar(16)  NOT NULL,
    changed_by  uuid,
    changed_at  timestamptz  NOT NULL,
    CONSTRAINT listing_status_history_to_ck CHECK (to_status IN ('PUBLISHED', 'PAUSED', 'CLOSED', 'EXPIRED', 'DELETED'))
);
CREATE INDEX listing_status_history_listing_idx ON listing_status_history (listing_id, changed_at);
CREATE INDEX listing_status_history_changed_by_idx ON listing_status_history (changed_by);

INSERT INTO permissions (code) VALUES ('listing:create'), ('listing:update');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('PRODUCER', 'listing:create'),
    ('PRODUCER', 'listing:update');
