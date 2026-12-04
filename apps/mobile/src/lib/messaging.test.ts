import { NOTIFICATION_TYPES } from '@agriconnect/shared';
import fr from '@/i18n/fr.json';
import { flattenMessages } from './messaging';
import { notificationHref } from './notification-target';

jest.mock('@/api/client', () => ({ api: {} }));
jest.mock('expo-router', () => ({ useIsFocused: () => true }));

describe('flattenMessages', () => {
  it('keeps API order and drops duplicates between pages', () => {
    const pages = [{ items: [{ id: 'c' }, { id: 'b' }] }, { items: [{ id: 'b' }, { id: 'a' }] }];
    expect(flattenMessages(pages).map((m) => m.id)).toEqual(['c', 'b', 'a']);
    expect(flattenMessages(undefined)).toEqual([]);
  });
});

describe('notificationHref', () => {
  it('opens the screen of the subject', () => {
    expect(notificationHref({ subjectType: 'CONVERSATION', subjectId: 'x' })).toEqual({
      pathname: '/conversations/[id]',
      params: { id: 'x' },
    });
    expect(notificationHref({ subjectType: 'ORDER', subjectId: 'y' })).toEqual({
      pathname: '/orders/[id]',
      params: { id: 'y' },
    });
    expect(notificationHref({ subjectType: 'ORDER' })).toBeNull();
  });
});

describe('notification texts', () => {
  it('has a French text for every notification type', () => {
    const types = fr.notifications.types as Record<string, string>;
    for (const type of NOTIFICATION_TYPES) {
      const key = type === 'MESSAGE_RECEIVED' ? `${type}_other` : type;
      expect(types[key]).toBeTruthy();
    }
  });
});
