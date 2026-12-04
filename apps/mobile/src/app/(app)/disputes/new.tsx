import { DISPUTE_DESCRIPTION_MAX_LENGTH, disputeSchema, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, Card, ErrorState, Screen, Text, TextField } from '@/components/ui';
import { disputesQueryKey, openDispute } from '@/lib/moderation';
import { useFieldError } from '@/lib/problem-message';
import { colors } from '@/theme/tokens';

/**
 * Ouvrir un litige sur une commande (ADR 0012) : description de 10 à 1 000 caractères, lue par
 * le support et l'autre partie. Médiation seulement. Connexion exigée.
 */
export default function NewDisputeScreen() {
  const { orderId } = useLocalSearchParams<{ orderId?: string }>();
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const [description, setDescription] = useState('');
  const [error, setError] = useState<string | undefined>();
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  if (!orderId) {
    return (
      <Screen>
        <ErrorState title={t('dispute.loadError')} />
      </Screen>
    );
  }

  async function submit() {
    const parsed = disputeSchema.safeParse({ description });
    if (!parsed.success) {
      setError(fieldError(parsed.error.issues[0]?.message));
      return;
    }
    setError(undefined);
    setProblem(null);
    setSending(true);
    const result = await openDispute(orderId!, parsed.data.description);
    setSending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    await queryClient.invalidateQueries({ queryKey: disputesQueryKey });
    router.replace({
      pathname: '/disputes/[id]',
      params: { id: result.data.id ?? '', created: '1' },
    });
  }

  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('dispute.offline')} /> : null}
      <Card>
        <Text variant="bodyStrong">{t('dispute.mediationTitle')}</Text>
        <Text color={colors.textMuted}>{t('dispute.mediation')}</Text>
      </Card>
      <TextField
        label={t('dispute.description')}
        hint={t('dispute.descriptionHint')}
        value={description}
        onChangeText={setDescription}
        error={error}
        multiline
        maxLength={DISPUTE_DESCRIPTION_MAX_LENGTH}
      />
      <Text variant="small" color={colors.textMuted}>
        {t('messaging.counter', { count: description.length, max: DISPUTE_DESCRIPTION_MAX_LENGTH })}
      </Text>
      <ProblemBanner problem={problem} />
      <Button
        label={t('dispute.send')}
        loading={sending}
        disabled={offline}
        accessibilityHint={offline ? t('dispute.offline') : undefined}
        onPress={() => void submit()}
      />
    </Screen>
  );
}
