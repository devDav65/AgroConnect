import { formatDateLome, formatDateTimeLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { requestText } from '@/components/request-card';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import { availableActions, getPurchaseRequest } from '@/lib/purchase-requests';
import { RequestActions } from './request-actions';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Requests');
  return { title: t('title') };
}

/** Fiche d'une demande : détail, statut et actions de la partie concernée. */
export default async function RequestPage({
  params,
  searchParams,
}: PageProps<'/account/requests/[id]'>) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!isListingId(id)) notFound();
  const [t, catalog, result] = await Promise.all([
    getTranslations('Requests'),
    getCatalog(),
    getPurchaseRequest(id),
  ]);
  if (!result.ok) {
    if (result.problem.code === 'PURCHASE_REQUEST_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const request = result.data;
  const text = await requestText(request, catalog);
  const active = request.status === 'PENDING' || request.status === 'OPEN';
  const hint = t.has(`statusHints.${request.viewerRole}.${request.status}`)
    ? t(`statusHints.${request.viewerRole}.${request.status}`)
    : null;
  return (
    <>
      {query.sent ? (
        <Alert tone="success">{request.kind === 'OPEN' ? t('published') : t('sent')}</Alert>
      ) : null}
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{text.title}</h1>
        <p className="font-semibold text-primary">{text.status}</p>
        {hint ? <p className="text-muted-foreground">{hint}</p> : null}
      </header>
      <Card>
        <ul className="flex flex-col gap-1">
          {text.facts.map((fact) => (
            <li key={fact}>{fact}</li>
          ))}
        </ul>
        {request.proposedPriceXof != null ? (
          <p className="text-sm text-muted-foreground">{t('proposedPriceNote')}</p>
        ) : null}
        <p className="text-sm text-muted-foreground">
          {t('createdAt', { date: formatDateTimeLome(request.createdAt ?? '') })}
        </p>
        {active ? (
          <p className="text-sm text-muted-foreground">
            {t('expiresAt', { date: formatDateLome(request.expiresAt ?? '') })}
          </p>
        ) : null}
      </Card>
      {request.message ? (
        <Card>
          <h2 className="font-semibold">{t('messageLabel')}</h2>
          <p className="whitespace-pre-line">{request.message}</p>
        </Card>
      ) : null}
      {request.listingId ? (
        <Link
          href={`/annonces/${request.listingId}`}
          className="w-fit underline underline-offset-4"
        >
          {t('viewListing')}
        </Link>
      ) : null}
      {request.status === 'ACCEPTED' ? (
        <p className="text-muted-foreground">{t('nextStepSoon')}</p>
      ) : null}
      <RequestActions
        id={id}
        actions={availableActions(request).map((action) =>
          action === 'cancel' && request.kind === 'OPEN' ? 'close' : action,
        )}
      />
    </>
  );
}
