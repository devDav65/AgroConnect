import { catalogLabels } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { getLocale, getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { RequestList } from '@/components/request-card';
import { EmptyState, ErrorState } from '@/components/states';
import { Button } from '@/components/ui/button';
import { getCatalog } from '@/lib/listings';
import { getOpenNeeds } from '@/lib/purchase-requests';

const selectClass =
  'h-12 w-full rounded-lg border-[1.5px] border-input bg-card px-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Requests');
  return { title: t('needs') };
}

/** Besoins ouverts des acheteurs (producteur), filtre par région dans l'URL (sans JavaScript). */
export default async function OpenNeedsPage({ searchParams }: PageProps<'/account/needs'>) {
  const [t, locale, catalog, params] = await Promise.all([
    getTranslations('Requests'),
    getLocale(),
    getCatalog(),
    searchParams,
  ]);
  const regions = catalog?.regions ?? [];
  const raw = typeof params.regionCode === 'string' ? params.regionCode : null;
  // Seules les régions du catalogue passent au backend.
  const region = regions.some((r) => r.code === raw) ? raw : null;
  const labels = catalogLabels(catalog, locale);
  const needs = await getOpenNeeds(region);
  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('needs')}</h1>
        <p className="text-muted-foreground">{t('needsHint')}</p>
      </header>
      <form method="get" className="flex flex-wrap items-end gap-3">
        <div className="flex min-w-56 flex-1 flex-col gap-1.5">
          <label htmlFor="regionCode" className="font-semibold">
            {t('deliveryRegion')}
          </label>
          <select
            id="regionCode"
            name="regionCode"
            defaultValue={region ?? ''}
            className={selectClass}
          >
            <option value="">{t('allRegions')}</option>
            {regions.map((r) => (
              <option key={r.code} value={r.code}>
                {labels.region(r.code)}
              </option>
            ))}
          </select>
        </div>
        <Button type="submit">{t('filter')}</Button>
      </form>
      {!needs.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={needs.problem} />
        </ErrorState>
      ) : (needs.data.items ?? []).length === 0 ? (
        <EmptyState title={t('needsEmpty')}>{t('needsEmptyHint')}</EmptyState>
      ) : (
        <RequestList requests={needs.data.items ?? []} catalog={catalog} />
      )}
    </>
  );
}
