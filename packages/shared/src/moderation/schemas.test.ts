import { describe, expect, it } from 'vitest';
import {
  canOfferDispute,
  canRequestVerification,
  DISPUTE_DESCRIPTION_MAX_LENGTH,
  disputeSchema,
  RATING_COMMENT_MAX_LENGTH,
  ratingRequestBody,
  ratingSchema,
  REPORT_COMMENT_MAX_LENGTH,
  reportRequestBody,
  reportSchema,
} from './schemas';

const firstMessage = (result: { error?: { issues: { message: string }[] } }) =>
  result.error?.issues[0]?.message;

describe('reportSchema', () => {
  it('accepts a reason with an optional comment', () => {
    expect(reportSchema.parse({ reason: 'SPAM', comment: '  ' })).toEqual({
      reason: 'SPAM',
      comment: '',
    });
  });

  it('requires a known reason and limits the comment', () => {
    expect(firstMessage(reportSchema.safeParse({ reason: undefined, comment: '' }))).toBe(
      'reasonRequired',
    );
    expect(firstMessage(reportSchema.safeParse({ reason: 'NOPE', comment: '' }))).toBe(
      'reasonRequired',
    );
    const long = 'x'.repeat(REPORT_COMMENT_MAX_LENGTH + 1);
    expect(firstMessage(reportSchema.safeParse({ reason: 'FRAUD', comment: long }))).toBe(
      'tooLong',
    );
  });

  it('builds the API body without an empty comment', () => {
    expect(reportRequestBody('LISTING', 'id-1', { reason: 'FRAUD', comment: ' ' })).toEqual({
      targetType: 'LISTING',
      targetId: 'id-1',
      reason: 'FRAUD',
    });
    expect(reportRequestBody('USER', 'u', { reason: 'OTHER', comment: ' Faux nom ' })).toEqual({
      targetType: 'USER',
      targetId: 'u',
      reason: 'OTHER',
      comment: 'Faux nom',
    });
  });
});

describe('ratingSchema', () => {
  it('accepts 1 to 5 stars', () => {
    for (const stars of [1, 5]) {
      expect(ratingSchema.safeParse({ stars, comment: '' }).success).toBe(true);
    }
  });

  it('rejects missing or out of range stars and a long comment', () => {
    for (const stars of [0, 6, 2.5, undefined]) {
      expect(firstMessage(ratingSchema.safeParse({ stars, comment: '' }))).toBe('starsRequired');
    }
    const long = 'x'.repeat(RATING_COMMENT_MAX_LENGTH + 1);
    expect(firstMessage(ratingSchema.safeParse({ stars: 4, comment: long }))).toBe('tooLong');
  });

  it('builds the API body', () => {
    expect(ratingRequestBody({ stars: 4, comment: '' })).toEqual({ stars: 4 });
    expect(ratingRequestBody({ stars: 5, comment: ' Merci ' })).toEqual({
      stars: 5,
      comment: 'Merci',
    });
  });
});

describe('disputeSchema', () => {
  it('requires 10 to 1000 characters', () => {
    expect(firstMessage(disputeSchema.safeParse({ description: '  ' }))).toBe('required');
    expect(firstMessage(disputeSchema.safeParse({ description: 'Dix lettre' }))).toBe(undefined);
    expect(firstMessage(disputeSchema.safeParse({ description: 'Court' }))).toBe('disputeTooShort');
    const long = 'x'.repeat(DISPUTE_DESCRIPTION_MAX_LENGTH + 1);
    expect(firstMessage(disputeSchema.safeParse({ description: long }))).toBe('tooLong');
  });
});

describe('eligibility hints', () => {
  it('offers a dispute on any order that is not cancelled', () => {
    expect(canOfferDispute({ status: 'CONFIRMED' })).toBe(true);
    expect(canOfferDispute({ status: 'COMPLETED' })).toBe(true);
    expect(canOfferDispute({ status: 'CANCELLED' })).toBe(false);
    expect(canOfferDispute({})).toBe(false);
  });

  it('allows a verification request when unverified or rejected', () => {
    expect(canRequestVerification('UNVERIFIED')).toBe(true);
    expect(canRequestVerification('REJECTED')).toBe(true);
    expect(canRequestVerification('PENDING')).toBe(false);
    expect(canRequestVerification('VERIFIED')).toBe(false);
    expect(canRequestVerification(undefined)).toBe(false);
  });
});
