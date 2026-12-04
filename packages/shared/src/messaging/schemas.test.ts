import { describe, expect, it } from 'vitest';
import {
  isKnownNotificationType,
  MESSAGE_BODY_MAX_LENGTH,
  messageSchema,
  readReceiptMessageId,
} from './schemas';

describe('messageSchema', () => {
  it('trims and accepts a message', () => {
    expect(messageSchema.parse({ body: '  Bonjour  ' })).toEqual({ body: 'Bonjour' });
  });

  it('rejects blank and too long messages', () => {
    expect(messageSchema.safeParse({ body: '   ' }).error?.issues[0]?.message).toBe('required');
    const long = 'x'.repeat(MESSAGE_BODY_MAX_LENGTH + 1);
    expect(messageSchema.safeParse({ body: long }).error?.issues[0]?.message).toBe('tooLong');
    expect(messageSchema.safeParse({ body: 'x'.repeat(MESSAGE_BODY_MAX_LENGTH) }).success).toBe(
      true,
    );
  });
});

describe('isKnownNotificationType', () => {
  it('recognises server types only', () => {
    expect(isKnownNotificationType('MESSAGE_RECEIVED')).toBe(true);
    expect(isKnownNotificationType('SOMETHING_NEW')).toBe(false);
    expect(isKnownNotificationType(undefined)).toBe(false);
  });
});

describe('readReceiptMessageId', () => {
  const messages = [
    { id: 'c', mine: false, createdAt: '2026-12-04T10:03:00Z' },
    { id: 'b', mine: true, createdAt: '2026-12-04T10:02:00Z' },
    { id: 'a', mine: true, createdAt: '2026-12-04T10:01:00Z' },
  ];

  it('marks my latest message when the other party read it', () => {
    expect(readReceiptMessageId(messages, '2026-12-04T10:02:00Z')).toBe('b');
  });

  it('marks nothing when my latest message is unread or absent', () => {
    expect(readReceiptMessageId(messages, '2026-12-04T10:01:30Z')).toBeNull();
    expect(readReceiptMessageId(messages, null)).toBeNull();
    expect(readReceiptMessageId(messages.slice(0, 1), '2026-12-04T11:00:00Z')).toBeNull();
  });

  it('ignores my deleted messages', () => {
    const withDeleted = [
      { id: 'd', mine: true, deleted: true, createdAt: '2026-12-04T10:04:00Z' },
      ...messages,
    ];
    expect(readReceiptMessageId(withDeleted, '2026-12-04T10:05:00Z')).toBe('b');
  });
});
