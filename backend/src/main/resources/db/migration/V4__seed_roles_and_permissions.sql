-- Référentiel des rôles (CLAUDE.md §6) et des permissions du lot 2.
-- Les permissions des lots suivants (annonces, commandes, back-office…) arrivent avec leurs
-- migrations. Qui peut se donner quel rôle à l'inscription est une règle métier du code
-- (RoleCode), pas une donnée.

INSERT INTO roles (code) VALUES
    -- Rôles utilisateurs
    ('PRODUCER'),
    ('BUYER'),
    ('SUPPLIER'),
    ('TRANSPORTER'),
    ('COOPERATIVE_MANAGER'),
    ('EXPERT'),
    ('FINANCIAL_PARTNER'),
    -- Rôles internes (back-office, lot 3)
    ('SUPER_ADMIN'),
    ('ADMIN'),
    ('MODERATOR'),
    ('SUPPORT');

INSERT INTO permissions (code) VALUES
    ('profile:read'),
    ('profile:update'),
    ('session:read'),
    ('session:revoke');

-- Tout utilisateur gère son propre profil et ses propres sessions (contrôle de propriété en plus).
INSERT INTO role_permissions (role_code, permission_code)
SELECT r.code, p.code
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('PRODUCER', 'BUYER', 'SUPPLIER', 'TRANSPORTER', 'COOPERATIVE_MANAGER', 'EXPERT', 'FINANCIAL_PARTNER')
  AND p.code IN ('profile:read', 'profile:update', 'session:read', 'session:revoke');
