-- Gestion des référentiels depuis le back-office (lot 5). Lecture publique : aucune permission.

INSERT INTO permissions (code) VALUES ('catalog:manage');

INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('SUPER_ADMIN', 'catalog:manage'),
    ('ADMIN', 'catalog:manage');
