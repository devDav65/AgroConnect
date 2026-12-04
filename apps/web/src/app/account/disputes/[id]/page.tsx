import { formatDateTimeLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getDispute } from '@/lib/moderation';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Dispute');
  return { title: t('title') };
}

/** Litige : statut, description, parties et conclusion du support (médiation seulement). */
export default async function DisputePage({
  params,
  searchParams,
}: PageProps<'/account/disputes/[id]'>) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!isListingId(id)) notFound();
  const [t, result] = await Promise.all([getTranslations('Dispute'), getDispute(id)]);
  if (!result.ok) {
    if (result.problem.code === 'DISPUTE_NOT_FOUND' || result.problem.status === 404) notFound();
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const dispute = result.data;
  const status = dispute.status ?? 'OPEN';
  return (
    <>
      {query.created ? <Alert tone="success">{t('created')}</Alert> : null}
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
        <p className="font-semibold text-primary">{t(`statuses.${status}`)}</p>
        <p className="text-muted-foreground">{t(`statusHints.${status}`)}</p>
      </header>
      <Card className="flex flex-col gap-2">
        <p className="text-sm text-muted-foreground">
          {dispute.mine
            ? t('openedByYou', { date: formatDateTimeLome(dispute.createdAt ?? '') })
            : t('openedBy', {
                name: dispute.openedBy?.displayName ?? '',
                date: formatDateTimeLome(dispute.createdAt ?? ''),
              })}
        </p>
        <h2 className="font-semibold">{t('description')}</h2>
        <p className="whitespace-pre-line">{dispute.description}</p>
      </Card>
      {dispute.conclusion ? (
        <Card className="flex flex-col gap-2">
          <h2 className="font-semibold">{t('conclusion')}</h2>
          <p className="whitespace-pre-line">{dispute.conclusion}</p>
          {dispute.closedAt ? (
            <p className="text-sm text-muted-foreground">
              {t('closedAt', { date: formatDateTimeLome(dispute.closedAt) })}
            </p>
          ) : null}
        </Card>
      ) : null}
      <p className="text-sm text-muted-foreground">{t('mediation')}</p>
      <Link
        href={`/account/orders/${dispute.orderId}`}
        className="w-fit underline underline-offset-4"
      >
        {t('viewOrder')}
      </Link>
    </>
  );
}
