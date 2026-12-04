-- Module notification (lot 9a, ADR 0011) : notifications in-app et registre d'événements.

-- Notification d'un destinataire. product_code et actor_name sont recopiés à la création (le
-- module notification ne lit ni le catalogue ni les profils). occurrences : nombre d'événements
-- regroupés (messages d'une même conversation).
CREATE TABLE notifications (
    id           uuid         PRIMARY KEY,
    recipient_id uuid         NOT NULL REFERENCES users (id),
    type         varchar(40)  NOT NULL,
    subject_type varchar(24)  NOT NULL,
    subject_id   uuid         NOT NULL,
    product_code varchar(64),
    actor_name   varchar(100),
    occurrences  integer      NOT NULL DEFAULT 1,
    read_at      timestamptz,
    created_at   timestamptz  NOT NULL,
    updated_at   timestamptz  NOT NULL,
    created_by   uuid,
    version      bigint       NOT NULL,
    CONSTRAINT notifications_subject_ck CHECK (subject_type IN
        ('PURCHASE_REQUEST', 'NEGOTIATION', 'ORDER', 'CONVERSATION')),
    CONSTRAINT notifications_occurrences_ck CHECK (occurrences >= 1)
);
CREATE INDEX notifications_recipient_idx ON notifications (recipient_id, updated_at DESC);
CREATE INDEX notifications_unread_idx ON notifications (recipient_id) WHERE read_at IS NULL;
CREATE INDEX notifications_created_idx ON notifications (created_at);
-- Une seule notification non lue par conversation (ADR 0011, décision 5).
CREATE UNIQUE INDEX notifications_unread_message_uk ON notifications (recipient_id, subject_id)
    WHERE type = 'MESSAGE_RECEIVED' AND read_at IS NULL;

-- Registre des événements de Spring Modulith 2.2 (schéma « v2 » PostgreSQL fourni par
-- spring-modulith-events-jdbc, repris tel quel pour l'implémentation JPA).
CREATE TABLE event_publication (
    id                     uuid                     NOT NULL,
    listener_id            text                     NOT NULL,
    event_type             text                     NOT NULL,
    serialized_event       text                     NOT NULL,
    publication_date       timestamp with time zone NOT NULL,
    completion_date        timestamp with time zone,
    status                 text,
    completion_attempts    int,
    last_resubmission_date timestamp with time zone,
    PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);

CREATE TABLE event_publication_archive (
    id                     uuid                     NOT NULL,
    listener_id            text                     NOT NULL,
    event_type             text                     NOT NULL,
    serialized_event       text                     NOT NULL,
    publication_date       timestamp with time zone NOT NULL,
    completion_date        timestamp with time zone,
    status                 text,
    completion_attempts    int,
    last_resubmission_date timestamp with time zone,
    PRIMARY KEY (id)
);
CREATE INDEX event_publication_archive_serialized_event_hash_idx ON event_publication_archive USING hash (serialized_event);
CREATE INDEX event_publication_archive_by_completion_date_idx ON event_publication_archive (completion_date);
