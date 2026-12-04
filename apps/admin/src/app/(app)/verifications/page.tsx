import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { Pagination } from '@/components/pagination';
import { QueueFilters } from '@/components/queue-filters';
import { QueueTable } from '@/components/queue-table';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { dateTime, pageNumber } from '@/lib/format';
import { VERIFICATION_STATUSES_REVIEW, moderationTone } from '@/lib/moderation';
import { PERMISSIONS } from '@/lib/permissions';
import { ALL, statusFilter } from '@/lib/queue';

type Search = Record<string, string | string[] | undefined>;

async function Results({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.verificationReview))) return <Forbidden />;
  const [t, tStatus, tCommon] = await Promise.all([
    getTranslations('Verifications'),
    getTranslations('VerificationReviewStatus'),
    getTranslations('Common'),
  ]);
  const status = statusFilter(search.status, VERIFICATION_STATUSES_REVIEW, 'PENDING');
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/verifications', {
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
        basePath="/verifications"
        filters={[
          {
            name: 'status',
            label: t('status'),
            value: status,
            allValue: ALL,
            options: VERIFICATION_STATUSES_REVIEW.map((value) => ({
              value,
              label: tStatus(value),
            })),
          },
        ]}
      />
      {items.length === 0 ? (
        <EmptyState>{status === 'PENDING' ? t('emptyPending') : t('empty')}</EmptyState>
      ) : (
        <QueueTable
          headers={[t('applicant'), t('status'), t('submittedAt'), t('decidedAt')]}
          rows={items.map((item) => ({
            id: item.id ?? '',
            href: `/verifications/${item.id}`,
            linkLabel: t('open', { name: item.displayName ?? '' }),
            cells: [
              { text: item.displayName ?? tCommon('none') },
              {
                text: item.status ? tStatus(item.status) : '',
                tone: moderationTone(item.status),
              },
              { text: dateTime(item.submittedAt, tCommon('none')) },
              { text: dateTime(item.decidedAt, tCommon('none')) },
            ],
          }))}
        />
      )}
      <Pagination
        basePath="/verifications"
        params={{ status }}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function VerificationsPage({ searchParams }: PageProps<'/verifications'>) {
  const [t, search] = await Promise.all([getTranslations('Verifications'), searchParams]);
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
