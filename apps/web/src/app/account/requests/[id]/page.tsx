import { formatDateLome, formatDateTimeLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { ContactButton } from '@/components/messaging';
import { ProblemText } from '@/components/problem-text';
import { requestText } from '@/components/request-card';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import {
  availableActions,
  getPurchaseRequest,
  type PurchaseRequest,
} from '@/lib/purchase-requests';
import { getMyNegotiations } from '@/lib/trade';
import { RequestActions } from './request-actions';
import { PartyCard } from '@/components/party-card';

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
  const [t, tm, catalog, result] = await Promise.all([
    getTranslations('Requests'),
    getTranslations('Trade'),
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
  const contactName = (request.viewerRole === 'BUYER' ? request.seller : request.buyer)
    ?.displayName;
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
      <PartyCard
        title={tm(`roles.${request.viewerRole === 'BUYER' ? 'SELLER' : 'BUYER'}`)}
        party={request.viewerRole === 'BUYER' ? request.seller : request.buyer}
      />
      {request.listingId ? (
        <Link
          href={`/annonces/${request.listingId}`}
          className="w-fit underline underline-offset-4"
        >
          {t('viewListing')}
        </Link>
      ) : null}
      <TradeLinks request={request} />
      {request.kind !== 'OPEN' && request.id ? (
        <ContactButton
          purchaseRequestId={request.id}
          {...(contactName ? { name: contactName } : {})}
        />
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

/**
 * Suite d'une demande : faire une offre (demande acceptée), proposer son produit (besoin, côté
 * producteur), ou voir les propositions reçues (besoin, côté acheteur).
 */
async function TradeLinks({ request }: { request: PurchaseRequest }) {
  const targeted = request.kind !== 'OPEN';
  if (targeted && request.status !== 'ACCEPTED') return null;
  const [t, negotiations] = await Promise.all([
    getTranslations('Trade'),
    getMyNegotiations(null, request.id ?? ''),
  ]);
  if (!negotiations.ok) return null;
  const items = negotiations.data.items ?? [];
  if (!targeted && request.viewerRole === 'BUYER') {
    return items.length > 0 ? (
      <Link
        href={`/account/negotiations?purchaseRequestId=${request.id}`}
        className={`${buttonVariants()} w-fit`}
      >
        {t('viewProposals', { count: items.length })}
      </Link>
    ) : (
      <p className="text-muted-foreground">{t('noProposals')}</p>
    );
  }
  const existing = items[0];
  if (existing) {
    return (
      <Link href={`/account/negotiations/${existing.id}`} className={`${buttonVariants()} w-fit`}>
        {t('viewNegotiation')}
      </Link>
    );
  }
  if (!targeted && request.status !== 'OPEN') return null;
  return (
    <div className="flex flex-col gap-3">
      <p className="text-muted-foreground">{targeted ? t('makeOfferHint') : t('proposeHint')}</p>
      <Link
        href={`/account/negotiations/new?purchaseRequestId=${request.id}`}
        className={`${buttonVariants()} w-fit`}
      >
        {targeted ? t('makeOffer') : t('propose')}
      </Link>
    </div>
  );
}
