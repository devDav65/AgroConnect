import { describe, expect, it } from 'vitest';
import { isListingId, parseSearchParams, searchHref, toApiQuery } from './listing-search';

describe('parseSearchParams', () => {
  it('garde les filtres valides', () => {
    const filters = parseSearchParams({
      q: ' maïs ',
      categoryCode: 'CEREALS',
      productCode: 'MAIZE',
      regionCode: 'PLATEAUX',
      minPriceXof: '10 000',
      maxPriceXof: '30000',
      sort: 'priceAsc',
      page: '3',
    });
    expect(filters).toEqual({
      q: 'maïs',
      categoryCode: 'CEREALS',
      productCode: 'MAIZE',
      regionCode: 'PLATEAUX',
      minPriceXof: 10000,
      maxPriceXof: 30000,
      sort: 'priceAsc',
      page: 3,
    });
  });

  it('ignore les valeurs invalides au lieu de les transmettre', () => {
    const filters = parseSearchParams({
      categoryCode: "drop table'",
      regionCode: 'plateaux',
      minPriceXof: '-5',
      maxPriceXof: '1e9',
      sort: 'sellerId',
      page: '0',
    });
    expect(filters).toMatchObject({
      categoryCode: null,
      regionCode: null,
      minPriceXof: null,
      maxPriceXof: null,
      sort: 'recent',
      page: 1,
    });
    expect(parseSearchParams({ page: '9999' }).page).toBe(1);
    expect(parseSearchParams({ q: ['a', 'b'] }).q).toBe('a');
  });

  it('remet dans l’ordre un prix minimum supérieur au maximum', () => {
    expect(parseSearchParams({ minPriceXof: '500', maxPriceXof: '100' })).toMatchObject({
      minPriceXof: 100,
      maxPriceXof: 500,
    });
  });
});

describe('toApiQuery et searchHref', () => {
  it('convertit la page et omet les champs vides', () => {
    expect(toApiQuery(parseSearchParams({ q: 'm', page: '2' }))).toEqual({ page: 1, size: 24 });
    expect(toApiQuery(parseSearchParams({ sort: 'priceDesc' })).sort).toBe('priceXof,desc');
  });

  it('reconstruit le lien d’une autre page', () => {
    const filters = parseSearchParams({ q: 'maïs', regionCode: 'KARA', sort: 'priceAsc' });
    expect(searchHref(filters, 2)).toBe(
      '/annonces?q=ma%C3%AFs&regionCode=KARA&sort=priceAsc&page=2',
    );
    expect(searchHref(parseSearchParams({}), 1)).toBe('/annonces');
  });

  it('valide les identifiants', () => {
    expect(isListingId('0193a5e2-7c1d-7b3e-9f20-000000000001')).toBe(true);
    expect(isListingId('../admin')).toBe(false);
  });
});
