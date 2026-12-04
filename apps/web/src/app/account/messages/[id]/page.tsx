import { catalogLabels, formatDateTimeLome, readReceiptMessageId } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import {
  CONVERSATION_POLL_MS,
  DeleteMessageButton,
  MarkRead,
  MessageComposer,
  Poller,
} from '@/components/messaging';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import { getConversation, getMessages } from '@/lib/messaging';
import { parsePage } from '@/lib/notification-target';
import { cn } from '@/lib/utils';
import { reportHref } from '@/lib/report-href';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Messaging');
  return { title: t('title') };
}

/**
 * Conversation : messages du plus ancien au plus récent (page `?page=`, 0 = la plus récente),
 * rechargés toutes les 10 s ; lue à l'ouverture. Envoi en ligne seulement.
 */
export default async function ConversationPage({
  params,
  searchParams,
}: PageProps<'/account/messages/[id]'>) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!isListingId(id)) notFound();
  const page = parsePage(query.page);
  const [t, locale, catalog, conversation, messages] = await Promise.all([
    getTranslations('Messaging'),
    getLocale(),
    getCatalog(),
    getConversation(id),
    getMessages(id, page),
  ]);
  if (!conversation.ok || !messages.ok) {
    const problem = conversation.ok
      ? messages.ok
        ? null
        : messages.problem
      : conversation.problem;
    if (problem?.code === 'CONVERSATION_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('loadError')}>
        {problem ? <ProblemText problem={problem} /> : null}
      </ErrorState>
    );
  }
  const data = conversation.data;
  const labels = catalogLabels(catalog, locale);
  const other = data.viewerRole === 'BUYER' ? data.seller : data.buyer;
  const items = messages.data.items ?? [];
  const readId = page === 0 ? readReceiptMessageId(items, data.otherLastReadAt) : null;
  const hasOlder = page + 1 < (messages.data.totalPages ?? 0);

  return (
    <>
      {page === 0 ? <Poller intervalMs={CONVERSATION_POLL_MS} /> : null}
      <MarkRead conversationId={id} latestId={items[0]?.id} unread={data.unreadCount ?? 0} />
      <div className="flex flex-col gap-1">
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">
          {other?.displayName ?? t('title')}
        </h1>
        <p className="text-muted-foreground">
          {t('about', { product: labels.product(data.productCode) })}
        </p>
        <div className="flex flex-wrap gap-4">
          <Link
            href={`/account/requests/${data.purchaseRequestId}`}
            className="min-h-12 content-center underline underline-offset-4"
          >
            {t('viewRequest')}
          </Link>
          <Link
            href="/account/messages"
            className="min-h-12 content-center underline underline-offset-4"
          >
            {t('allConversations')}
          </Link>
        </div>
      </div>
      {hasOlder ? (
        <Link
          href={`/account/messages/${id}?page=${page + 1}`}
          className="w-fit underline underline-offset-4"
        >
          {t('older')}
        </Link>
      ) : null}
      {items.length === 0 ? (
        <p className="text-muted-foreground">{t('noMessages')}</p>
      ) : (
        <ol className="flex flex-col gap-3" aria-label={t('title')}>
          {[...items].reverse().map((message) => {
            const mine = message.mine === true;
            return (
              <li
                key={message.id}
                className={cn(
                  'flex max-w-xl flex-col gap-1 rounded-2xl border p-4',
                  mine ? 'self-end bg-success-soft' : 'self-start bg-card',
                )}
              >
                <span className="text-sm text-muted-foreground">
                  {mine ? t('you') : t(`roles.${message.author ?? 'BUYER'}`)} ·{' '}
                  {formatDateTimeLome(message.createdAt ?? '')}
                  {message.id === readId ? ` · ${t('read')}` : ''}
                </span>
                {message.deleted ? (
                  <span className="text-muted-foreground italic">{t('deleted')}</span>
                ) : message.hidden ? (
                  <span className="text-muted-foreground italic">{t('hidden')}</span>
                ) : (
                  <span className="break-words whitespace-pre-line">{message.body}</span>
                )}
                {mine && !message.deleted && message.id ? (
                  <DeleteMessageButton id={message.id} />
                ) : null}
                {!mine && !message.deleted && !message.hidden && message.id ? (
                  <Link
                    href={reportHref('MESSAGE', message.id)}
                    className="w-fit text-sm text-muted-foreground underline underline-offset-4"
                  >
                    {t('report')}
                  </Link>
                ) : null}
              </li>
            );
          })}
        </ol>
      )}
      {page > 0 ? (
        <Link
          href={page === 1 ? `/account/messages/${id}` : `/account/messages/${id}?page=${page - 1}`}
          className="w-fit underline underline-offset-4"
        >
          {t('newer')}
        </Link>
      ) : (
        <Card>
          <MessageComposer conversationId={id} />
        </Card>
      )}
    </>
  );
}
