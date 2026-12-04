import {
  REPORT_COMMENT_MAX_LENGTH,
  REPORT_REASONS,
  reportSchema,
  type Problem,
  type ReportReason,
  type ReportTargetType,
} from '@agriconnect/shared';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { CheckboxCard } from '@/components/checkbox-card';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, EmptyState, ErrorState, Screen, Text, TextField } from '@/components/ui';
import { sendReport } from '@/lib/moderation';
import { useFieldError } from '@/lib/problem-message';
import { colors, spacing } from '@/theme/tokens';

const TARGET_TYPES: readonly ReportTargetType[] = ['LISTING', 'MESSAGE', 'USER'];

/**
 * Signaler une annonce, un message ou un compte (ADR 0012) : motif obligatoire, commentaire
 * facultatif. Connexion exigée : pas de file d'attente.
 */
export default function ReportScreen() {
  const params = useLocalSearchParams<{
    targetType?: string;
    targetId?: string;
    subject?: string;
  }>();
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [reason, setReason] = useState<ReportReason | undefined>();
  const [comment, setComment] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; comment?: string }>({});
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [sent, setSent] = useState(false);

  const targetType = TARGET_TYPES.find((type) => type === params.targetType);
  if (!targetType || !params.targetId) {
    return (
      <Screen>
        <ErrorState title={t('report.invalid')} />
      </Screen>
    );
  }
  if (sent) {
    return (
      <Screen>
        <EmptyState
          title={t('report.sentTitle')}
          message={t('report.sentMessage')}
          action={{ label: t('common.back'), onPress: () => router.back() }}
        />
      </Screen>
    );
  }

  async function submit() {
    const parsed = reportSchema.safeParse({ reason, comment });
    if (!parsed.success) {
      const next: { reason?: string; comment?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'reason' ? 'reason' : 'comment';
        next[field] ??= fieldError(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setProblem(null);
    setSending(true);
    const result = await sendReport(targetType!, params.targetId!, parsed.data);
    setSending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    setSent(true);
  }

  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('report.offline')} /> : null}
      <Text variant="title" accessibilityRole="header">
        {t(`report.titles.${targetType}`)}
      </Text>
      {params.subject ? <Text variant="bodyStrong">{params.subject}</Text> : null}
      <Text color={colors.textMuted}>{t('report.intro')}</Text>
      <View style={styles.group} accessibilityRole="radiogroup">
        <Text variant="bodyStrong">{t('report.reason')}</Text>
        {REPORT_REASONS.map((code) => (
          <CheckboxCard
            key={code}
            kind="radio"
            label={t(`report.reasons.${code}`)}
            description={t(`report.reasonHints.${code}`)}
            checked={reason === code}
            onToggle={() => setReason(code)}
          />
        ))}
        {errors.reason ? (
          <Text variant="small" color={colors.danger} accessibilityLiveRegion="polite">
            {errors.reason}
          </Text>
        ) : null}
      </View>
      <TextField
        label={t('report.comment')}
        hint={t('report.commentHint')}
        value={comment}
        onChangeText={setComment}
        error={errors.comment}
        multiline
        maxLength={REPORT_COMMENT_MAX_LENGTH}
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('report.send')}
        loading={sending}
        disabled={offline}
        accessibilityHint={offline ? t('report.offline') : undefined}
        onPress={() => void submit()}
      />
    </Screen>
  );
}

const styles = StyleSheet.create({ group: { gap: spacing.sm } });
