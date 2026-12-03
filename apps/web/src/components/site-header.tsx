import { Sprout } from 'lucide-react';
import { cookies } from 'next/headers';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { ACCESS_COOKIE, REFRESH_COOKIE } from '@/lib/session-cookies';
import { LanguageSelect } from './language-select';

const linkClass =
  'inline-flex min-h-12 items-center rounded-lg px-3 font-semibold hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none';

export async function SiteHeader() {
  const [t, store] = await Promise.all([getTranslations('Header'), cookies()]);
  const hasSession = Boolean(store.get(ACCESS_COOKIE)?.value || store.get(REFRESH_COOKIE)?.value);
  return (
    <header className="border-b bg-card">
      <div className="mx-auto flex w-full max-w-5xl flex-wrap items-center justify-between gap-2 px-4 py-2">
        <Link href="/" className={`${linkClass} gap-2 text-primary`} aria-label={t('home')}>
          <Sprout aria-hidden className="size-6" />
          <span>AgriConnect</span>
        </Link>
        <nav className="flex flex-wrap items-center gap-1">
          <Link href="/annonces" className={linkClass}>
            {t('listings')}
          </Link>
          <LanguageSelect />
          {hasSession ? (
            <Link href="/account" className={linkClass}>
              {t('account')}
            </Link>
          ) : (
            <>
              <Link href="/login" className={linkClass}>
                {t('login')}
              </Link>
              <Link
                href="/register"
                className={`${linkClass} bg-primary text-primary-foreground hover:bg-brand-primary-hover`}
              >
                {t('register')}
              </Link>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}
