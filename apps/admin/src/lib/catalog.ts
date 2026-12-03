import type { components } from '@agriconnect/api-client';
import type { CatalogRow } from '@/components/catalog-table';

type Names = components['schemas']['LocalizedText'] | undefined;
type CategoryView = components['schemas']['CategoryView'];
type ProductView = components['schemas']['ProductView'];
type UnitView = components['schemas']['UnitView'];

/** Facteur vers le kg pour l'affichage (« 50 » au lieu de « 50.000 »), virgule décimale. */
export function formatKgFactor(factor: string | undefined | null): string | null {
  if (!factor) return null;
  return factor.replace(/\.?0+$/, '').replace('.', ',');
}

function row(
  key: string | undefined,
  code: string | undefined,
  names: Names,
  item: { sortOrder?: number; active?: boolean; version?: number },
  detail: string,
  extra: { categoryId?: string; kgFactor?: string } = {},
): CatalogRow {
  return {
    key: key ?? '',
    code: code ?? '',
    version: item.version ?? 0,
    active: item.active ?? false,
    names: { fr: names?.fr ?? '', ee: names?.ee, kbp: names?.kbp },
    detail,
    values: {
      code: code ?? '',
      nameFr: names?.fr ?? '',
      nameEe: names?.ee ?? '',
      nameKbp: names?.kbp ?? '',
      sortOrder: String(item.sortOrder ?? 0),
      categoryId: extra.categoryId ?? '',
      kgFactor: extra.kgFactor ?? '',
    },
  };
}

export function categoryRow(category: CategoryView, detail: string): CatalogRow {
  return row(category.id, category.code, category.names, category, detail);
}

export function productRow(product: ProductView, detail: string): CatalogRow {
  return row(product.id, product.code, product.names, product, detail, {
    categoryId: product.categoryId,
  });
}

export function unitRow(unit: UnitView, detail: string): CatalogRow {
  return row(unit.code, unit.code, unit.names, unit, detail, {
    kgFactor: formatKgFactor(unit.kgFactor)?.replace(',', '.') ?? '',
  });
}
