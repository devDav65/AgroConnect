import type { Metadata } from 'next';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { NegotiationList } from '@/components/trade-card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import { getMyNegotiations, NEGOTIATION_STATUSES, parseNegotiationStatus } from '@/lib/trade';
import { cn } from '@/lib/utils';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Trade');
  return { title: t('mine') };
}

/**
 * Mes négociations, filtrables par statut ; ou les propositions reçues sur un besoin
 * (`?purchaseRequestId=`).
 */
export default async function NegotiationsPage({
  searchParams,
}: PageProps<'/account/negotiations'>) {
  const query = await searchParams;
  const requestId =
    typeof query.purchaseRequestId === 'string' && isListingId(query.purchaseRequestId)
      ? query.purchaseRequestId
      : null;
  const status = parseNegotiationStatus(query.status);
  const [t, catalog, negotiations] = await Promise.all([
    getTranslations('Trade'),
    getCatalog(),
    getMyNegotiations(status, requestId),
  ]);
  const href = (value: string | null) => {
    const params = new URLSearchParams();
    if (value) params.set('status', value);
    if (requestId) params.set('purchaseRequestId', requestId);
    const search = params.toString();
    return search ? `/account/negotiations?${search}` : '/account/negotiations';
  };
  const filters: { value: string | null; label: string }[] = [
    { value: null, label: t('all') },
    ...NEGOTIATION_STATUSES.map((value) => ({ value, label: t(`negotiationStatuses.${value}`) })),
  ];
  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('mine')}</h1>
        {requestId ? <p className="text-muted-foreground">{t('proposalsHint')}</p> : null}
      </header>
      <nav aria-label={t('filterStatus')}>
        <ul className="flex flex-wrap gap-2">
          {filters.map((filter) => (
            <li key={filter.value ?? 'all'}>
              <Link
                href={href(filter.value)}
                aria-current={status === filter.value ? 'page' : undefined}
                className={cn(
                  'inline-flex min-h-12 items-center rounded-full border px-4 font-medium hover:bg-accent',
                  status === filter.value && 'border-primary bg-accent text-accent-foreground',
                )}
              >
                {filter.label}
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      {!negotiations.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={negotiations.problem} />
        </ErrorState>
      ) : (negotiations.data.items ?? []).length === 0 ? (
        <EmptyState title={t('negotiationsEmpty')}>{t('negotiationsEmptyHint')}</EmptyState>
      ) : (
        <NegotiationList negotiations={negotiations.data.items ?? []} catalog={catalog} />
      )}
    </>
  );
}
