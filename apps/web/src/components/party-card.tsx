import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Card } from '@/components/ui/card';
import { VerifiedBadge } from '@/components/verified-badge';
import { formatAverage, getRatingSummary, type Party } from '@/lib/moderation';
import { reportHref } from '@/lib/report-href';

/**
 * « Profil » d'une partie (décision D2-A du lot 10c) : nom, badge « Vérifié », note moyenne
 * publiée, « Signaler ce compte » (le serveur refuse le signalement de soi-même).
 */
export async function PartyCard({ title, party }: { title: string; party: Party | undefined }) {
  if (!party?.id || !party.displayName) return null;
  const [t, ratings] = await Promise.all([getTranslations('Trust'), getRatingSummary(party.id)]);
  const count = ratings.ok ? (ratings.data.count ?? 0) : 0;
  return (
    <Card>
      <h2 className="text-sm text-muted-foreground">{title}</h2>
      <p className="font-semibold">{party.displayName}</p>
      {party.verified ? <VerifiedBadge /> : null}
      {ratings.ok ? (
        <p className="text-sm text-muted-foreground">
          {count > 0
            ? t('ratingSummary', { average: formatAverage(ratings.data.average), count })
            : t('noRatings')}
        </p>
      ) : null}
      <Link
        href={reportHref('USER', party.id, party.displayName)}
        className="w-fit text-sm underline underline-offset-4"
      >
        {t('reportUser')}
      </Link>
    </Card>
  );
}
