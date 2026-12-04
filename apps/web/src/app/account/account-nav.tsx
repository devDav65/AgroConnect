'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useTranslations } from 'next-intl';
import {
  BadgeCheck,
  Bell,
  Handshake,
  Inbox,
  KeyRound,
  Megaphone,
  MessagesSquare,
  MonitorSmartphone,
  Package,
  Scale,
  ShoppingBasket,
  UserRound,
} from 'lucide-react';
import { cn } from '@/lib/utils';

const LINKS = [
  { href: '/account', key: 'profile', icon: UserRound, role: null },
  { href: '/account/notifications', key: 'notifications', icon: Bell, role: null },
  { href: '/account/messages', key: 'messages', icon: MessagesSquare, role: 'TRADER' },
  { href: '/account/requests', key: 'requests', icon: ShoppingBasket, role: 'BUYER' },
  { href: '/account/requests/received', key: 'received', icon: Inbox, role: 'PRODUCER' },
  { href: '/account/needs', key: 'needs', icon: Megaphone, role: 'PRODUCER' },
  { href: '/account/negotiations', key: 'negotiations', icon: Handshake, role: 'TRADER' },
  { href: '/account/orders', key: 'orders', icon: Package, role: 'TRADER' },
  { href: '/account/disputes', key: 'disputes', icon: Scale, role: 'TRADER' },
  { href: '/account/verification', key: 'verification', icon: BadgeCheck, role: null },
  { href: '/account/password', key: 'changePassword', icon: KeyRound, role: null },
  { href: '/account/sessions', key: 'sessions', icon: MonitorSmartphone, role: null },
] as const;

/** `TRADER` : acheteur ou producteur (négociations et commandes). */
function visible(role: string | null, roles: string[]) {
  if (role === null) return true;
  if (role === 'TRADER') return roles.includes('BUYER') || roles.includes('PRODUCER');
  return roles.includes(role);
}

/** Navigation du compte ; les liens des demandes d'achat suivent les rôles de l'utilisateur. */
export function AccountNav({ roles, unread }: { roles: string[]; unread: number }) {
  const t = useTranslations('Account');
  const pathname = usePathname();
  return (
    <nav aria-label={t('nav')}>
      <ul className="flex flex-col gap-1">
        {LINKS.filter(({ role }) => visible(role, roles)).map(({ href, key, icon: Icon }) => {
          const active = pathname === href;
          return (
            <li key={href}>
              <Link
                href={href}
                aria-current={active ? 'page' : undefined}
                className={cn(
                  'flex min-h-12 items-center gap-3 rounded-lg px-3 font-medium hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none',
                  active && 'bg-accent text-accent-foreground',
                )}
              >
                <Icon aria-hidden className="size-5" />
                {key === 'notifications' && unread > 0
                  ? t('notificationsUnread', { count: unread })
                  : t(key)}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
