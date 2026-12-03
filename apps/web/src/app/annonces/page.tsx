import { catalogLabels } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { getLocale, getTranslations } from 'next-intl/server';
import { ListingCard } from '@/components/listing-card';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { buttonVariants } from '@/components/ui/button';
import { Input, Label } from '@/components/ui/input';
import { parseSearchParams, searchHref, type WebSearchFilters } from '@/lib/listing-search';
import { getCatalog, searchListings, type Catalog } from '@/lib/listings';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Listings');
  return { title: t('title') };
}

const selectClass =
  'h-12 w-full rounded-lg border-[1.5px] border-input bg-card px-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30';

/**
 * Recherche publique des annonces, rendue côté serveur. Les filtres sont dans l'URL (formulaire
 * GET) : la page fonctionne sans JavaScript et une recherche se partage par lien.
 */
export default async function ListingsPage({ searchParams }: PageProps<'/annonces'>) {
  const filters = parseSearchParams(await searchParams);
  const [t, locale, catalog, result] = await Promise.all([
    getTranslations('Listings'),
    getLocale(),
    getCatalog(),
    searchListings(filters),
  ]);
  const labels = catalogLabels(catalog, locale);

  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-6 px-4 py-8">
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
        <p className="text-muted-foreground">{t('intro')}</p>
      </header>
      <div className="grid gap-6 lg:grid-cols-[18rem_1fr]">
        <Filters filters={filters} catalog={catalog} labels={labels} />
        <section aria-labelledby="results-title" className="flex flex-col gap-4">
          <h2 id="results-title" className="sr-only">
            {t('resultsTitle')}
          </h2>
          {!result.ok ? (
            <ErrorState title={t('loadError')}>
              <ProblemText problem={result.problem} />
            </ErrorState>
          ) : (result.data.items ?? []).length === 0 ? (
            <EmptyState
              title={t('empty')}
              action={
                <Link href="/annonces" className={buttonVariants({ variant: 'outline' })}>
                  {t('clear')}
                </Link>
              }
            />
          ) : (
            <>
              <p role="status" className="text-muted-foreground">
                {t('results', { count: result.data.totalElements ?? 0 })}
              </p>
              <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
                {(result.data.items ?? []).map((listing) => (
                  <ListingCard key={listing.id} listing={listing} labels={labels} />
                ))}
              </ul>
              <Pagination filters={filters} totalPages={result.data.totalPages ?? 1} />
            </>
          )}
        </section>
      </div>
    </main>
  );
}

async function Filters({
  filters,
  catalog,
  labels,
}: {
  filters: WebSearchFilters;
  catalog: Catalog | undefined;
  labels: ReturnType<typeof catalogLabels>;
}) {
  const t = await getTranslations('Listings');
  return (
    <form
      method="get"
      action="/annonces"
      className="flex flex-col gap-4 rounded-2xl border bg-card p-4"
      role="search"
    >
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="q">{t('search')}</Label>
        <Input
          id="q"
          name="q"
          type="search"
          defaultValue={filters.q}
          placeholder={t('searchPlaceholder')}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="categoryCode">{t('category')}</Label>
        <select
          id="categoryCode"
          name="categoryCode"
          defaultValue={filters.categoryCode ?? ''}
          className={selectClass}
        >
          <option value="">{t('all')}</option>
          {(catalog?.categories ?? []).map((category) => (
            <option key={category.code} value={category.code}>
              {labels.category(category.code)}
            </option>
          ))}
        </select>
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="productCode">{t('product')}</Label>
        <select
          id="productCode"
          name="productCode"
          defaultValue={filters.productCode ?? ''}
          className={selectClass}
        >
          <option value="">{t('all')}</option>
          {(catalog?.categories ?? []).map((category) => (
            <optgroup key={category.code} label={labels.category(category.code)}>
              {(category.products ?? []).map((product) => (
                <option key={product.code} value={product.code}>
                  {labels.product(product.code)}
                </option>
              ))}
            </optgroup>
          ))}
        </select>
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="regionCode">{t('region')}</Label>
        <select
          id="regionCode"
          name="regionCode"
          defaultValue={filters.regionCode ?? ''}
          className={selectClass}
        >
          <option value="">{t('all')}</option>
          {(catalog?.regions ?? []).map((region) => (
            <option key={region.code} value={region.code}>
              {labels.region(region.code)}
            </option>
          ))}
        </select>
      </div>
      <fieldset className="flex flex-col gap-1.5">
        <legend className="text-base font-semibold">{t('price')}</legend>
        <div className="grid grid-cols-2 gap-2">
          <div className="flex flex-col gap-1">
            <Label htmlFor="minPriceXof" className="text-sm font-normal">
              {t('minPrice')}
            </Label>
            <Input
              id="minPriceXof"
              name="minPriceXof"
              inputMode="numeric"
              defaultValue={filters.minPriceXof ?? ''}
            />
          </div>
          <div className="flex flex-col gap-1">
            <Label htmlFor="maxPriceXof" className="text-sm font-normal">
              {t('maxPrice')}
            </Label>
            <Input
              id="maxPriceXof"
              name="maxPriceXof"
              inputMode="numeric"
              defaultValue={filters.maxPriceXof ?? ''}
            />
          </div>
        </div>
      </fieldset>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="sort">{t('sort')}</Label>
        <select id="sort" name="sort" defaultValue={filters.sort} className={selectClass}>
          <option value="recent">{t('sorts.recent')}</option>
          <option value="priceAsc">{t('sorts.priceAsc')}</option>
          <option value="priceDesc">{t('sorts.priceDesc')}</option>
        </select>
      </div>
      <button type="submit" className={buttonVariants({ size: 'lg' })}>
        {t('apply')}
      </button>
      <Link href="/annonces" className="text-center underline underline-offset-4">
        {t('clear')}
      </Link>
    </form>
  );
}

async function Pagination({
  filters,
  totalPages,
}: {
  filters: WebSearchFilters;
  totalPages: number;
}) {
  if (totalPages <= 1) return null;
  const t = await getTranslations('Listings');
  const previous = filters.page > 1 ? searchHref(filters, filters.page - 1) : null;
  const next = filters.page < totalPages ? searchHref(filters, filters.page + 1) : null;
  return (
    <nav aria-label={t('pagination')} className="flex items-center justify-between gap-2">
      {previous ? (
        <Link href={previous} className={buttonVariants({ variant: 'outline' })} rel="prev">
          {t('previous')}
        </Link>
      ) : (
        <span />
      )}
      <span className="text-muted-foreground">
        {t('page', { page: filters.page, total: totalPages })}
      </span>
      {next ? (
        <Link href={next} className={buttonVariants({ variant: 'outline' })} rel="next">
          {t('next')}
        </Link>
      ) : (
        <span />
      )}
    </nav>
  );
}
