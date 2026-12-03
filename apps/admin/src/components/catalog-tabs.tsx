'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { cn } from '@/lib/utils';

const TABS = [
  { href: '/catalog', key: 'categories' },
  { href: '/catalog/products', key: 'products' },
  { href: '/catalog/units', key: 'units' },
  { href: '/catalog/regions', key: 'regions' },
] as const;

export function CatalogTabs() {
  const t = useTranslations('Catalog');
  const pathname = usePathname();
  return (
    <nav aria-label={t('tabs')} className="mb-6 border-b">
      <ul className="flex flex-wrap gap-1">
        {TABS.map(({ href, key }) => {
          const active = pathname === href;
          return (
            <li key={href}>
              <Link
                href={href}
                aria-current={active ? 'page' : undefined}
                className={cn(
                  '-mb-px inline-flex h-11 items-center border-b-2 px-3 text-sm font-medium md:h-9',
                  active
                    ? 'border-primary text-foreground'
                    : 'border-transparent text-muted-foreground hover:text-foreground',
                )}
              >
                {t(key)}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
