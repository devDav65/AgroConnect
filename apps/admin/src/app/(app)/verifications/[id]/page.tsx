import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { IdentityDocuments } from '@/components/identity-documents';
import { VerificationDecision } from '@/components/moderation-actions';
import { Facts } from '@/components/queue-filters';
import { Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Badge, Card, CardTitle } from '@/components/ui/card';
import { adminApi, getMe, problemCode } from '@/lib/admin-session';
import { dateTime } from '@/lib/format';
import { moderationTone } from '@/lib/moderation';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

/**
 * Fiche d'une demande : chaque affichage obtient du backend des URL signées de 5 minutes et
 * consigne la consultation dans le journal d'audit.
 */
async function VerificationDetail({ id }: { id: string }) {
  const me = await getMe();
  const permissions = me.permissions ?? [];
  if (!permissions.includes(PERMISSIONS.verificationReview)) return <Forbidden />;
  const [t, tStatus, tCommon] = await Promise.all([
    getTranslations('Verifications'),
    getTranslations('VerificationReviewStatus'),
    getTranslations('Common'),
  ]);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/verifications/{id}', { params: { path: { id } } });
  if (response.status === 404) notFound();
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const name = data.displayName ?? tCommon('none');
  const applicant =
    data.userId && permissions.includes(PERMISSIONS.userRead) ? (
      <Link href={`/users/${data.userId}`} className="underline underline-offset-4">
        {name}
      </Link>
    ) : (
      name
    );

  return (
    <>
      <PageHeader
        title={t('detailTitle', { name })}
        actions={
          data.status === 'PENDING' ? <VerificationDecision id={id} name={name} /> : undefined
        }
      />
      <div className="flex flex-col gap-4">
        <Card>
          <CardTitle className="sr-only">{t('request')}</CardTitle>
          <Facts
            items={[
              { label: t('applicant'), value: applicant },
              {
                label: t('status'),
                value: data.status ? (
                  <Badge tone={moderationTone(data.status)}>{tStatus(data.status)}</Badge>
                ) : (
                  tCommon('none')
                ),
              },
              { label: t('submittedAt'), value: dateTime(data.submittedAt, tCommon('none')) },
              {
                label: t('consent'),
                value: t('consentValue', {
                  version: data.consentVersion ?? tCommon('none'),
                  date: dateTime(data.consentedAt, tCommon('none')),
                }),
              },
              { label: t('decidedAt'), value: dateTime(data.decidedAt, tCommon('none')) },
              {
                label: t('decidedBy'),
                value: data.decidedBy ? (
                  <span className="font-mono text-xs">{data.decidedBy}</span>
                ) : (
                  tCommon('none')
                ),
              },
              ...(data.rejectionReason
                ? [{ label: t('rejectionReason'), value: data.rejectionReason }]
                : []),
            ]}
          />
        </Card>
        <Card>
          <CardTitle className="mb-3">{t('documents')}</CardTitle>
          {data.documentsPurgedAt ? (
            <p className="text-sm text-muted-foreground">
              {t('documentsPurged', { date: dateTime(data.documentsPurgedAt, '') })}
            </p>
          ) : data.frontUrl || data.backUrl ? (
            <IdentityDocuments frontUrl={data.frontUrl} backUrl={data.backUrl} />
          ) : (
            <p className="text-sm text-muted-foreground">{t('noDocument')}</p>
          )}
        </Card>
      </div>
    </>
  );
}

export default async function VerificationPage({ params }: PageProps<'/verifications/[id]'>) {
  const [{ id }, t] = await Promise.all([params, getTranslations('Verifications')]);
  if (!uuidSchema.safeParse(id).success) notFound();
  return (
    <>
      <Link
        href="/verifications"
        className="mb-4 inline-block text-sm underline underline-offset-4"
      >
        ← {t('title')}
      </Link>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <VerificationDetail id={id} />
      </Suspense>
    </>
  );
}
