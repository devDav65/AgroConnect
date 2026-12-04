import { catalogLabels, formatDateTimeLome, isKnownNotificationType } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { getLocale, getTranslations } from 'next-intl/server';
import { NotificationLink, Poller, ReadAllButton, UNREAD_POLL_MS } from '@/components/messaging';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { getCatalog } from '@/lib/listings';
import { getNotifications } from '@/lib/messaging';
import { notificationHref } from '@/lib/notification-target';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Notifications');
  return { title: t('title') };
}

/** Notifications in-app ; le texte est composé ici selon le type (le serveur n'en envoie pas). */
export default async function NotificationsPage() {
  const [t, locale, catalog, notifications] = await Promise.all([
    getTranslations('Notifications'),
    getLocale(),
    getCatalog(),
    getNotifications(),
  ]);
  const labels = catalogLabels(catalog, locale);
  const items = notifications.ok ? (notifications.data.items ?? []) : [];
  return (
    <>
      <Poller intervalMs={UNREAD_POLL_MS} />
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
      {!notifications.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={notifications.problem} />
        </ErrorState>
      ) : items.length === 0 ? (
        <EmptyState title={t('empty')}>{t('emptyHint')}</EmptyState>
      ) : (
        <>
          {items.some((n) => !n.read) ? <ReadAllButton /> : null}
          <ul className="flex flex-col gap-3">
            {items.map((notification) => {
              const values = {
                name: notification.actorName ?? t('someone'),
                product: notification.productCode
                  ? labels.product(notification.productCode)
                  : t('aProduct'),
                count: notification.occurrences ?? 1,
              };
              const text = isKnownNotificationType(notification.type)
                ? t(`types.${notification.type}`, values)
                : t('types.UNKNOWN');
              return (
                <li key={notification.id}>
                  <NotificationLink
                    id={notification.id ?? ''}
                    href={notificationHref(notification)}
                    unread={!notification.read}
                    unreadLabel={t('unread')}
                    text={text}
                    date={formatDateTimeLome(
                      notification.updatedAt ?? notification.createdAt ?? '',
                    )}
                  />
                </li>
              );
            })}
          </ul>
        </>
      )}
    </>
  );
}
