'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { cn } from 'cn';
import type { NavEntry } from '@/lib/permissions';

/** Menu du back-office ; sur petit écran, il se replie derrière un bouton. */
export function SidebarNav({
  entries,
  displayName,
  logout,
}: {
  entries: NavEntry[];
  displayName: string;
  logout: () => Promise<void>;
}) {
  const t = useTranslations('Nav');
  const tLogin = useTranslations('Login');
  const tCommon = useTranslations('Common');
  const pathname = usePathname();
  const [open, setOpen] = useState(false);
  const isActive = (href: string) => (href === '/' ? pathname === '/' : pathname.startsWith(href));

  return (
    <div className="border-b bg-sidebar text-sidebar-foreground md:min-h-full md:w-64 md:shrink-0 md:border-r md:border-b-0">
      <div className="flex items-center justify-between p-4">
        <span className="font-semibold">AgriConnect</span>
        <button
          type="button"
          className="inline-flex h-11 items-center rounded-lg border px-3 text-sm md:hidden"
          aria-expanded={open}
          aria-controls="main-nav"
          onClick={() => setOpen((value) => !value)}
        >
          {open ? t('closeMenu') : t('openMenu')}
        </button>
      </div>
      <div
        id="main-nav"
        className={cn('flex-col gap-4 px-3 pb-4 md:flex', open ? 'flex' : 'hidden')}
      >
        <nav aria-label={t('label')}>
          <ul className="flex flex-col gap-1">
            {entries.map((entry) => (
              <li key={entry.key}>
                {entry.state === 'enabled' ? (
                  <Link
                    href={entry.href}
                    aria-current={isActive(entry.href) ? 'page' : undefined}
                    onClick={() => setOpen(false)}
                    className={cn(
                      'flex min-h-11 items-center rounded-lg px-3 text-sm hover:bg-sidebar-accent md:min-h-9',
                      isActive(entry.href) && 'bg-sidebar-accent font-medium',
                    )}
                  >
                    {t(entry.key)}
                  </Link>
                ) : (
                  <span
                    aria-disabled="true"
                    className="flex min-h-11 cursor-not-allowed items-center justify-between rounded-lg px-3 text-sm text-muted-foreground md:min-h-9"
                  >
                    {t(entry.key)}
                    <span className="text-xs">{tCommon('soon')}</span>
                  </span>
                )}
              </li>
            ))}
          </ul>
        </nav>
        <div className="border-t pt-4 text-sm">
          <p className="mb-2 text-muted-foreground">{t('signedInAs', { name: displayName })}</p>
          <form action={logout}>
            <button
              type="submit"
              className="inline-flex h-11 items-center rounded-lg border px-3 md:h-9"
            >
              {tLogin('logout')}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
