import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { RequestList } from '@/components/request-card';
import { EmptyState, ErrorState } from '@/components/states';
import { getCatalog } from '@/lib/listings';
import { getReceivedRequests } from '@/lib/purchase-requests';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Requests');
  return { title: t('received') };
}

/** Demandes reçues sur mes annonces (producteur). */
export default async function ReceivedRequestsPage() {
  const [t, catalog, requests] = await Promise.all([
    getTranslations('Requests'),
    getCatalog(),
    getReceivedRequests(),
  ]);
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('received')}</h1>
      {!requests.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={requests.problem} />
        </ErrorState>
      ) : (requests.data.items ?? []).length === 0 ? (
        <EmptyState title={t('receivedEmpty')}>{t('receivedEmptyHint')}</EmptyState>
      ) : (
        <RequestList requests={requests.data.items ?? []} catalog={catalog} />
      )}
    </>
  );
}
