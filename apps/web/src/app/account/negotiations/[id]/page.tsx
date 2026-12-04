import {
  catalogLabels,
  formatDateLome,
  formatDateTimeLome,
  formatQuantity,
  formatXof,
} from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import { ContactButton } from '@/components/messaging';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import { getNegotiation } from '@/lib/trade';
import { cn } from '@/lib/utils';
import { NegotiationActions } from './negotiation-actions';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Trade');
  return { title: t('title') };
}

/** Négociation : fil des offres et actions de la partie dont c'est le tour. */
export default async function NegotiationPage({
  params,
  searchParams,
}: PageProps<'/account/negotiations/[id]'>) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!isListingId(id)) notFound();
  const [t, locale, catalog, result] = await Promise.all([
    getTranslations('Trade'),
    getLocale(),
    getCatalog(),
    getNegotiation(id),
  ]);
  if (!result.ok) {
    if (result.problem.code === 'NEGOTIATION_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const negotiation = result.data;
  const labels = catalogLabels(catalog, locale);
  const unit = labels.unit(negotiation.unitCode);
  const open = negotiation.status === 'OPEN';
  const role = negotiation.viewerRole ?? 'BUYER';
  const other = role === 'BUYER' ? negotiation.seller : negotiation.buyer;
  const last = negotiation.lastOffer;

  return (
    <>
      {query.sent ? <Alert tone="success">{t('offerSent')}</Alert> : null}
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">
          {labels.product(negotiation.productCode)}
        </h1>
        <p
          className={cn(
            'font-semibold',
            negotiation.yourTurn ? 'text-primary' : 'text-muted-foreground',
          )}
        >
          {open
            ? negotiation.yourTurn
              ? t('yourTurn')
              : t('theirTurn')
            : t(`negotiationStatuses.${negotiation.status ?? 'OPEN'}`)}
        </p>
        {other?.displayName ? (
          <p className="text-muted-foreground">
            {role === 'BUYER'
              ? t('withSeller', { name: other.displayName })
              : t('withBuyer', { name: other.displayName })}
          </p>
        ) : null}
        {open ? (
          <p className="text-sm text-muted-foreground">
            {t('expiresAt', { date: formatDateLome(negotiation.expiresAt ?? '') })}
          </p>
        ) : null}
      </header>
      <ol className="flex flex-col gap-3" aria-label={t('thread')}>
        {(negotiation.offers ?? []).map((offer) => {
          const mine = offer.author === role;
          return (
            <li
              key={offer.id}
              className={cn(
                'flex max-w-xl flex-col gap-1 rounded-2xl border p-4',
                mine ? 'self-end bg-success-soft' : 'self-start bg-card',
              )}
            >
              <span className="text-sm text-muted-foreground">
                {mine ? t('you') : t(`roles.${offer.author ?? 'BUYER'}`)} ·{' '}
                {formatDateTimeLome(offer.createdAt ?? '')}
              </span>
              <span className="font-semibold">
                {t('offerLine', {
                  quantity: formatQuantity(offer.quantity ?? '0'),
                  unit,
                  price: formatXof(offer.unitPriceXof ?? 0),
                })}
              </span>
              <span>{t('offerTotal', { total: formatXof(offer.totalXof ?? 0) })}</span>
              {offer.deliveryDate ? (
                <span>{t('deliveryOn', { date: formatDateLome(offer.deliveryDate) })}</span>
              ) : null}
              {offer.note ? (
                <span className="whitespace-pre-line text-muted-foreground">« {offer.note} »</span>
              ) : null}
            </li>
          );
        })}
      </ol>
      {negotiation.status === 'AGREED' && negotiation.orderId ? (
        <Link
          href={`/account/orders/${negotiation.orderId}`}
          className={cn(buttonVariants(), 'w-fit')}
        >
          {t('viewOrder')}
        </Link>
      ) : null}
      {open ? (
        <Card>
          <NegotiationActions
            id={id}
            version={negotiation.version ?? 0}
            canAnswer={negotiation.yourTurn === true}
            unitLabel={unit}
            lastOffer={
              last
                ? {
                    id: last.id ?? '',
                    quantity: last.quantity ?? '',
                    unitPriceXof: last.unitPriceXof ?? 0,
                    totalXof: last.totalXof ?? 0,
                    deliveryDate: last.deliveryDate ?? null,
                  }
                : null
            }
          />
        </Card>
      ) : null}
      {negotiation.purchaseRequestId && negotiation.seller?.id ? (
        <ContactButton
          purchaseRequestId={negotiation.purchaseRequestId}
          sellerId={negotiation.seller.id}
          {...(other?.displayName ? { name: other.displayName } : {})}
        />
      ) : null}
      <Link
        href={`/account/requests/${negotiation.purchaseRequestId}`}
        className="w-fit underline underline-offset-4"
      >
        {t('viewRequest')}
      </Link>
    </>
  );
}
