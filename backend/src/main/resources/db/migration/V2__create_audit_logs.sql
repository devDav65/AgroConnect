-- Journal d'audit (module common) : connexions et échecs, changements de rôles, suspensions,
-- vérifications, modération, actions admin. Qui, quoi, quand, IP, état avant/après.
--
-- Table en ajout seul (append-only) : aucune ligne n'est modifiée ni supprimée par l'application.
-- D'où l'absence de updated_at, created_by et version : occurred_at et actor_id en tiennent lieu.
-- Pas de clé étrangère vers users : le journal doit survivre à la suppression d'un compte et le
-- module common ne dépend d'aucun module métier.
CREATE TABLE audit_logs (
    id           uuid         PRIMARY KEY,
    occurred_at  timestamptz  NOT NULL,
    actor_id     uuid,
    action       varchar(64)  NOT NULL,
    target_type  varchar(64),
    target_id    uuid,
    ip_address   inet,
    user_agent   varchar(512),
    before_state jsonb,
    after_state  jsonb,
    CONSTRAINT audit_logs_target_ck CHECK ((target_type IS NULL) = (target_id IS NULL))
);

CREATE INDEX audit_logs_occurred_at_idx ON audit_logs (occurred_at DESC);
CREATE INDEX audit_logs_actor_idx ON audit_logs (actor_id, occurred_at DESC) WHERE actor_id IS NOT NULL;
CREATE INDEX audit_logs_target_idx ON audit_logs (target_type, target_id, occurred_at DESC) WHERE target_id IS NOT NULL;
CREATE INDEX audit_logs_action_idx ON audit_logs (action, occurred_at DESC);
