import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { Card, CardTitle } from '@/components/ui/card';
import { RoleChart } from '@/components/role-chart';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { adminApi, getMe, hasPermission, problemCode } from '@/lib/admin-session';
import { PERMISSIONS } from '@/lib/permissions';

async function Stats() {
  if (!(await hasPermission(PERMISSIONS.dashboardRead))) return <Forbidden />;
  const [t, tRoles, tStatus] = await Promise.all([
    getTranslations('Dashboard'),
    getTranslations('Roles'),
    getTranslations('AccountStatus'),
  ]);
  const { data, error, response } = await (await adminApi()).GET('/api/v1/admin/dashboard/stats');
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const byRole = (data.byRole ?? []).map((entry) => ({
    label: entry.role ? tRoles(entry.role) : '',
    count: entry.count ?? 0,
  }));
  const total = data.totalUsers ?? 0;

  return (
    <div className="grid gap-4 lg:grid-cols-3">
      <Card>
        <CardTitle>{t('total')}</CardTitle>
        <p className="mt-2 text-4xl font-semibold tabular-nums">{total}</p>
      </Card>
      <Card className="lg:col-span-2">
        <CardTitle>{t('byStatus')}</CardTitle>
        <dl className="mt-3 grid grid-cols-3 gap-4">
          {(data.byStatus ?? []).map((entry) => (
            <div key={entry.status}>
              <dt className="text-sm text-muted-foreground">
                {entry.status ? tStatus(entry.status) : ''}
              </dt>
              <dd className="text-2xl font-semibold tabular-nums">{entry.count ?? 0}</dd>
            </div>
          ))}
        </dl>
      </Card>
      <Card className="lg:col-span-2">
        <CardTitle>{t('byRole')}</CardTitle>
        <p className="mt-1 text-sm text-muted-foreground">{t('byRoleNote')}</p>
        {total === 0 ? (
          <div className="mt-4">
            <EmptyState>{t('empty')}</EmptyState>
          </div>
        ) : (
          <>
            <RoleChart data={byRole} />
            <table className="mt-4 w-full text-sm">
              <caption className="sr-only">{t('byRole')}</caption>
              <thead>
                <tr className="border-b text-left">
                  <th scope="col" className="py-2 font-medium">
                    {t('role')}
                  </th>
                  <th scope="col" className="py-2 text-right font-medium">
                    {t('count')}
                  </th>
                </tr>
              </thead>
              <tbody>
                {byRole.map((entry) => (
                  <tr key={entry.label} className="border-b last:border-0">
                    <td className="py-2">{entry.label}</td>
                    <td className="py-2 text-right tabular-nums">{entry.count}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </>
        )}
      </Card>
      <Card aria-disabled="true" className="text-muted-foreground">
        <CardTitle>{t('byRegion')}</CardTitle>
        <p className="mt-2 text-sm">{t('regionUnavailable')}</p>
      </Card>
    </div>
  );
}

/**
 * File de modération à traiter : un compteur par permission (vérifications en attente,
 * signalements et litiges ouverts), lu dans le `totalElements` des listes.
 */
async function ModerationQueues() {
  const permissions = (await getMe()).permissions ?? [];
  const api = await adminApi();
  const queues = [
    {
      key: 'verifications',
      permission: PERMISSIONS.verificationReview,
      count: () =>
        api.GET('/api/v1/admin/verifications', {
          params: { query: { status: 'PENDING', size: 1 } },
        }),
    },
    {
      key: 'reports',
      permission: PERMISSIONS.reportReview,
      count: () =>
        api.GET('/api/v1/admin/reports', { params: { query: { status: 'OPEN', size: 1 } } }),
    },
    {
      key: 'disputes',
      permission: PERMISSIONS.disputeManage,
      count: () =>
        api.GET('/api/v1/admin/disputes', { params: { query: { status: 'OPEN', size: 1 } } }),
    },
  ] as const;
  const visible = queues.filter((queue) => permissions.includes(queue.permission));
  if (visible.length === 0) return null;
  const [t, counts] = await Promise.all([
    getTranslations('Dashboard'),
    Promise.all(visible.map((queue) => queue.count())),
  ]);

  return (
    <Card className="mb-4">
      <CardTitle>{t('todo')}</CardTitle>
      <ul className="mt-3 grid gap-4 sm:grid-cols-3">
        {visible.map((queue, index) => {
          const total = counts[index]?.data?.totalElements;
          return (
            <li key={queue.key}>
              <Link
                href={`/${queue.key}`}
                className="flex flex-col rounded-lg border p-3 hover:bg-muted"
              >
                <span className="text-sm text-muted-foreground">{t(`todo_${queue.key}`)}</span>
                <span className="text-2xl font-semibold tabular-nums">
                  {total === undefined ? t('todoUnavailable') : total}
                </span>
              </Link>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}

export default async function DashboardPage() {
  const t = await getTranslations('Dashboard');
  return (
    <>
      <PageHeader title={t('title')} intro={t('intro')} />
      <Suspense fallback={<div className="mb-4 h-28 animate-pulse rounded-xl bg-muted" />}>
        <ModerationQueues />
      </Suspense>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <Stats />
      </Suspense>
    </>
  );
}
