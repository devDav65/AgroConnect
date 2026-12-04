import type { components } from '@agriconnect/api-client';
import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { useIsFocused } from 'expo-router';
import { useEffect, useState } from 'react';
import { AppState } from 'react-native';
import { api } from '@/api/client';
import { unwrap } from '@/lib/account';

export type Conversation = components['schemas']['ConversationResponse'];
export type Message = components['schemas']['MessageDto'];
export type AppNotification = components['schemas']['NotificationResponse'];

/** Messagerie et notifications : jamais persistées sur le téléphone (ADR 0011). */
export const messagingKey = ['messaging'] as const;
export const conversationQueryKey = (id: string) => [...messagingKey, 'conversation', id] as const;
export const messagesQueryKey = (id: string) => [...messagingKey, 'messages', id] as const;
export const notificationsKey = [...messagingKey, 'notifications'] as const;
export const unreadCountKey = [...notificationsKey, 'unread'] as const;

/** Rafraîchissements (ADR 0011, décision 3) : seulement quand l'écran est affiché. */
export const CONVERSATION_POLL_MS = 10_000;
export const UNREAD_POLL_MS = 60_000;
const MESSAGES_PAGE = 30;

/** Écran affiché et application au premier plan : sinon aucun rafraîchissement régulier. */
export function useScreenActive() {
  const focused = useIsFocused();
  const [foreground, setForeground] = useState(AppState.currentState === 'active');
  useEffect(() => {
    const subscription = AppState.addEventListener('change', (state) =>
      setForeground(state === 'active'),
    );
    return () => subscription.remove();
  }, []);
  return focused && foreground;
}

export function useMyConversations(active: boolean) {
  return useQuery({
    queryKey: [...messagingKey, 'conversations'],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/me/conversations', { params: { query: { page: 0, size: 100 } } }),
      ),
    refetchInterval: active ? UNREAD_POLL_MS : false,
  });
}

export function useConversation(id: string, active: boolean) {
  return useQuery({
    queryKey: conversationQueryKey(id),
    queryFn: () =>
      unwrap(() => api.GET('/api/v1/conversations/{id}', { params: { path: { id } } })),
    refetchInterval: active ? CONVERSATION_POLL_MS : false,
  });
}

/** Messages, plus récents d'abord ; pages plus anciennes à la demande. */
export function useMessages(id: string, active: boolean) {
  return useInfiniteQuery({
    queryKey: messagesQueryKey(id),
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      unwrap(() =>
        api.GET('/api/v1/conversations/{id}/messages', {
          params: { path: { id }, query: { page: pageParam, size: MESSAGES_PAGE } },
        }),
      ),
    getNextPageParam: (last) =>
      (last.page ?? 0) + 1 < (last.totalPages ?? 0) ? (last.page ?? 0) + 1 : undefined,
    refetchInterval: active ? CONVERSATION_POLL_MS : false,
  });
}

/** Messages des pages chargées, plus récents d'abord, sans doublon (décalage entre pages). */
export function flattenMessages(pages: readonly { items?: Message[] }[] | undefined): Message[] {
  const seen = new Set<string>();
  const result: Message[] = [];
  for (const page of pages ?? []) {
    for (const message of page.items ?? []) {
      if (message.id && !seen.has(message.id)) {
        seen.add(message.id);
        result.push(message);
      }
    }
  }
  return result;
}

export function useNotifications(active: boolean) {
  return useQuery({
    queryKey: [...notificationsKey, 'list'],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/me/notifications', { params: { query: { page: 0, size: 100 } } }),
      ),
    refetchInterval: active ? UNREAD_POLL_MS : false,
  });
}

export function useUnreadNotifications(active: boolean) {
  return useQuery({
    queryKey: unreadCountKey,
    queryFn: () => unwrap(() => api.GET('/api/v1/me/notifications/unread-count')),
    refetchInterval: active ? UNREAD_POLL_MS : false,
    select: (data) => data.count ?? 0,
  });
}

/** Ouvre (ou retrouve) la conversation d'une demande ; `sellerId` pour un besoin ouvert. */
export function openConversation(purchaseRequestId: string, sellerId?: string) {
  return api.POST('/api/v1/conversations', {
    body: { purchaseRequestId, ...(sellerId ? { sellerId } : {}) },
  });
}
