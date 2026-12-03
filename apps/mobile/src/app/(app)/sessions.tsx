import type { Problem } from '@agriconnect/shared';
import { formatDateTimeLome } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { api, call } from '@/api/client';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import {
  Banner,
  Button,
  Card,
  EmptyState,
  ErrorState,
  LoadingState,
  Screen,
  Text,
} from '@/components/ui';
import { problemOf, sessionsQueryKey, useSessions, type Session } from '@/lib/account';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, spacing } from '@/theme/tokens';

/**
 * Peu de sessions par compte : un simple défilement suffit (pas besoin de FlashList ici).
 */
export default function SessionsScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const sessions = useSessions();
  const [revoking, setRevoking] = useState<string | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [revoked, setRevoked] = useState(false);

  async function revoke(session: Session) {
    if (!session.id) return;
    setProblem(null);
    setRevoked(false);
    setRevoking(session.id);
    const result = await call(() =>
      api.DELETE('/api/v1/me/sessions/{sessionId}', {
        params: { path: { sessionId: session.id! } },
      }),
    );
    setRevoking(null);
    // Déjà fermée : même résultat pour l'utilisateur.
    if (result.ok || result.problem.code === 'SESSION_NOT_FOUND') {
      setRevoked(true);
      queryClient.setQueryData<Session[]>(sessionsQueryKey, (list) =>
        list?.filter((s) => s.id !== session.id),
      );
    } else {
      setProblem(result.problem);
    }
  }

  let content: React.ReactNode;
  if (sessions.isPending) {
    content = <LoadingState label={t('common.loading')} />;
  } else if (sessions.isError && !sessions.data) {
    content = (
      <ErrorState
        title={t('sessions.loadError')}
        message={message(problemOf(sessions.error))}
        action={{ label: t('common.retry'), onPress: () => void sessions.refetch() }}
      />
    );
  } else if (!sessions.data?.length) {
    content = <EmptyState title={t('sessions.empty')} />;
  } else {
    content = (
      <View style={{ gap: spacing.md }}>
        {sessions.data.map((session) => (
          <Card key={session.id}>
            <Text variant="bodyStrong">{session.deviceName || t('sessions.unknownDevice')}</Text>
            {session.current ? (
              <Text variant="small" color={colors.primary}>
                {t('sessions.current')}
              </Text>
            ) : null}
            {session.lastUsedAt ? (
              <Text variant="small" color={colors.textMuted}>
                {t('sessions.lastUsed', { date: formatDateTimeLome(session.lastUsedAt) })}
              </Text>
            ) : null}
            {session.createdAt ? (
              <Text variant="small" color={colors.textMuted}>
                {t('sessions.createdAt', { date: formatDateTimeLome(session.createdAt) })}
              </Text>
            ) : null}
            {!session.current ? (
              <Button
                variant="secondary"
                label={t('sessions.revoke')}
                loading={revoking === session.id}
                disabled={offline || (revoking !== null && revoking !== session.id)}
                accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
                onPress={() => void revoke(session)}
              />
            ) : null}
          </Card>
        ))}
      </View>
    );
  }

  return (
    <Screen>
      <Text color={colors.textMuted}>{t('sessions.intro')}</Text>
      {revoked ? <Banner tone="success" message={t('sessions.revoked')} /> : null}
      <ProblemBanner problem={problem} />
      {content}
    </Screen>
  );
}
