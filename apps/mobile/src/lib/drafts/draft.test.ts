import {
  firstInvalidStep,
  fromIsoDate,
  newDraft,
  toIsoDate,
  toListingFields,
  type ListingDraft,
} from './draft';

const NOW = new Date('2026-12-03T10:00:00Z');

function complete(): ListingDraft {
  return {
    ...newDraft({ id: 'd1', idempotencyKey: 'k1', ownerId: 'u1' }, NOW),
    categoryCode: 'CEREALS',
    productCode: 'MAIZE',
    quantity: '12,5',
    unitCode: 'BAG_100KG',
    priceXof: '25 000',
    negotiable: false,
    regionCode: 'PLATEAUX',
    locality: ' Atakpamé ',
    photos: [
      { id: 'p1', uri: 'file:///p1.jpg', width: 1280, height: 960, sizeBytes: 1000, mediaId: 'm1' },
    ],
  };
}

describe('brouillon', () => {
  it('commence à aujourd’hui, négociable, sans rien d’autre', () => {
    const draft = newDraft({ id: 'd1', idempotencyKey: 'k1', ownerId: 'u1' }, NOW);
    expect(draft.availableFrom).toBe('2026-12-03');
    expect(draft.status).toBe('draft');
    expect(firstInvalidStep(draft, '2026-12-03')).toBe('product');
  });

  it('indique la première étape à compléter', () => {
    expect(firstInvalidStep({ ...complete(), priceXof: '0' }, '2026-12-03')).toBe('quantity');
    expect(firstInvalidStep({ ...complete(), availableUntil: '2026-12-01' }, '2026-12-03')).toBe(
      'availability',
    );
    expect(firstInvalidStep({ ...complete(), regionCode: '' }, '2026-12-03')).toBe('place');
    expect(firstInvalidStep({ ...complete(), photos: [] }, '2026-12-03')).toBe('photos');
    expect(firstInvalidStep({ ...complete(), description: 'x'.repeat(1001) }, '2026-12-03')).toBe(
      'review',
    );
    expect(firstInvalidStep(complete(), '2026-12-03')).toBeNull();
  });

  it('produit le corps de l’API, normalisé et sans champs vides', () => {
    expect(toListingFields(complete())).toEqual({
      productCode: 'MAIZE',
      quantity: '12.5',
      unitCode: 'BAG_100KG',
      priceXof: 25000,
      negotiable: false,
      availableFrom: '2026-12-03',
      regionCode: 'PLATEAUX',
      locality: 'Atakpamé',
      photoIds: ['m1'],
    });
  });

  it('refuse une photo pas encore envoyée', () => {
    const draft = complete();
    draft.photos[0].mediaId = null;
    expect(() => toListingFields(draft)).toThrow();
  });

  it('convertit les dates du sélecteur sans décalage', () => {
    expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
    expect(toIsoDate(fromIsoDate('2026-12-31'))).toBe('2026-12-31');
  });
});
