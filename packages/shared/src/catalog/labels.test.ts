import { describe, expect, it } from 'vitest';
import { catalogLabels, localized } from './labels';

const catalog = {
  categories: [
    {
      code: 'CEREALS',
      names: { fr: 'Céréales', ee: 'Nuku' },
      products: [{ code: 'MAIZE', names: { fr: 'Maïs' } }],
    },
  ],
  units: [{ code: 'BAG_100KG', names: { fr: 'Sac de 100 kg' }, kgFactor: '100.000' }],
  regions: [{ code: 'PLATEAUX', names: { fr: 'Plateaux' } }],
};

describe('catalogLabels', () => {
  it('traduit les codes en libellés', () => {
    const labels = catalogLabels(catalog, 'fr');
    expect(labels.category('CEREALS')).toBe('Céréales');
    expect(labels.product('MAIZE')).toBe('Maïs');
    expect(labels.unit('BAG_100KG')).toBe('Sac de 100 kg');
    expect(labels.region('PLATEAUX')).toBe('Plateaux');
  });

  it('retombe sur le français, puis sur le code', () => {
    const labels = catalogLabels(catalog, 'kbp');
    expect(labels.category('CEREALS')).toBe('Céréales');
    expect(catalogLabels(catalog, 'ee').category('CEREALS')).toBe('Nuku');
    expect(labels.product('UNKNOWN')).toBe('UNKNOWN');
    expect(catalogLabels(undefined).region('KARA')).toBe('KARA');
    expect(localized({ fr: 'Maïs', ee: '  ' }, 'ee')).toBe('Maïs');
  });
});
