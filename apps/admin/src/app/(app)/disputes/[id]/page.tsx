import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Suspense, type ReactNode } from 'react';
import { formatXof } from '@agriconnect/shared';
import { DisputeClosing } from '@/components/moderation-actions';
import { Facts } from '@/components/queue-filters';
import { Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Badge, Card, CardTitle } from '@/components/ui/card';
import { adminApi, getMe, problemCode } from '@/lib/admin-session';
import { dateTime } from '@/lib/format';
import { moderationTone } from '@/lib/moderation';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

/** Fiche d'un litige et de la commande concernée ; médiation seulement (aucun remboursement). */
async function DisputeDetail({ id }: { id: string }) {
  const me = await getMe();
  const permissions = me.permissions ?? [];
  if (!permissions.includes(PERMISSIONS.disputeManage)) return <Forbidden />;
  const [t, tStatus, tOrder, tCommon] = await Promise.all([
    getTranslations('Disputes'),
    getTranslations('DisputeStatus'),
    getTranslations('OrderStatus'),
    getTranslations('Common'),
  ]);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/disputes/{id}', { params: { path: { id } } });
  if (response.status === 404) notFound();
  if (!data?.dispute) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const { dispute, order } = data;
  const person = (value: { id?: string; displayName?: string } | undefined): ReactNode => {
    const name = value?.displayName ?? tCommon('none');
    return value?.id && permissions.includes(PERMISSIONS.userRead) ? (
      <Link href={`/users/${value.id}`} className="underline underline-offset-4">
        {name}
      </Link>
    ) : (
      name
    );
  };
  const orderStatus = order?.status;

  return (
    <>
      <PageHeader
        title={t('detailTitle', {
          by: dispute.openedBy?.displayName ?? '',
          against: dispute.against?.displayName ?? '',
        })}
        intro={t('mediationNotice')}
        actions={dispute.status === 'OPEN' ? <DisputeClosing id={id} /> : undefined}
      />
      <div className="flex flex-col gap-4">
        <Card>
          <CardTitle className="sr-only">{t('dispute')}</CardTitle>
          <Facts
            items={[
              {
                label: t('status'),
                value: dispute.status ? (
                  <Badge tone={moderationTone(dispute.status)}>{tStatus(dispute.status)}</Badge>
                ) : (
                  tCommon('none')
                ),
              },
              { label: t('openedAt'), value: dateTime(dispute.createdAt, tCommon('none')) },
              { label: t('openedBy'), value: person(dispute.openedBy) },
              { label: t('against'), value: person(dispute.against) },
              { label: t('description'), value: dispute.description || tCommon('none') },
              ...(dispute.status !== 'OPEN'
                ? [
                    { label: t('conclusion'), value: dispute.conclusion || tCommon('none') },
                    { label: t('closedAt'), value: dateTime(dispute.closedAt, tCommon('none')) },
                  ]
                : []),
            ]}
          />
        </Card>
        <Card>
          <CardTitle className="mb-3">{t('order')}</CardTitle>
          {order ? (
            <Facts
              items={[
                {
                  label: t('orderStatus'),
                  value: orderStatus
                    ? tOrder.has(orderStatus)
                      ? tOrder(orderStatus)
                      : orderStatus
                    : tCommon('none'),
                },
                {
                  label: t('orderTotal'),
                  value: order.totalXof === undefined ? tCommon('none') : formatXof(order.totalXof),
                },
                { label: t('orderEndedAt'), value: dateTime(order.endedAt, tCommon('none')) },
                {
                  label: t('orderId'),
                  value: <span className="font-mono text-xs">{order.id}</span>,
                },
              ]}
            />
          ) : (
            <p className="text-sm text-muted-foreground">{t('orderUnavailable')}</p>
          )}
        </Card>
      </div>
    </>
  );
}

export default async function DisputePage({ params }: PageProps<'/disputes/[id]'>) {
  const [{ id }, t] = await Promise.all([params, getTranslations('Disputes')]);
  if (!uuidSchema.safeParse(id).success) notFound();
  return (
    <>
      <Link href="/disputes" className="mb-4 inline-block text-sm underline underline-offset-4">
        ← {t('title')}
      </Link>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <DisputeDetail id={id} />
      </Suspense>
    </>
  );
}
