import { catalogLabels, formatDateTimeLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { getLocale, getTranslations } from 'next-intl/server';
import { Poller, UNREAD_POLL_MS } from '@/components/messaging';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { getCatalog } from '@/lib/listings';
import { getMyConversations } from '@/lib/messaging';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Messaging');
  return { title: t('mine') };
}

/** Mes conversations, les plus récemment actives d'abord ; rechargées toutes les 60 s. */
export default async function ConversationsPage() {
  const [t, locale, catalog, conversations] = await Promise.all([
    getTranslations('Messaging'),
    getLocale(),
    getCatalog(),
    getMyConversations(),
  ]);
  const labels = catalogLabels(catalog, locale);
  const items = conversations.ok ? (conversations.data.items ?? []) : [];
  return (
    <>
      <Poller intervalMs={UNREAD_POLL_MS} />
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('mine')}</h1>
      {!conversations.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={conversations.problem} />
        </ErrorState>
      ) : items.length === 0 ? (
        <EmptyState title={t('empty')}>{t('emptyHint')}</EmptyState>
      ) : (
        <ul className="flex flex-col gap-3">
          {items.map((conversation) => {
            const other =
              conversation.viewerRole === 'BUYER' ? conversation.seller : conversation.buyer;
            const last = conversation.lastMessage;
            const unread = conversation.unreadCount ?? 0;
            const preview = last
              ? `${last.mine ? `${t('you')} : ` : ''}${last.deleted ? t('deleted') : (last.body ?? '')}`
              : t('noMessages');
            return (
              <li key={conversation.id}>
                <Link
                  href={`/account/messages/${conversation.id}`}
                  className="flex min-h-12 flex-col gap-1 rounded-2xl border bg-card p-4 hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none"
                >
                  <span className="flex items-start justify-between gap-3">
                    <span className="font-semibold">{other?.displayName}</span>
                    {unread > 0 ? (
                      <span className="shrink-0 rounded-full bg-primary px-2.5 py-0.5 text-sm font-medium text-primary-foreground">
                        {t('unread', { count: unread })}
                      </span>
                    ) : null}
                  </span>
                  <span className="text-sm text-muted-foreground">
                    {t('about', { product: labels.product(conversation.productCode) })}
                  </span>
                  <span
                    className={
                      unread > 0 ? 'line-clamp-2 font-medium' : 'line-clamp-2 text-muted-foreground'
                    }
                  >
                    {preview}
                  </span>
                  {conversation.lastMessageAt ? (
                    <span className="text-sm text-muted-foreground">
                      {formatDateTimeLome(conversation.lastMessageAt)}
                    </span>
                  ) : null}
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </>
  );
}
