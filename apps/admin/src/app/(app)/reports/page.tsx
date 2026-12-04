import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { Pagination } from '@/components/pagination';
import { QueueFilters } from '@/components/queue-filters';
import { QueueTable } from '@/components/queue-table';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { dateTime, oneOf, pageNumber } from '@/lib/format';
import { REPORT_STATUSES, REPORT_TARGET_TYPES, moderationTone } from '@/lib/moderation';
import { PERMISSIONS } from '@/lib/permissions';
import { ALL, statusFilter } from '@/lib/queue';

type Search = Record<string, string | string[] | undefined>;

async function Results({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.reportReview))) return <Forbidden />;
  const [t, tStatus, tTarget, tReason, tCommon] = await Promise.all([
    getTranslations('Reports'),
    getTranslations('ReportStatus'),
    getTranslations('ReportTargetType'),
    getTranslations('ReportReason'),
    getTranslations('Common'),
  ]);
  const status = statusFilter(search.status, REPORT_STATUSES, 'OPEN');
  const targetType = oneOf(search.targetType, REPORT_TARGET_TYPES);
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/reports', {
    params: {
      query: { status: status === ALL ? undefined : status, targetType, page, size: 20 },
    },
  });
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const items = data.items ?? [];
  return (
    <>
      <QueueFilters
        basePath="/reports"
        filters={[
          {
            name: 'status',
            label: t('status'),
            value: status,
            allValue: ALL,
            options: REPORT_STATUSES.map((value) => ({ value, label: tStatus(value) })),
          },
          {
            name: 'targetType',
            label: t('targetType'),
            value: targetType,
            options: REPORT_TARGET_TYPES.map((value) => ({ value, label: tTarget(value) })),
          },
        ]}
      />
      {items.length === 0 ? (
        <EmptyState>{status === 'OPEN' ? t('emptyOpen') : t('empty')}</EmptyState>
      ) : (
        <QueueTable
          headers={[
            t('reportedAt'),
            t('targetType'),
            t('reason'),
            t('reportedUser'),
            t('reporter'),
            t('status'),
          ]}
          rows={items.map((item) => ({
            id: item.id ?? '',
            href: `/reports/${item.id}`,
            linkLabel: t('open', {
              target: item.targetType ? tTarget(item.targetType) : '',
              name: item.reportedUser?.displayName ?? '',
            }),
            cells: [
              { text: dateTime(item.createdAt, tCommon('none')) },
              { text: item.targetType ? tTarget(item.targetType) : '' },
              { text: item.reason ? tReason(item.reason) : '' },
              { text: item.reportedUser?.displayName ?? tCommon('none') },
              { text: item.reporter?.displayName ?? tCommon('none') },
              {
                text: item.status ? tStatus(item.status) : '',
                tone: moderationTone(item.status),
              },
            ],
          }))}
        />
      )}
      <Pagination
        basePath="/reports"
        params={{ status, targetType }}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function ReportsPage({ searchParams }: PageProps<'/reports'>) {
  const [t, search] = await Promise.all([getTranslations('Reports'), searchParams]);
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
