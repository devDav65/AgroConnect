import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Button, Card, Text } from '@/components/ui';
import { VerifiedBadge } from '@/components/verified-badge';
import { useMe } from '@/lib/account';
import { formatAverage, useRatingSummary, type Party } from '@/lib/moderation';
import { colors } from '@/theme/tokens';

/**
 * « Profil » d'une partie (décision D2-A du lot 10c) : nom, badge « Vérifié », note moyenne
 * publiée et « Signaler ce compte ». Rien n'est affiché pour soi-même.
 */
export function PartyCard({ title, party }: { title: string; party: Party | undefined }) {
  const { t } = useTranslation();
  const me = useMe();
  const ratings = useRatingSummary(party?.id);
  if (!party?.id || !party.displayName) return null;
  const self = me.data?.id === party.id;
  const count = ratings.data?.count ?? 0;
  return (
    <Card>
      <Text variant="small" color={colors.textMuted}>
        {title}
      </Text>
      <Text variant="bodyStrong">{party.displayName}</Text>
      {party.verified ? <VerifiedBadge /> : null}
      {ratings.data ? (
        <Text variant="small" color={colors.textMuted}>
          {count > 0
            ? t('trust.ratingSummary', { average: formatAverage(ratings.data.average), count })
            : t('trust.noRatings')}
        </Text>
      ) : null}
      {self ? null : (
        <Button
          variant="text"
          label={t('report.user')}
          onPress={() =>
            router.push({
              pathname: '/report',
              params: { targetType: 'USER', targetId: party.id ?? '', subject: party.displayName },
            })
          }
        />
      )}
    </Card>
  );
}
