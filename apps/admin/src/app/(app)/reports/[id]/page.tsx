import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Suspense, type ReactNode } from 'react';
import { cn } from 'cn';
import { ReportDecision } from '@/components/moderation-actions';
import { Facts } from '@/components/queue-filters';
import { Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Badge, Card, CardTitle } from '@/components/ui/card';
import { adminApi, getMe, problemCode } from '@/lib/admin-session';
import { dateTime } from '@/lib/format';
import { moderationTone, reportActionsFor } from '@/lib/moderation';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

/**
 * Fiche d'un signalement. Pour un message, le backend renvoie le message et ses 5 précédents,
 * et journalise la consultation (ADR 0012, D4-A).
 */
async function ReportDetail({ id }: { id: string }) {
  const me = await getMe();
  const permissions = me.permissions ?? [];
  if (!permissions.includes(PERMISSIONS.reportReview)) return <Forbidden />;
  const [t, tStatus, tTarget, tReason, tResolution, tContent, tCommon] = await Promise.all([
    getTranslations('Reports'),
    getTranslations('ReportStatus'),
    getTranslations('ReportTargetType'),
    getTranslations('ReportReason'),
    getTranslations('ReportResolution'),
    getTranslations('ContentStatus'),
    getTranslations('Common'),
  ]);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/reports/{id}', { params: { path: { id } } });
  if (response.status === 404) notFound();
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }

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
  const target = data.targetType ? tTarget(data.targetType) : tCommon('none');
  const reportedName = data.reportedUser?.displayName ?? tCommon('none');
  const actions = reportActionsFor(data, permissions);
  const contentStatus = data.content?.status;

  return (
    <>
      <PageHeader
        title={t('detailTitle', { target, name: reportedName })}
        actions={
          actions.length > 0 ? (
            <ReportDecision id={id} actions={actions} reportedName={reportedName} />
          ) : undefined
        }
      />
      <div className="flex flex-col gap-4">
        <Card>
          <CardTitle className="sr-only">{t('report')}</CardTitle>
          <Facts
            items={[
              {
                label: t('status'),
                value: data.status ? (
                  <Badge tone={moderationTone(data.status)}>{tStatus(data.status)}</Badge>
                ) : (
                  tCommon('none')
                ),
              },
              { label: t('reportedAt'), value: dateTime(data.createdAt, tCommon('none')) },
              { label: t('targetType'), value: target },
              { label: t('reason'), value: data.reason ? tReason(data.reason) : tCommon('none') },
              { label: t('reportedUser'), value: person(data.reportedUser) },
              { label: t('reporter'), value: person(data.reporter) },
              { label: t('comment'), value: data.comment || tCommon('none') },
              {
                label: t('openReportsOnTarget'),
                value: String(data.openReportsOnTarget ?? 0),
              },
              ...(data.status !== 'OPEN'
                ? [
                    {
                      label: t('resolution'),
                      value: data.resolution ? tResolution(data.resolution) : tCommon('none'),
                    },
                    { label: t('resolutionNote'), value: data.resolutionNote || tCommon('none') },
                    { label: t('resolvedAt'), value: dateTime(data.resolvedAt, tCommon('none')) },
                  ]
                : []),
            ]}
          />
        </Card>

        {data.content ? (
          <Card>
            <CardTitle className="mb-3">{t('content')}</CardTitle>
            <Facts
              items={[
                { label: t('product'), value: data.content.productCode ?? tCommon('none') },
                {
                  label: t('contentStatus'),
                  value: contentStatus
                    ? tContent.has(contentStatus)
                      ? tContent(contentStatus)
                      : contentStatus
                    : tCommon('none'),
                },
                { label: t('contentText'), value: data.content.text || tCommon('none') },
              ]}
            />
          </Card>
        ) : null}

        {data.messages && data.messages.length > 0 ? (
          <Card>
            <CardTitle>{t('messages')}</CardTitle>
            <p className="mt-1 mb-3 text-sm text-muted-foreground">{t('messagesNotice')}</p>
            <ol className="flex flex-col gap-2">
              {data.messages.map((message) => (
                <li
                  key={message.id}
                  className={cn(
                    'rounded-lg border p-3 text-sm',
                    message.reported && 'border-amber-400 bg-amber-50 dark:bg-amber-950',
                  )}
                >
                  <p className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                    <span className="font-medium text-foreground">
                      {message.author?.displayName ?? tCommon('none')}
                    </span>
                    <span>{dateTime(message.createdAt, '')}</span>
                    {message.reported ? <Badge tone="warning">{t('reportedMessage')}</Badge> : null}
                    {message.hidden ? <Badge tone="danger">{t('hiddenMessage')}</Badge> : null}
                    {message.deleted ? <Badge>{t('deletedMessage')}</Badge> : null}
                  </p>
                  <p className="mt-1 whitespace-pre-wrap">{message.body}</p>
                </li>
              ))}
            </ol>
          </Card>
        ) : null}
      </div>
    </>
  );
}

export default async function ReportPage({ params }: PageProps<'/reports/[id]'>) {
  const [{ id }, t] = await Promise.all([params, getTranslations('Reports')]);
  if (!uuidSchema.safeParse(id).success) notFound();
  return (
    <>
      <Link href="/reports" className="mb-4 inline-block text-sm underline underline-offset-4">
        ← {t('title')}
      </Link>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <ReportDetail id={id} />
      </Suspense>
    </>
  );
}
