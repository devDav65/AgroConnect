import { catalogLabels, formatQuantity, formatXof } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { buttonVariants } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog, getListing, type Listing } from '@/lib/listings';
import { getPurchaseRequest } from '@/lib/purchase-requests';
import { getMyListings } from '@/lib/trade';
import { NewOffer } from './new-offer';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Trade');
  return { title: t('newTitle') };
}

/**
 * Première offre (`?purchaseRequestId=`) : sur une demande ciblée acceptée (annonce de la
 * demande), ou sur un besoin ouvert (une de mes annonces publiées du même produit).
 */
export default async function NewNegotiationPage({
  searchParams,
}: PageProps<'/account/negotiations/new'>) {
  const params = await searchParams;
  const requestId = typeof params.purchaseRequestId === 'string' ? params.purchaseRequestId : '';
  if (!isListingId(requestId)) notFound();
  const [t, locale, catalog, request] = await Promise.all([
    getTranslations('Trade'),
    getLocale(),
    getCatalog(),
    getPurchaseRequest(requestId),
  ]);
  if (!request.ok) {
    if (request.problem.code === 'PURCHASE_REQUEST_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={request.problem} />
      </ErrorState>
    );
  }
  const labels = catalogLabels(catalog, locale);
  const need = request.data.kind === 'OPEN';
  let listings: Listing[];
  if (need) {
    const mine = await getMyListings();
    if (!mine.ok) {
      return (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={mine.problem} />
        </ErrorState>
      );
    }
    listings = (mine.data.items ?? []).filter(
      (listing) =>
        listing.status === 'PUBLISHED' && listing.productCode === request.data.productCode,
    );
  } else {
    const listing = await getListing(request.data.listingId ?? '');
    if (!listing.ok) {
      return (
        <ErrorState title={t('listingUnavailable')}>
          <ProblemText problem={listing.problem} />
        </ErrorState>
      );
    }
    listings = [listing.data];
  }
  const product = labels.product(request.data.productCode);

  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('newTitle')}</h1>
        <p className="text-muted-foreground">{t('newHint')}</p>
      </header>
      <Card>
        <p className="font-semibold">{product}</p>
        <p className="text-sm text-muted-foreground">
          {t('requestFacts', {
            quantity: formatQuantity(request.data.quantity ?? '0'),
            unit: labels.unit(request.data.unitCode),
          })}
        </p>
        <Link
          href={`/account/requests/${requestId}`}
          className="w-fit underline underline-offset-4"
        >
          {t('viewRequest')}
        </Link>
      </Card>
      {listings.length === 0 ? (
        <EmptyState
          title={t('noListingForNeed', { product })}
          action={
            <Link href="/account" className={buttonVariants({ variant: 'outline' })}>
              {t('backToAccount')}
            </Link>
          }
        >
          {t('noListingForNeedHint')}
        </EmptyState>
      ) : (
        <NewOffer
          purchaseRequestId={requestId}
          sendListingId={need}
          request={{
            unitCode: request.data.unitCode ?? '',
            quantity: request.data.quantity ?? '',
            proposedPriceXof: request.data.proposedPriceXof ?? null,
            neededBy: request.data.neededBy ?? null,
          }}
          listings={listings.map((listing) => ({
            id: listing.id ?? '',
            unitCode: listing.unitCode ?? '',
            unitLabel: labels.unit(listing.unitCode),
            priceXof: listing.priceXof ?? 0,
            summary: t('listingFacts', {
              quantity: formatQuantity(listing.quantity ?? '0'),
              unit: labels.unit(listing.unitCode),
              price: formatXof(listing.priceXof ?? 0),
            }),
          }))}
        />
      )}
    </>
  );
}
