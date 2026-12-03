import { describe, expect, it } from 'vitest';
import {
  addDaysIso,
  distanceLabel,
  formatQuantity,
  listingAvailabilitySchema,
  listingPhotosSchema,
  listingPlaceSchema,
  listingQuantitySchema,
  priceXofField,
  quantityField,
  todayIso,
} from './schemas';

function issue(result: {
  success: boolean;
  error?: { issues: { message: string; path: PropertyKey[] }[] };
}) {
  return result.error?.issues.map((i) => `${i.path.join('.')}:${i.message}`);
}

describe('quantityField', () => {
  it('accepte la virgule française et les espaces', () => {
    expect(quantityField.parse('12,5')).toBe('12.5');
    expect(quantityField.parse(' 1 500 ')).toBe('1500');
    expect(quantityField.parse('0.125')).toBe('0.125');
  });

  it('refuse zéro, le négatif, plus de 3 décimales et le texte', () => {
    for (const value of ['0', '0,000', '-3', '1.2345', 'abc', '1e3', '123456789012']) {
      expect(quantityField.safeParse(value).success, value).toBe(false);
    }
    expect(issue(quantityField.safeParse(''))).toEqual([':required']);
  });
});

describe('priceXofField', () => {
  it('donne un entier FCFA', () => {
    expect(priceXofField.parse('25 000')).toBe(25000);
    expect(priceXofField.parse('1.500')).toBe(1500);
  });

  it('refuse zéro, les décimales et les montants démesurés', () => {
    for (const value of ['0', '12,5', '-1', 'mille', '10000000000000']) {
      expect(priceXofField.safeParse(value).success, value).toBe(false);
    }
  });
});

describe('listingQuantitySchema', () => {
  it('valide quantité, unité, prix et négociation', () => {
    expect(
      listingQuantitySchema.parse({
        quantity: '50',
        unitCode: 'BAG_100KG',
        priceXof: '25000',
        negotiable: true,
      }),
    ).toEqual({ quantity: '50', unitCode: 'BAG_100KG', priceXof: 25000, negotiable: true });
    expect(
      listingQuantitySchema.safeParse({
        quantity: '50',
        unitCode: '',
        priceXof: '1',
        negotiable: false,
      }).success,
    ).toBe(false);
  });
});

describe('listingAvailabilitySchema', () => {
  const today = '2026-12-03';
  const schema = listingAvailabilitySchema(today);

  it('accepte maintenant, sans date de fin ou avec une fin future', () => {
    expect(schema.safeParse({ availableFrom: today, availableUntil: null }).success).toBe(true);
    expect(
      schema.safeParse({ availableFrom: '2026-11-01', availableUntil: '2026-12-31' }).success,
    ).toBe(true);
  });

  it('refuse une fin passée, avant le début, ou un horizon de plus d’un an', () => {
    expect(
      issue(schema.safeParse({ availableFrom: '2026-11-01', availableUntil: '2026-12-02' })),
    ).toEqual(['availableUntil:availableUntilPast']);
    expect(
      issue(schema.safeParse({ availableFrom: '2026-12-20', availableUntil: '2026-12-10' })),
    ).toEqual(['availableUntil:availableUntilBeforeFrom']);
    expect(issue(schema.safeParse({ availableFrom: '2028-01-01', availableUntil: null }))).toEqual([
      'availableFrom:availableFromTooFar',
    ]);
    expect(issue(schema.safeParse({ availableFrom: today, availableUntil: '2028-01-01' }))).toEqual(
      ['availableUntil:availabilityTooLong'],
    );
  });
});

describe('lieu et photos', () => {
  it('position facultative, lieu limité', () => {
    expect(
      listingPlaceSchema.safeParse({ regionCode: 'KARA', locality: '', location: null }).success,
    ).toBe(true);
    expect(
      listingPlaceSchema.safeParse({
        regionCode: 'KARA',
        locality: 'x'.repeat(101),
        location: null,
      }).success,
    ).toBe(false);
    expect(
      listingPlaceSchema.safeParse({
        regionCode: 'KARA',
        locality: '',
        location: { latitude: 95, longitude: 1 },
      }).success,
    ).toBe(false);
  });

  it('1 à 5 photos', () => {
    expect(issue(listingPhotosSchema.safeParse({ photos: [] }))).toEqual(['photos:photosRequired']);
    expect(listingPhotosSchema.safeParse({ photos: ['a', 'b', 'c', 'd', 'e', 'f'] }).success).toBe(
      false,
    );
    expect(listingPhotosSchema.safeParse({ photos: ['a'] }).success).toBe(true);
  });
});

describe('formatage', () => {
  it('formate les quantités et les distances', () => {
    expect(formatQuantity('12.500')).toBe('12,5');
    expect(formatQuantity('50.000')).toBe('50');
    expect(formatQuantity('1500.000')).toMatch(/^1\s500$/u);
    expect(distanceLabel(0)).toEqual({ key: 'distanceUnder1', km: 0 });
    expect(distanceLabel(156)).toEqual({ key: 'distanceKm', km: 156 });
  });

  it('calcule les dates ISO en UTC', () => {
    expect(todayIso(new Date('2026-12-03T23:59:00Z'))).toBe('2026-12-03');
    expect(addDaysIso('2026-12-31', 1)).toBe('2027-01-01');
  });
});
