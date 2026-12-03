'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { KeyRound, MonitorSmartphone, UserRound } from 'lucide-react';
import { cn } from '@/lib/utils';

const LINKS = [
  { href: '/account', key: 'profile', icon: UserRound },
  { href: '/account/password', key: 'changePassword', icon: KeyRound },
  { href: '/account/sessions', key: 'sessions', icon: MonitorSmartphone },
] as const;

export function AccountNav() {
  const t = useTranslations('Account');
  const pathname = usePathname();
  return (
    <nav aria-label={t('nav')}>
      <ul className="flex flex-col gap-1">
        {LINKS.map(({ href, key, icon: Icon }) => {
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
                {t(key)}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
