import { activeFilterCount, EMPTY_FILTERS, toSearchQuery } from './search-filters';

describe('toSearchQuery', () => {
  it('omet les champs vides et un texte trop court', () => {
    expect(toSearchQuery({ ...EMPTY_FILTERS, q: ' m ' }, 0, 20)).toEqual({ page: 0, size: 20 });
  });

  it('transmet les filtres, la position arrondie et le tri', () => {
    expect(
      toSearchQuery(
        {
          q: ' maïs ',
          categoryCode: 'CEREALS',
          productCode: 'MAIZE',
          regionCode: 'PLATEAUX',
          minPriceXof: 0,
          maxPriceXof: 30000,
          near: { latitude: 6.131944, longitude: 1.222812 },
          sort: 'distance',
        },
        2,
        20,
      ),
    ).toEqual({
      q: 'maïs',
      categoryCode: 'CEREALS',
      productCode: 'MAIZE',
      regionCode: 'PLATEAUX',
      minPriceXof: 0,
      maxPriceXof: 30000,
      latitude: 6.132,
      longitude: 1.223,
      sort: 'distance,asc',
      page: 2,
      size: 20,
    });
  });

  it('ignore le tri par distance sans position', () => {
    expect(toSearchQuery({ ...EMPTY_FILTERS, sort: 'distance' }, 0, 20)).toEqual({
      page: 0,
      size: 20,
    });
    expect(toSearchQuery({ ...EMPTY_FILTERS, sort: 'priceAsc' }, 0, 20).sort).toBe('priceXof,asc');
  });

  it('compte les filtres actifs', () => {
    expect(activeFilterCount(EMPTY_FILTERS)).toBe(0);
    expect(activeFilterCount({ ...EMPTY_FILTERS, regionCode: 'KARA', minPriceXof: 0 })).toBe(2);
  });
});
