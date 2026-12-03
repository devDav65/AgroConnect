-- Module catalog (lot 5) : régions, unités, catégories, produits (ADR 0006).
--
-- Libellés : name_fr obligatoire, name_ee et name_kbp facultatifs (repli sur le français).
-- regions et units ont pour clé leur code stable (utilisé tel quel par les annonces : region_code,
-- unit_code), comme roles. categories et products ont un UUID et un code stable unique.
-- Préfectures et localités : aucune, en attente d'une source officielle (TODO(verify), ADR 0006).

CREATE TABLE regions (
    code       varchar(32)  PRIMARY KEY,
    name_fr    varchar(80)  NOT NULL,
    name_ee    varchar(80),
    name_kbp   varchar(80),
    sort_order integer      NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT regions_code_ck CHECK (code ~ '^[A-Z][A-Z0-9_]*$')
);

CREATE TABLE units (
    code       varchar(32)   PRIMARY KEY,
    name_fr    varchar(80)   NOT NULL,
    name_ee    varchar(80),
    name_kbp   varchar(80),
    -- Nombre de kg pour une unité ; NULL = aucune conversion fiable (pas de quantity_base).
    -- Immuable après création (les quantités normalisées déjà enregistrées en dépendent).
    kg_factor  numeric(14, 3),
    sort_order integer       NOT NULL,
    active     boolean       NOT NULL,
    created_at timestamptz   NOT NULL,
    updated_at timestamptz   NOT NULL,
    created_by uuid,
    version    bigint        NOT NULL,
    CONSTRAINT units_code_ck CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT units_kg_factor_ck CHECK (kg_factor IS NULL OR kg_factor > 0)
);
CREATE INDEX units_sort_idx ON units (sort_order, code);

CREATE TABLE categories (
    id         uuid          PRIMARY KEY,
    code       varchar(48)   NOT NULL,
    name_fr    varchar(80)   NOT NULL,
    name_ee    varchar(80),
    name_kbp   varchar(80),
    sort_order integer       NOT NULL,
    active     boolean       NOT NULL,
    created_at timestamptz   NOT NULL,
    updated_at timestamptz   NOT NULL,
    created_by uuid,
    version    bigint        NOT NULL,
    CONSTRAINT categories_code_uk UNIQUE (code),
    CONSTRAINT categories_code_ck CHECK (code ~ '^[A-Z][A-Z0-9_]*$')
);
CREATE INDEX categories_sort_idx ON categories (sort_order, code);

CREATE TABLE products (
    id          uuid         PRIMARY KEY,
    category_id uuid         NOT NULL REFERENCES categories (id),
    code        varchar(48)  NOT NULL,
    name_fr     varchar(80)  NOT NULL,
    name_ee     varchar(80),
    name_kbp    varchar(80),
    sort_order  integer      NOT NULL,
    active      boolean      NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    created_by  uuid,
    version     bigint       NOT NULL,
    CONSTRAINT products_code_uk UNIQUE (code),
    CONSTRAINT products_code_ck CHECK (code ~ '^[A-Z][A-Z0-9_]*$')
);
CREATE INDEX products_category_idx ON products (category_id, sort_order);
