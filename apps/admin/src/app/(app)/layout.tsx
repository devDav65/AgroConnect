import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { SidebarNav } from '@/components/sidebar-nav';
import { getMe } from '@/lib/admin-session';
import { navigationFor } from '@/lib/permissions';
import { logoutAction } from '../login/actions';

async function Sidebar() {
  const me = await getMe();
  return (
    <SidebarNav
      entries={navigationFor(me.permissions ?? [])}
      displayName={me.displayName ?? ''}
      logout={logoutAction}
    />
  );
}

export default async function AppLayout({ children }: LayoutProps<'/'>) {
  const t = await getTranslations('Common');
  return (
    <div className="flex min-h-full flex-1 flex-col md:flex-row">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:rounded focus:bg-background focus:p-2"
      >
        {t('skipToContent')}
      </a>
      <Suspense fallback={<div className="bg-sidebar md:w-64" aria-hidden />}>
        <Sidebar />
      </Suspense>
      <main id="main" className="min-w-0 flex-1 p-4 md:p-8">
        {children}
      </main>
    </div>
  );
}
