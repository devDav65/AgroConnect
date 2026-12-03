import { describe, expect, it } from 'vitest';
import { openNeedSchema, purchaseRequestSchema } from './schemas';

const TODAY = '2026-12-03';
const base = {
  quantity: '12,5',
  unitCode: 'KG',
  proposedPriceXof: '',
  neededBy: null,
  message: '',
};

function firstMessage(result: { success: boolean; error?: { issues: { message: string }[] } }) {
  return result.success ? undefined : result.error?.issues[0]?.message;
}

describe('purchaseRequestSchema', () => {
  it('normalizes quantity and leaves the price optional', () => {
    const parsed = purchaseRequestSchema(TODAY).parse({ ...base, message: '  Bonjour  ' });
    expect(parsed).toEqual({
      quantity: '12.5',
      unitCode: 'KG',
      proposedPriceXof: null,
      neededBy: null,
      message: 'Bonjour',
    });
  });

  it('parses a proposed price', () => {
    expect(
      purchaseRequestSchema(TODAY).parse({ ...base, proposedPriceXof: '23 000' }).proposedPriceXof,
    ).toBe(23000);
    expect(
      firstMessage(purchaseRequestSchema(TODAY).safeParse({ ...base, proposedPriceXof: '0' })),
    ).toBe('priceInvalid');
  });

  it('bounds the needed-by date', () => {
    const schema = purchaseRequestSchema(TODAY);
    expect(schema.safeParse({ ...base, neededBy: TODAY }).success).toBe(true);
    expect(firstMessage(schema.safeParse({ ...base, neededBy: '2026-12-02' }))).toBe(
      'neededByPast',
    );
    expect(firstMessage(schema.safeParse({ ...base, neededBy: '2028-01-01' }))).toBe(
      'neededByTooFar',
    );
  });

  it('limits the message', () => {
    expect(
      firstMessage(purchaseRequestSchema(TODAY).safeParse({ ...base, message: 'x'.repeat(501) })),
    ).toBe('tooLong');
  });
});

describe('openNeedSchema', () => {
  it('requires product and region', () => {
    const schema = openNeedSchema(TODAY);
    expect(
      schema.safeParse({
        ...base,
        categoryCode: 'CEREALS',
        productCode: 'MAIZE',
        regionCode: 'KARA',
      }).success,
    ).toBe(true);
    expect(
      firstMessage(
        schema.safeParse({
          ...base,
          categoryCode: 'CEREALS',
          productCode: 'MAIZE',
          regionCode: '',
        }),
      ),
    ).toBe('required');
  });
});
