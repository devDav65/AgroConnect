-- Notifications push (lot 9c, ADR 0013) : appareil enregistré par une session de l'application.

-- Un appareil par session ; un jeton FCM n'appartient qu'à une session (un nouvel enregistrement
-- le déplace). Le jeton est gardé en clair pour être transmis à FCM ; jamais renvoyé par l'API.
-- last_seen_at : dernier enregistrement (à chaque démarrage de l'application), pour la purge.
CREATE TABLE push_devices (
    id           uuid         PRIMARY KEY,
    user_id      uuid         NOT NULL REFERENCES users (id),
    session_id   uuid         NOT NULL REFERENCES user_sessions (id),
    platform     varchar(16)  NOT NULL,
    token        varchar(512) NOT NULL,
    last_seen_at timestamptz  NOT NULL,
    created_at   timestamptz  NOT NULL,
    updated_at   timestamptz  NOT NULL,
    created_by   uuid,
    version      bigint       NOT NULL,
    CONSTRAINT push_devices_platform_ck CHECK (platform IN ('ANDROID'))
);
CREATE UNIQUE INDEX push_devices_session_uk ON push_devices (session_id);
CREATE UNIQUE INDEX push_devices_token_uk ON push_devices (token);
CREATE INDEX push_devices_user_idx ON push_devices (user_id);
CREATE INDEX push_devices_last_seen_idx ON push_devices (last_seen_at);
