/** Permissions du back-office (docs/security.md), utilisées pour adapter le menu. */
export const PERMISSIONS = {
  dashboardRead: 'dashboard:read',
  userRead: 'user:read',
  userSuspend: 'user:suspend',
  userManageRoles: 'user:manage-roles',
  auditRead: 'audit:read',
  adminUserManage: 'admin-user:manage',
  catalogManage: 'catalog:manage',
} as const;

export type NavItem = {
  key: 'dashboard' | 'users' | 'admins' | 'audit' | 'catalog' | 'listings' | 'orders' | 'reports';
  href: string;
  /** Permission requise ; `null` = section pas encore développée (affichée désactivée). */
  permission: string | null;
};

export const NAV_ITEMS: readonly NavItem[] = [
  { key: 'dashboard', href: '/', permission: PERMISSIONS.dashboardRead },
  { key: 'users', href: '/users', permission: PERMISSIONS.userRead },
  { key: 'admins', href: '/admins', permission: PERMISSIONS.adminUserManage },
  { key: 'audit', href: '/audit', permission: PERMISSIONS.auditRead },
  { key: 'catalog', href: '/catalog', permission: PERMISSIONS.catalogManage },
  { key: 'listings', href: '/listings', permission: null },
  { key: 'orders', href: '/orders', permission: null },
  { key: 'reports', href: '/reports', permission: null },
];

export type NavEntry = NavItem & { state: 'enabled' | 'disabled' };

/**
 * Entrées du menu pour un admin : sections développées visibles seulement avec la permission,
 * sections à venir toujours visibles mais désactivées.
 */
export function navigationFor(permissions: readonly string[]): NavEntry[] {
  return NAV_ITEMS.flatMap((item): NavEntry[] => {
    if (item.permission === null) return [{ ...item, state: 'disabled' }];
    return permissions.includes(item.permission) ? [{ ...item, state: 'enabled' }] : [];
  });
}
