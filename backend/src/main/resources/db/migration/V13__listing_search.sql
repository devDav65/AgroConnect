-- Recherche d'annonces (lot 6) : extensions annoncées au V1.
-- unaccent : « mais » trouve « Maïs », « gari » trouve « Garí ». pg_trgm : tolérance aux fautes
-- de frappe (similarité de trigrammes, opérateur <%).
CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- unaccent() n'est pas IMMUTABLE (dictionnaire modifiable) : enveloppe à dictionnaire fixe,
-- utilisable dans un index d'expression si le volume l'exige plus tard.
CREATE FUNCTION f_unaccent(text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
    RETURN public.unaccent('public.unaccent'::regdictionary, $1);

-- Texte propre à l'annonce (description, lieu), normalisé, pour la recherche par trigrammes.
CREATE INDEX listings_text_trgm_idx ON listings
    USING gin (f_unaccent(lower(coalesce(description, '') || ' ' || coalesce(locality, ''))) gin_trgm_ops)
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
-- Filtre « quantité minimale (kg) ».
CREATE INDEX listings_public_quantity_idx ON listings (quantity_base) WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
