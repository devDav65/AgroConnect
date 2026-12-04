import { formatDateLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { getMyDisputes } from '@/lib/moderation';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Dispute');
  return { title: t('mine') };
}

/** Mes litiges (ouverts par moi ou contre moi), les plus récents d'abord. */
export default async function DisputesPage() {
  const [t, result] = await Promise.all([getTranslations('Dispute'), getMyDisputes()]);
  if (!result.ok) {
    return (
      <ErrorState title={t('listError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const items = result.data.items ?? [];
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('mine')}</h1>
      {items.length === 0 ? (
        <EmptyState title={t('empty')}>{t('emptyHint')}</EmptyState>
      ) : (
        <ul className="flex flex-col gap-3">
          {items.map((dispute) => (
            <li key={dispute.id}>
              <Link
                href={`/account/disputes/${dispute.id}`}
                className="flex flex-col gap-1 rounded-2xl border bg-card p-4 hover:border-primary focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none"
              >
                <span
                  className={
                    dispute.status === 'OPEN' ? 'font-semibold text-primary' : 'font-semibold'
                  }
                >
                  {t(`statuses.${dispute.status ?? 'OPEN'}`)}
                </span>
                <span className="text-sm text-muted-foreground">
                  {dispute.mine
                    ? t('byYou')
                    : t('byOther', { name: dispute.openedBy?.displayName ?? '' })}{' '}
                  · {formatDateLome(dispute.createdAt ?? '')}
                </span>
                <span className="line-clamp-2">{dispute.description}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
