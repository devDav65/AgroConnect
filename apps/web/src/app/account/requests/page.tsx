import type { Metadata } from 'next';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { RequestList } from '@/components/request-card';
import { EmptyState, ErrorState } from '@/components/states';
import { buttonVariants } from '@/components/ui/button';
import { getCatalog } from '@/lib/listings';
import { getSentRequests } from '@/lib/purchase-requests';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Requests');
  return { title: t('mine') };
}

/** Mes demandes d'achat et mes besoins publiés. */
export default async function MyRequestsPage() {
  const [t, catalog, requests] = await Promise.all([
    getTranslations('Requests'),
    getCatalog(),
    getSentRequests(),
  ]);
  return (
    <>
      <header className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('mine')}</h1>
        <Link href="/account/requests/new" className={buttonVariants()}>
          {t('newNeed')}
        </Link>
      </header>
      {!requests.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={requests.problem} />
        </ErrorState>
      ) : (requests.data.items ?? []).length === 0 ? (
        <EmptyState title={t('sentEmpty')}>{t('sentEmptyHint')}</EmptyState>
      ) : (
        <RequestList requests={requests.data.items ?? []} catalog={catalog} />
      )}
    </>
  );
}
