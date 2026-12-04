import { catalogLabels, formatDateLome, formatQuantity, formatXof } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import { cache } from 'react';
import { ProblemText } from '@/components/problem-text';
import { PartyCard } from '@/components/party-card';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog, getListing } from '@/lib/listings';
import { reportHref } from '@/lib/report-href';

/** Une seule requête au backend pour les métadonnées et la page. */
const loadListing = cache(async (id: string) => {
  if (!isListingId(id)) notFound();
  const result = await getListing(id);
  if (
    !result.ok &&
    (result.problem.code === 'LISTING_NOT_FOUND' || result.problem.status === 404)
  ) {
    notFound();
  }
  return result;
});

export async function generateMetadata({ params }: PageProps<'/annonces/[id]'>): Promise<Metadata> {
  const { id } = await params;
  const [t, locale, catalog, result] = await Promise.all([
    getTranslations('Listings'),
    getLocale(),
    getCatalog(),
    loadListing(id),
  ]);
  if (!result.ok) return { title: t('title') };
  return { title: catalogLabels(catalog, locale).product(result.data.productCode) };
}

/** Fiche publique d'une annonce : photos, prix demandé, quantité, disponibilité, lieu, vendeur. */
export default async function ListingPage({ params }: PageProps<'/annonces/[id]'>) {
  const { id } = await params;
  const [t, locale, catalog, result] = await Promise.all([
    getTranslations('Listings'),
    getLocale(),
    getCatalog(),
    loadListing(id),
  ]);

  if (!result.ok) {
    return (
      <main className="mx-auto w-full max-w-3xl flex-1 px-4 py-8">
        <ErrorState title={t('detailError')}>
          <ProblemText problem={result.problem} />
        </ErrorState>
      </main>
    );
  }

  const listing = result.data;
  const labels = catalogLabels(catalog, locale);
  const product = labels.product(listing.productCode);
  const unit = labels.unit(listing.unitCode);
  const photos = listing.photos ?? [];

  return (
    <main className="mx-auto flex w-full max-w-3xl flex-1 flex-col gap-6 px-4 py-8">
      <Link href="/annonces" className="w-fit underline underline-offset-4">
        {t('back')}
      </Link>
      {listing.status === 'REMOVED' ? (
        <Alert tone="danger">
          {[t('removed'), listing.removalReason].filter(Boolean).join(' ')}
        </Alert>
      ) : null}
      <header>
        <p className="text-muted-foreground">{labels.category(listing.categoryCode)}</p>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{product}</h1>
      </header>
      {photos.length > 0 ? (
        <ul
          className="flex snap-x gap-3 overflow-x-auto pb-2"
          aria-label={t('photos', { count: photos.length })}
        >
          {photos.map((photo, index) => (
            <li key={photo.id} className="shrink-0 snap-start">
              {/* Photo réduite par le serveur (1280 px, sans métadonnées) ; URL signée. */}
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={photo.displayUrl}
                alt={t('photoN', { n: index + 1, total: photos.length })}
                width={photo.width}
                height={photo.height}
                loading={index === 0 ? 'eager' : 'lazy'}
                className="h-72 w-auto max-w-[85vw] rounded-2xl bg-muted object-cover sm:h-96"
              />
            </li>
          ))}
        </ul>
      ) : null}
      <Card>
        <p className="text-2xl font-bold text-primary">
          {t('pricePerUnit', { price: formatXof(listing.priceXof ?? 0), unit })}
        </p>
        <p className="text-muted-foreground">
          {t('askedPrice')} {listing.negotiable ? t('negotiable') : t('fixedPrice')}
        </p>
      </Card>
      <Card>
        <dl className="grid gap-4 sm:grid-cols-2">
          <Fact
            label={t('quantity')}
            value={`${formatQuantity(listing.quantity ?? '0')} × ${unit}`}
          />
          {listing.quantityBaseKg ? (
            <Fact label={t('quantityKg')} value={`${formatQuantity(listing.quantityBaseKg)} kg`} />
          ) : null}
          <Fact
            label={t('available')}
            value={
              listing.availableUntil
                ? t('availableBetween', {
                    from: formatDateLome(listing.availableFrom ?? ''),
                    until: formatDateLome(listing.availableUntil),
                  })
                : t('availableFrom', { from: formatDateLome(listing.availableFrom ?? '') })
            }
          />
          <Fact
            label={t('place')}
            value={[listing.locality, labels.region(listing.regionCode)].filter(Boolean).join(', ')}
          />
        </dl>
      </Card>
      {listing.description ? (
        <Card>
          <h2 className="font-semibold">{t('description')}</h2>
          <p className="whitespace-pre-line">{listing.description}</p>
        </Card>
      ) : null}
      <PartyCard title={t('seller')} party={listing.seller} />
      {listing.status === 'PUBLISHED' ? (
        <div className="flex flex-col gap-2">
          <Link
            href={`/account/requests/new?listingId=${listing.id}`}
            className={buttonVariants({ className: 'self-start' })}
          >
            {t('requestThis')}
          </Link>
          <p className="text-sm text-muted-foreground">{t('requestThisHint')}</p>
        </div>
      ) : null}
      <Link
        href={reportHref('LISTING', listing.id ?? id, product)}
        className="w-fit text-sm underline underline-offset-4"
      >
        {t('report')}
      </Link>
    </main>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="font-medium">{value}</dd>
    </div>
  );
}
