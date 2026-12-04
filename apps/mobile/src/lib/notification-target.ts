import type { Href } from 'expo-router';
import type { AppNotification } from '@/lib/messaging';

/** Écran ouvert par une notification ; `null` si le sujet est inconnu de cette version. */
export function notificationHref(notification: AppNotification): Href | null {
  const id = notification.subjectId;
  if (!id) return null;
  switch (notification.subjectType) {
    case 'PURCHASE_REQUEST':
      return { pathname: '/purchase-requests/[id]', params: { id } };
    case 'NEGOTIATION':
      return { pathname: '/negotiations/[id]', params: { id } };
    case 'ORDER':
      return { pathname: '/orders/[id]', params: { id } };
    case 'CONVERSATION':
      return { pathname: '/conversations/[id]', params: { id } };
    case 'ACCOUNT':
      return '/verification';
    case 'DISPUTE':
      return { pathname: '/disputes/[id]', params: { id } };
    case 'LISTING':
      return { pathname: '/my-listings/[id]', params: { id } };
    default:
      return null;
  }
}
