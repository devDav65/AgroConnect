import { MaterialCommunityIcons } from '@expo/vector-icons';
import {
  canOfferDispute,
  formatDateLome,
  RATING_COMMENT_MAX_LENGTH,
  ratingSchema,
  type Problem,
} from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, View } from 'react-native';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Button, Card, Text, TextField } from '@/components/ui';
import {
  orderRatingsQueryKey,
  rateOrder,
  useOrderRatings,
  type OrderRatings,
} from '@/lib/moderation';
import { useFieldError } from '@/lib/problem-message';
import type { Order } from '@/lib/trade';
import { colors, spacing, touchTarget } from '@/theme/tokens';

/**
 * Évaluation d'une commande terminée (ADR 0012, notation à l'aveugle) : la note de chacun n'est
 * publiée que lorsque les deux ont évalué, ou après 14 jours.
 */
export function OrderRating({ order }: { order: Order }) {
  const { t } = useTranslation();
  const completed = order.status === 'COMPLETED';
  const ratings = useOrderRatings(order.id ?? '', completed && !!order.id);
  if (!completed || !ratings.data) return null;
  const data = ratings.data;
  return (
    <Card>
      <Text variant="bodyStrong" accessibilityRole="header">
        {t('rating.title')}
      </Text>
      {data.mine ? (
        <RatingLine label={t('rating.mine')} stars={data.mine.stars} comment={data.mine.comment} />
      ) : null}
      {data.theirs ? (
        <RatingLine
          label={t('rating.theirs')}
          stars={data.theirs.stars}
          comment={data.theirs.comment}
        />
      ) : data.mine ? (
        <Text variant="small" color={colors.textMuted}>
          {t('rating.theirsHidden')}
        </Text>
      ) : null}
      {data.canRate ? <RatingForm orderId={order.id ?? ''} ratings={data} /> : null}
      {!data.canRate && !data.mine ? (
        <Text variant="small" color={colors.textMuted}>
          {t('rating.closed')}
        </Text>
      ) : null}
    </Card>
  );
}

function RatingLine({
  label,
  stars,
  comment,
}: {
  label: string;
  stars: number | undefined;
  comment: string | undefined;
}) {
  const { t } = useTranslation();
  return (
    <View style={styles.line}>
      <Text variant="small" color={colors.textMuted}>
        {label}
      </Text>
      <Text>{t('rating.starsOutOf5', { count: stars ?? 0 })}</Text>
      {comment ? <Text>« {comment} »</Text> : null}
    </View>
  );
}

function RatingForm({ orderId, ratings }: { orderId: string; ratings: OrderRatings }) {
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const [stars, setStars] = useState<number | undefined>();
  const [comment, setComment] = useState('');
  const [errors, setErrors] = useState<{ stars?: string; comment?: string }>({});
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function submit() {
    const parsed = ratingSchema.safeParse({ stars, comment });
    if (!parsed.success) {
      const next: { stars?: string; comment?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'stars' ? 'stars' : 'comment';
        next[field] ??= fieldError(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setProblem(null);
    setSending(true);
    const result = await rateOrder(orderId, parsed.data);
    setSending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    queryClient.setQueryData(orderRatingsQueryKey(orderId), result.data);
  }

  return (
    <View style={styles.form}>
      <Text color={colors.textMuted}>
        {t('rating.blind', {
          date: ratings.rateUntil ? formatDateLome(ratings.rateUntil) : '',
        })}
      </Text>
      <Text variant="bodyStrong">{t('rating.yourRating')}</Text>
      <View style={styles.stars} accessibilityRole="radiogroup">
        {[1, 2, 3, 4, 5].map((value) => (
          <Pressable
            key={value}
            accessibilityRole="radio"
            accessibilityLabel={t('rating.starsOutOf5', { count: value })}
            accessibilityState={{ checked: stars === value }}
            onPress={() => setStars(value)}
            style={styles.star}
          >
            <MaterialCommunityIcons
              name={stars !== undefined && value <= stars ? 'star' : 'star-outline'}
              size={36}
              color={colors.warningText}
              accessibilityElementsHidden
              importantForAccessibility="no"
            />
          </Pressable>
        ))}
      </View>
      <Text variant="small" color={errors.stars ? colors.danger : colors.textMuted}>
        {errors.stars ??
          (stars ? t('rating.starsOutOf5', { count: stars }) : t('rating.chooseStars'))}
      </Text>
      <TextField
        label={t('rating.comment')}
        hint={t('rating.commentHint')}
        value={comment}
        onChangeText={setComment}
        error={errors.comment}
        multiline
        maxLength={RATING_COMMENT_MAX_LENGTH}
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('rating.send')}
        loading={sending}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
        onPress={() => void submit()}
      />
    </View>
  );
}

/** Litige sur la commande : ouverture (commande non annulée) et accès à mes litiges. */
export function OrderDispute({ order }: { order: Order }) {
  const { t } = useTranslation();
  if (!canOfferDispute(order)) return null;
  return (
    <Card>
      <Text variant="bodyStrong">{t('dispute.problemTitle')}</Text>
      <Text variant="small" color={colors.textMuted}>
        {t('dispute.problemHint')}
      </Text>
      <Button
        variant="secondary"
        label={t('dispute.open')}
        onPress={() =>
          router.push({ pathname: '/disputes/new', params: { orderId: order.id ?? '' } })
        }
      />
      <Button variant="text" label={t('dispute.mine')} onPress={() => router.push('/disputes')} />
    </Card>
  );
}

const styles = StyleSheet.create({
  line: { gap: 2 },
  form: { gap: spacing.sm },
  stars: { flexDirection: 'row', gap: spacing.xs },
  star: {
    minWidth: touchTarget,
    minHeight: touchTarget,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
