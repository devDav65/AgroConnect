import { getTranslations } from 'next-intl/server';
import { Poller, UNREAD_POLL_MS } from '@/components/messaging';
import { getMe } from '@/lib/account';
import { getUnreadNotifications } from '@/lib/messaging';
import { AccountNav } from './account-nav';
import { LogoutButton } from './logout-button';

export default async function AccountLayout({ children }: LayoutProps<'/account'>) {
  const [t, me, unread] = await Promise.all([
    getTranslations('Account'),
    getMe(),
    getUnreadNotifications(),
  ]);
  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-6 px-4 py-8 md:flex-row">
      <aside className="flex flex-col gap-3 md:w-60 md:shrink-0">
        <Poller intervalMs={UNREAD_POLL_MS} />
        <AccountNav
          roles={me.ok ? (me.data.roles ?? []) : []}
          unread={unread.ok ? (unread.data.count ?? 0) : 0}
        />
        <LogoutButton label={t('logout')} />
      </aside>
      <div className="flex min-w-0 flex-1 flex-col gap-6">{children}</div>
    </main>
  );
}
