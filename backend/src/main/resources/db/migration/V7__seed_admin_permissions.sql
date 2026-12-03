-- Permissions du back-office (lot 3) et matrice des rôles internes (docs/security.md).

INSERT INTO permissions (code) VALUES
    ('dashboard:read'),
    ('user:read'),
    ('user:suspend'),
    ('user:manage-roles'),
    ('audit:read'),
    ('admin-user:manage');

INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('SUPER_ADMIN', 'dashboard:read'),
    ('SUPER_ADMIN', 'user:read'),
    ('SUPER_ADMIN', 'user:suspend'),
    ('SUPER_ADMIN', 'user:manage-roles'),
    ('SUPER_ADMIN', 'audit:read'),
    ('SUPER_ADMIN', 'admin-user:manage'),
    ('ADMIN', 'dashboard:read'),
    ('ADMIN', 'user:read'),
    ('ADMIN', 'user:suspend'),
    ('ADMIN', 'user:manage-roles'),
    ('ADMIN', 'audit:read'),
    ('MODERATOR', 'dashboard:read'),
    ('MODERATOR', 'user:read'),
    ('MODERATOR', 'user:suspend'),
    ('SUPPORT', 'dashboard:read'),
    ('SUPPORT', 'user:read');
