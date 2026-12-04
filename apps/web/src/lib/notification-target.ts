/** Page ouverte par une notification ; `null` si le sujet est inconnu de cette version. */
export function notificationHref(notification: {
  subjectType?: string;
  subjectId?: string;
}): string | null {
  const id = notification.subjectId;
  if (!id || !/^[0-9a-f-]{36}$/i.test(id)) return null;
  switch (notification.subjectType) {
    case 'PURCHASE_REQUEST':
      return `/account/requests/${id}`;
    case 'NEGOTIATION':
      return `/account/negotiations/${id}`;
    case 'ORDER':
      return `/account/orders/${id}`;
    case 'CONVERSATION':
      return `/account/messages/${id}`;
    case 'ACCOUNT':
      return '/account/verification';
    case 'DISPUTE':
      return `/account/disputes/${id}`;
    // LISTING (annonce retirée) : le web n'a pas d'écran « mes annonces » ; le texte suffit.
    default:
      return null;
  }
}

/** Numéro de page lu dans l'URL (0 par défaut, borné). */
export function parsePage(value: unknown): number {
  const page = typeof value === 'string' && /^\d{1,4}$/.test(value) ? Number(value) : 0;
  return Math.min(page, 1000);
}
