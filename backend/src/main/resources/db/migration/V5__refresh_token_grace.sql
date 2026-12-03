-- Période de grâce du refresh token (ADR 0004).

-- Identifiant d'appareil déclaré par le client (UUID), enregistré à l'inscription et à la connexion.
ALTER TABLE user_sessions ADD COLUMN device_id uuid;

-- Chaînage de la rotation : un jeton échangé pointe vers son successeur.
ALTER TABLE refresh_tokens ADD COLUMN replaced_by_id uuid REFERENCES refresh_tokens (id);
-- Successeur révoqué par un rejeu toléré : il ne peut plus servir.
ALTER TABLE refresh_tokens ADD COLUMN revoked_at timestamptz;

CREATE INDEX refresh_tokens_replaced_by_idx ON refresh_tokens (replaced_by_id);
