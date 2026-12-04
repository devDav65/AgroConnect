import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { Pagination } from '@/components/pagination';
import { QueueFilters } from '@/components/queue-filters';
import { QueueTable } from '@/components/queue-table';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { dateTime, pageNumber } from '@/lib/format';
import { DISPUTE_STATUSES, moderationTone } from '@/lib/moderation';
import { PERMISSIONS } from '@/lib/permissions';
import { ALL, statusFilter } from '@/lib/queue';

type Search = Record<string, string | string[] | undefined>;

async function Results({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.disputeManage))) return <Forbidden />;
  const [t, tStatus, tCommon] = await Promise.all([
    getTranslations('Disputes'),
    getTranslations('DisputeStatus'),
    getTranslations('Common'),
  ]);
  const status = statusFilter(search.status, DISPUTE_STATUSES, 'OPEN');
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/disputes', {
    params: { query: { status: status === ALL ? undefined : status, page, size: 20 } },
  });
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const items = data.items ?? [];
  return (
    <>
      <QueueFilters
        basePath="/disputes"
        filters={[
          {
            name: 'status',
            label: t('status'),
            value: status,
            allValue: ALL,
            options: DISPUTE_STATUSES.map((value) => ({ value, label: tStatus(value) })),
          },
        ]}
      />
      {items.length === 0 ? (
        <EmptyState>{status === 'OPEN' ? t('emptyOpen') : t('empty')}</EmptyState>
      ) : (
        <QueueTable
          headers={[t('openedAt'), t('openedBy'), t('against'), t('status'), t('closedAt')]}
          rows={items.map((item) => ({
            id: item.id ?? '',
            href: `/disputes/${item.id}`,
            linkLabel: t('open', {
              by: item.openedBy?.displayName ?? '',
              against: item.against?.displayName ?? '',
            }),
            cells: [
              { text: dateTime(item.createdAt, tCommon('none')) },
              { text: item.openedBy?.displayName ?? tCommon('none') },
              { text: item.against?.displayName ?? tCommon('none') },
              {
                text: item.status ? tStatus(item.status) : '',
                tone: moderationTone(item.status),
              },
              { text: dateTime(item.closedAt, tCommon('none')) },
            ],
          }))}
        />
      )}
      <Pagination
        basePath="/disputes"
        params={{ status }}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function DisputesPage({ searchParams }: PageProps<'/disputes'>) {
  const [t, search] = await Promise.all([getTranslations('Disputes'), searchParams]);
  return (
    <>
      <PageHeader title={t('title')} intro={t('intro')} />
      <Suspense
        key={JSON.stringify(search)}
        fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}
      >
        <Results search={search} />
      </Suspense>
    </>
  );
}
