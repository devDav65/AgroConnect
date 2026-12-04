import 'server-only';
import type { components } from '@agriconnect/api-client';
import { cache } from 'react';
import { load } from './account';

export type Conversation = components['schemas']['ConversationResponse'];
export type Message = components['schemas']['MessageDto'];
export type AppNotification = components['schemas']['NotificationResponse'];

/** Messages affichés par page de conversation. */
export const MESSAGES_PAGE_SIZE = 50;

export const getMyConversations = cache(() =>
  load((api) => api.GET('/api/v1/me/conversations', { params: { query: { page: 0, size: 100 } } })),
);

export const getConversation = cache((id: string) =>
  load((api) => api.GET('/api/v1/conversations/{id}', { params: { path: { id } } })),
);

/** Messages, plus récents d'abord ; `page` 0 = les plus récents. */
export const getMessages = cache((id: string, page: number) =>
  load((api) =>
    api.GET('/api/v1/conversations/{id}/messages', {
      params: { path: { id }, query: { page, size: MESSAGES_PAGE_SIZE } },
    }),
  ),
);

export const getNotifications = cache(() =>
  load((api) => api.GET('/api/v1/me/notifications', { params: { query: { page: 0, size: 100 } } })),
);

export const getUnreadNotifications = cache(() =>
  load((api) => api.GET('/api/v1/me/notifications/unread-count')),
);
