import { catalogLabels } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Card } from '@/components/ui/card';
import { getMe } from '@/lib/account';
import { isListingId } from '@/lib/listing-search';
import { getCatalog, getListing } from '@/lib/listings';
import { RequestForm } from './request-form';

export async function generateMetadata({
  searchParams,
}: PageProps<'/account/requests/new'>): Promise<Metadata> {
  const [t, params] = await Promise.all([getTranslations('Requests'), searchParams]);
  return { title: params.listingId ? t('newTitle') : t('newNeedTitle') };
}

/**
 * Nouvelle demande : ciblée (`?listingId=`, depuis une fiche d'annonce) ou besoin ouvert. Réservé
 * aux comptes acheteurs ; le backend refuse aussi sa propre annonce ou une annonce indisponible.
 */
export default async function NewRequestPage({ searchParams }: PageProps<'/account/requests/new'>) {
  const [t, locale, catalog, me, params] = await Promise.all([
    getTranslations('Requests'),
    getLocale(),
    getCatalog(),
    getMe(),
    searchParams,
  ]);
  const listingId = typeof params.listingId === 'string' ? params.listingId : null;
  if (listingId !== null && !isListingId(listingId)) notFound();
  const listing = listingId ? await getListing(listingId) : null;
  if (listing && !listing.ok) {
    if (listing.problem.code === 'LISTING_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('listingError')}>
        <ProblemText problem={listing.problem} />
      </ErrorState>
    );
  }
  const labels = catalogLabels(catalog, locale);
  const title = listingId ? t('newTitle') : t('newNeedTitle');

  if (me.ok && !(me.data.roles ?? []).includes('BUYER')) {
    return (
      <>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{title}</h1>
        <ErrorState title={t('buyersOnly')} />
      </>
    );
  }

  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{title}</h1>
        <p className="text-muted-foreground">{listingId ? t('newHint') : t('newNeedHint')}</p>
      </header>
      {listing?.ok ? (
        <Card>
          <p className="font-semibold">{labels.product(listing.data.productCode)}</p>
          <Link
            href={`/annonces/${listing.data.id}`}
            className="w-fit underline underline-offset-4"
          >
            {t('viewListing')}
          </Link>
        </Card>
      ) : null}
      <RequestForm
        listingId={listingId}
        defaultUnit={listing?.ok ? (listing.data.unitCode ?? '') : ''}
        categories={(catalog?.categories ?? []).map((category) => ({
          code: category.code ?? '',
          label: labels.category(category.code),
          products: (category.products ?? []).map((product) => ({
            code: product.code ?? '',
            label: labels.product(product.code),
          })),
        }))}
        units={(catalog?.units ?? []).map((unit) => ({
          code: unit.code ?? '',
          label: labels.unit(unit.code),
        }))}
        regions={(catalog?.regions ?? []).map((region) => ({
          code: region.code ?? '',
          label: labels.region(region.code),
        }))}
      />
    </>
  );
}
