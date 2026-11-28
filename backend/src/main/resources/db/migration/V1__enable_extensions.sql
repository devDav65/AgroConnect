-- V1 — Extensions PostgreSQL.
-- postgis : type geography(Point, 4326) et index GIST pour la localisation des annonces,
-- exploitations et utilisateurs (CLAUDE.md §4.2).
-- Les extensions de recherche texte (pg_trgm, unaccent) seront ajoutées et justifiées au lot 6.
CREATE EXTENSION IF NOT EXISTS postgis;
