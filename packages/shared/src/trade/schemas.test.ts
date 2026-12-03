import { describe, expect, it } from 'vitest';
import { cancelOrderSchema, offerSchema, offerTotalXof, orderActions } from './schemas';

const TODAY = '2026-12-03';
const base = { quantity: '20', unitPriceXof: '23 500', deliveryDate: null, note: '' };

function firstMessage(result: { success: boolean; error?: { issues: { message: string }[] } }) {
  return result.success ? undefined : result.error?.issues[0]?.message;
}

describe('offerSchema', () => {
  it('normalizes quantity, price and note', () => {
    expect(offerSchema(TODAY).parse({ ...base, quantity: '12,5', note: '  Lomé  ' })).toEqual({
      quantity: '12.5',
      unitPriceXof: 23500,
      deliveryDate: null,
      note: 'Lomé',
    });
  });

  it('rejects zero values and long notes', () => {
    expect(firstMessage(offerSchema(TODAY).safeParse({ ...base, quantity: '0' }))).toBe(
      'quantityInvalid',
    );
    expect(firstMessage(offerSchema(TODAY).safeParse({ ...base, unitPriceXof: '0' }))).toBe(
      'priceInvalid',
    );
    expect(firstMessage(offerSchema(TODAY).safeParse({ ...base, note: 'x'.repeat(301) }))).toBe(
      'tooLong',
    );
  });

  it('bounds the delivery date', () => {
    const schema = offerSchema(TODAY);
    expect(schema.safeParse({ ...base, deliveryDate: TODAY }).success).toBe(true);
    expect(schema.safeParse({ ...base, deliveryDate: '2027-12-04' }).success).toBe(true);
    expect(firstMessage(schema.safeParse({ ...base, deliveryDate: '2026-12-02' }))).toBe(
      'deliveryDatePast',
    );
    expect(firstMessage(schema.safeParse({ ...base, deliveryDate: '2027-12-05' }))).toBe(
      'deliveryDateTooFar',
    );
  });
});

describe('cancelOrderSchema', () => {
  it('requires a trimmed reason', () => {
    expect(cancelOrderSchema.parse({ reason: '  Pluie  ' }).reason).toBe('Pluie');
    expect(firstMessage(cancelOrderSchema.safeParse({ reason: '   ' }))).toBe('required');
  });
});

describe('offerTotalXof', () => {
  it('rounds half up like the server', () => {
    expect(offerTotalXof('20', 23000)).toBe(460000);
    expect(offerTotalXof('20.000', 24500)).toBe(490000);
    expect(offerTotalXof('0.001', 500)).toBe(1);
    expect(offerTotalXof('0.001', 499)).toBe(0);
    expect(offerTotalXof('12.5', 3)).toBe(38);
    expect(offerTotalXof('abc', 3)).toBeNull();
  });
});

describe('orderActions', () => {
  it('follows the order lifecycle', () => {
    const fresh = { status: 'CONFIRMED', paymentStatus: 'NONE' } as const;
    expect(orderActions(fresh, 'SELLER')).toEqual(['deliver', 'cancel']);
    expect(orderActions(fresh, 'BUYER')).toEqual(['declarePayment', 'cancel']);
    const declared = { status: 'DELIVERED', paymentStatus: 'DECLARED' } as const;
    expect(orderActions(declared, 'BUYER')).toEqual(['receive']);
    expect(orderActions(declared, 'SELLER')).toEqual(['confirmPayment']);
    expect(orderActions({ status: 'CONFIRMED', paymentStatus: 'CONFIRMED' }, 'BUYER')).toEqual([]);
    expect(orderActions({ status: 'COMPLETED', paymentStatus: 'CONFIRMED' }, 'SELLER')).toEqual([]);
    expect(orderActions({ status: 'CANCELLED', paymentStatus: 'DECLARED' }, 'SELLER')).toEqual([]);
  });
});
