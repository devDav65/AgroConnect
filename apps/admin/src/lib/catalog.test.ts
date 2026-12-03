import { describe, expect, it } from 'vitest';
import fr from '../../messages/fr.json';
import { formatKgFactor, unitRow } from './catalog';
import { catalogFormSchema, type CatalogFormInput } from './schemas';

const base: CatalogFormInput = {
  code: 'SWEET_POTATO',
  nameFr: '  Patate douce ',
  nameEe: '',
  nameKbp: '',
  sortOrder: '3',
  categoryId: '',
  kgFactor: '',
};

function issues(kind: 'category' | 'product' | 'unit', mode: 'create' | 'update', input: object) {
  const result = catalogFormSchema(kind, mode).safeParse({ ...base, ...input });
  return result.success ? [] : result.error.issues.map((i) => `${i.path.join('.')}:${i.message}`);
}

describe('catalog form schema', () => {
  it('accepts a valid category and converts the order to a number', () => {
    const result = catalogFormSchema('category', 'create').parse(base);
    expect(result.nameFr).toBe('Patate douce');
    expect(result.sortOrder).toBe(3);
  });

  it('rejects invalid codes, names and orders with translatable keys', () => {
    expect(issues('category', 'create', { code: 'patate' })).toEqual(['code:catalogCodeInvalid']);
    expect(issues('category', 'create', { nameFr: '   ' })).toEqual(['nameFr:required']);
    expect(issues('category', 'create', { nameEe: 'x'.repeat(81) })).toEqual(['nameEe:tooLong']);
    expect(issues('category', 'create', { sortOrder: '-1' })).toEqual([
      'sortOrder:sortOrderInvalid',
    ]);
    expect(issues('unit', 'create', { code: 'K'.repeat(33) })).toEqual(['code:tooLong']);
  });

  it('ignores the code when updating (it never changes)', () => {
    expect(issues('category', 'update', { code: 'anything' })).toEqual([]);
  });

  it('requires a category for a product', () => {
    expect(issues('product', 'create', { categoryId: '' })).toEqual(['categoryId:required']);
    expect(
      issues('product', 'create', { categoryId: '0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05' }),
    ).toEqual([]);
  });

  it('accepts an empty or positive kg factor with 3 decimals at most', () => {
    expect(issues('unit', 'create', { kgFactor: '' })).toEqual([]);
    expect(issues('unit', 'create', { kgFactor: '2.5' })).toEqual([]);
    for (const kgFactor of ['0', '-1', '1.2345', 'abc', '1,5']) {
      expect(issues('unit', 'create', { kgFactor })).toEqual(['kgFactor:kgFactorInvalid']);
    }
    // Le facteur n'est pas modifiable : ignoré en modification.
    expect(issues('unit', 'update', { kgFactor: 'abc' })).toEqual([]);
  });
});

describe('catalog display', () => {
  it('formats kg factors without useless decimals', () => {
    expect(formatKgFactor('50.000')).toBe('50');
    expect(formatKgFactor('1000.000')).toBe('1000');
    expect(formatKgFactor('2.500')).toBe('2,5');
    expect(formatKgFactor(null)).toBeNull();
  });

  it('keeps the factor of a unit as a plain decimal in the form values', () => {
    const row = unitRow(
      { code: 'BAG_25KG', names: { fr: 'Sac de 25 kg' }, kgFactor: '2.500', version: 2 },
      '',
    );
    expect(row.values.kgFactor).toBe('2.5');
    expect(row.version).toBe(2);
  });
});

describe('French messages', () => {
  it('translate every catalog error code and form key', () => {
    for (const code of [
      'CATEGORY_NOT_FOUND',
      'PRODUCT_NOT_FOUND',
      'UNIT_NOT_FOUND',
      'CATALOG_CODE_TAKEN',
      'CATEGORY_INACTIVE',
      'CONFLICT',
      'VALIDATION_FAILED',
    ]) {
      expect(fr.Errors, code).toHaveProperty(code);
    }
    for (const key of ['catalogCodeInvalid', 'sortOrderInvalid', 'kgFactorInvalid']) {
      expect(fr.Forms, key).toHaveProperty(key);
    }
  });
});
