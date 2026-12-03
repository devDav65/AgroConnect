-- Module storage (lot 6, ADR 0007) : photos envoyées par URL pré-signée.
-- PENDING : URL d'envoi délivrée, fichier pas encore vérifié. READY : type réel vérifié, image
-- réencodée (affichage ≤ 1280 px et miniature ≤ 320 px, JPEG, sans EXIF), original supprimé.
-- Les clés d'objets sont dérivées de l'identifiant (aucun nom de fichier fourni par le client).

CREATE TABLE media (
    id                    uuid         PRIMARY KEY,
    owner_id              uuid         NOT NULL REFERENCES users (id),
    status                varchar(16)  NOT NULL,
    declared_content_type varchar(32)  NOT NULL,
    declared_size_bytes   bigint       NOT NULL,
    width                 integer,
    height                integer,
    display_size_bytes    bigint,
    thumbnail_size_bytes  bigint,
    confirmed_at          timestamptz,
    created_at            timestamptz  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    created_by            uuid,
    version               bigint       NOT NULL,
    CONSTRAINT media_status_ck CHECK (status IN ('PENDING', 'READY')),
    CONSTRAINT media_content_type_ck CHECK (declared_content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT media_declared_size_ck CHECK (declared_size_bytes > 0),
    CONSTRAINT media_ready_ck CHECK (
        (status = 'PENDING' AND confirmed_at IS NULL)
        OR (status = 'READY' AND confirmed_at IS NOT NULL AND width > 0 AND height > 0))
);
CREATE INDEX media_owner_idx ON media (owner_id);
-- Purge des envois jamais confirmés.
CREATE INDEX media_pending_created_idx ON media (created_at) WHERE status = 'PENDING';

INSERT INTO permissions (code) VALUES ('media:upload');
INSERT INTO role_permissions (role_code, permission_code) VALUES ('PRODUCER', 'media:upload');
