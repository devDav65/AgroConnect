import {
  formatDateTimeLome,
  MESSAGE_BODY_MAX_LENGTH,
  messageSchema,
  readReceiptMessageId,
  type Problem,
} from '@agriconnect/shared';
import { FlashList } from '@shopify/flash-list';
import { useQueryClient } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, KeyboardAvoidingView, Platform, Pressable, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { api, call } from '@/api/client';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, ErrorState, LoadingState, Text, TextField } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import {
  conversationQueryKey,
  flattenMessages,
  messagesQueryKey,
  messagingKey,
  useConversation,
  useMessages,
  useScreenActive,
  type Message,
} from '@/lib/messaging';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, radius, spacing } from '@/theme/tokens';

/**
 * Conversation : messages (plus récents en bas), rafraîchis toutes les 10 s tant que l'écran est
 * affiché ; lue à l'ouverture et à chaque nouveau message. Envoi en ligne seulement (ADR 0011,
 * décision D1-A du lot 9b) : hors ligne, le texte saisi est gardé.
 */
export default function ConversationScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const active = useScreenActive();
  const conversation = useConversation(id, active);
  const messages = useMessages(id, active);
  const [text, setText] = useState('');
  const [error, setError] = useState<string | undefined>();
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  // Une clé par message : gardée pour les nouveaux essais, renouvelée après un envoi réussi.
  const sendKey = useRef<string | null>(null);

  const items = flattenMessages(messages.data?.pages);
  const latestId = items[0]?.id;
  const unread = conversation.data?.unreadCount ?? 0;

  // Lu jusqu'au dernier message : à l'ouverture et quand un message de l'autre arrive.
  useEffect(() => {
    if (!active || !latestId || unread === 0) return;
    void call(() => api.POST('/api/v1/conversations/{id}/read', { params: { path: { id } } })).then(
      (result) => {
        if (result.ok) void queryClient.invalidateQueries({ queryKey: messagingKey });
      },
    );
  }, [active, id, latestId, unread, queryClient]);

  if (conversation.isPending || messages.isPending) {
    return <LoadingState label={t('common.loading')} />;
  }
  if ((conversation.isError && !conversation.data) || (messages.isError && !messages.data)) {
    return (
      <ErrorState
        title={t('messaging.loadError')}
        message={message(problemOf(conversation.error ?? messages.error))}
        action={{
          label: t('common.retry'),
          onPress: () => {
            void conversation.refetch();
            void messages.refetch();
          },
        }}
      />
    );
  }

  const data = conversation.data;
  const other = data.viewerRole === 'BUYER' ? data.seller : data.buyer;
  const readId = readReceiptMessageId(items, data.otherLastReadAt);

  async function send() {
    const parsed = messageSchema.safeParse({ body: text });
    if (!parsed.success) {
      setError(t(`forms.${parsed.error.issues[0]?.message ?? 'required'}`));
      return;
    }
    setError(undefined);
    setProblem(null);
    setSending(true);
    sendKey.current ??= randomUUID();
    const key = sendKey.current;
    const result = await call(() =>
      api.POST('/api/v1/conversations/{id}/messages', {
        params: { path: { id }, header: { 'Idempotency-Key': key } },
        body: parsed.data,
      }),
    );
    setSending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    sendKey.current = null;
    setText('');
    await queryClient.invalidateQueries({ queryKey: messagesQueryKey(id) });
    await queryClient.invalidateQueries({ queryKey: conversationQueryKey(id) });
  }

  function confirmDelete(item: Message) {
    Alert.alert(t('messaging.deleteTitle'), t('messaging.deleteMessage'), [
      { text: t('common.back'), style: 'cancel' },
      {
        text: t('messaging.delete'),
        style: 'destructive',
        onPress: () =>
          void call(() =>
            api.DELETE('/api/v1/messages/{id}', { params: { path: { id: item.id ?? '' } } }),
          ).then((result) => {
            if (!result.ok) setProblem(result.problem);
            void queryClient.invalidateQueries({ queryKey: messagesQueryKey(id) });
          }),
      },
    ]);
  }

  function confirmReport(item: Message) {
    Alert.alert(t('report.messageTitle'), t('report.messageConfirm'), [
      { text: t('common.back'), style: 'cancel' },
      {
        text: t('report.message'),
        onPress: () =>
          router.push({
            pathname: '/report',
            params: { targetType: 'MESSAGE', targetId: item.id ?? '', subject: item.body ?? '' },
          }),
      },
    ]);
  }

  return (
    <SafeAreaView style={styles.safe} edges={['bottom', 'left', 'right']}>
      <Stack.Screen options={{ title: other?.displayName ?? t('messaging.title') }} />
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
        keyboardVerticalOffset={Platform.OS === 'ios' ? 96 : 0}
      >
        <View style={styles.header}>
          <Text variant="small" color={colors.textMuted}>
            {t('messaging.about', { product: labels.product(data.productCode) })}
          </Text>
          <Button
            variant="text"
            label={t('messaging.viewRequest')}
            onPress={() =>
              router.push({
                pathname: '/purchase-requests/[id]',
                params: { id: data.purchaseRequestId ?? '' },
              })
            }
          />
        </View>
        {offline ? <Banner tone="offline" message={t('messaging.cachedOffline')} /> : null}
        <FlashList
          style={styles.flex}
          data={items}
          inverted
          keyExtractor={(item) => item.id ?? ''}
          contentContainerStyle={styles.list}
          onEndReached={() => {
            if (messages.hasNextPage && !messages.isFetchingNextPage) {
              void messages.fetchNextPage();
            }
          }}
          ListEmptyComponent={
            <Text color={colors.textMuted} style={styles.empty}>
              {t('messaging.noMessages')}
            </Text>
          }
          renderItem={({ item }) => (
            <Bubble
              message={item}
              read={item.id === readId}
              onLongPress={
                item.deleted || item.hidden
                  ? undefined
                  : item.mine
                    ? () => confirmDelete(item)
                    : () => confirmReport(item)
              }
            />
          )}
        />
        <View style={styles.composer}>
          <ProblemBanner problem={problem} />
          <TextField
            label={t('messaging.inputLabel')}
            hint={t('messaging.inputHint')}
            error={error}
            value={text}
            onChangeText={setText}
            multiline
            maxLength={MESSAGE_BODY_MAX_LENGTH}
          />
          <View style={styles.sendRow}>
            <Text variant="small" color={colors.textMuted}>
              {t('messaging.counter', { count: text.length, max: MESSAGE_BODY_MAX_LENGTH })}
            </Text>
            <Button
              label={t('messaging.send')}
              loading={sending}
              disabled={offline}
              accessibilityHint={offline ? t('messaging.offlineSend') : undefined}
              onPress={() => void send()}
            />
          </View>
          {offline ? (
            <Text variant="small" color={colors.textMuted}>
              {t('messaging.offlineSend')}
            </Text>
          ) : null}
        </View>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

function Bubble({
  message,
  read,
  onLongPress,
}: {
  message: Message;
  read: boolean;
  onLongPress?: () => void;
}) {
  const { t } = useTranslation();
  const mine = message.mine ?? false;
  const author = mine ? t('messaging.you') : t(`messaging.roles.${message.author ?? 'BUYER'}`);
  const removed = message.deleted || message.hidden;
  const body = message.deleted
    ? t('messaging.deleted')
    : message.hidden
      ? t('messaging.hidden')
      : (message.body ?? '');
  const actionLabel = mine ? t('messaging.delete') : t('report.message');
  const time = message.createdAt ? formatDateTimeLome(message.createdAt) : '';
  return (
    <Pressable
      onLongPress={onLongPress}
      disabled={!onLongPress}
      accessibilityRole="text"
      accessibilityLabel={[author, body, time, read ? t('messaging.read') : '']
        .filter(Boolean)
        .join('. ')}
      accessibilityHint={
        onLongPress ? t(mine ? 'messaging.deleteHint' : 'report.messageHint') : undefined
      }
      accessibilityActions={onLongPress ? [{ name: 'longpress', label: actionLabel }] : undefined}
      onAccessibilityAction={() => onLongPress?.()}
      style={[styles.bubble, mine ? styles.mine : styles.theirs]}
    >
      <Text
        color={removed ? colors.textMuted : colors.text}
        style={removed ? styles.deleted : undefined}
      >
        {body}
      </Text>
      <Text variant="small" color={colors.textMuted}>
        {time}
        {read ? ` · ${t('messaging.read')}` : ''}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: colors.background },
  flex: { flex: 1 },
  header: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  list: { padding: spacing.lg },
  empty: { textAlign: 'center', padding: spacing.xl },
  bubble: {
    maxWidth: '85%',
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    marginVertical: spacing.xs,
  },
  mine: { alignSelf: 'flex-end', backgroundColor: colors.primarySoft },
  theirs: {
    alignSelf: 'flex-start',
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.divider,
  },
  deleted: { fontStyle: 'italic' },
  composer: {
    gap: spacing.sm,
    padding: spacing.lg,
    borderTopWidth: 1,
    borderTopColor: colors.divider,
    backgroundColor: colors.surface,
  },
  sendRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.md,
  },
});
