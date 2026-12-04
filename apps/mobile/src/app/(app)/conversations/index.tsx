import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { ConversationCard } from '@/components/messaging';
import { useIsOffline } from '@/components/network-banner';
import { Banner, EmptyState, ErrorState, LoadingState, Screen } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { useMyConversations, useScreenActive } from '@/lib/messaging';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { spacing } from '@/theme/tokens';

/** Mes conversations, les plus récemment actives d'abord ; rafraîchies toutes les 60 s à l'écran. */
export default function ConversationsScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const conversations = useMyConversations(useScreenActive());
  const items = conversations.data?.items ?? [];

  return (
    <Screen>
      {offline && conversations.data ? (
        <Banner tone="offline" message={t('messaging.cachedOffline')} />
      ) : null}
      {conversations.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {conversations.isError && !conversations.data ? (
        <ErrorState
          title={t('messaging.loadError')}
          message={message(problemOf(conversations.error))}
          action={{ label: t('common.retry'), onPress: () => void conversations.refetch() }}
        />
      ) : null}
      {conversations.data && items.length === 0 ? (
        <EmptyState title={t('messaging.empty')} message={t('messaging.emptyHint')} />
      ) : null}
      <View style={styles.list}>
        {items.map((conversation) => (
          <ConversationCard
            key={conversation.id}
            conversation={conversation}
            labels={labels}
            onPress={() =>
              router.push({
                pathname: '/conversations/[id]',
                params: { id: conversation.id ?? '' },
              })
            }
          />
        ))}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({ list: { gap: spacing.md } });
