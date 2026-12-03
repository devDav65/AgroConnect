/**
 * Libellés du catalogue (catégories, produits, unités, régions) pour le mobile et le web. Types
 * structurels compatibles avec `PublicCatalog` du client généré, sans en dépendre.
 */
export type LocalizedNames = { fr: string; ee?: string; kbp?: string };

type Coded = { code?: string; names?: LocalizedNames };

export type CatalogLike = {
  categories?: (Coded & { products?: Coded[] })[];
  units?: Coded[];
  regions?: Coded[];
};

/** Libellé dans la langue choisie, ou en français (jamais de traduction inventée). */
export function localized(
  names: LocalizedNames | undefined,
  language: string | null | undefined,
): string {
  if (!names) return '';
  const value = language === 'ee' ? names.ee : language === 'kbp' ? names.kbp : undefined;
  return value?.trim() ? value : names.fr;
}

export type CatalogLabels = {
  category: (code: string | undefined) => string;
  product: (code: string | undefined) => string;
  unit: (code: string | undefined) => string;
  region: (code: string | undefined) => string;
};

/** Code → libellé ; un code inconnu (référentiel pas encore chargé) s'affiche tel quel. */
export function catalogLabels(
  catalog: CatalogLike | undefined,
  language?: string | null,
): CatalogLabels {
  const categories = new Map<string, string>();
  const products = new Map<string, string>();
  for (const category of catalog?.categories ?? []) {
    if (category.code) categories.set(category.code, localized(category.names, language));
    for (const product of category.products ?? []) {
      if (product.code) products.set(product.code, localized(product.names, language));
    }
  }
  const units = new Map<string, string>();
  for (const unit of catalog?.units ?? []) {
    if (unit.code) units.set(unit.code, localized(unit.names, language));
  }
  const regions = new Map<string, string>();
  for (const region of catalog?.regions ?? []) {
    if (region.code) regions.set(region.code, localized(region.names, language));
  }
  const lookup = (map: Map<string, string>) => (code: string | undefined) =>
    code ? (map.get(code) ?? code) : '';
  return {
    category: lookup(categories),
    product: lookup(products),
    unit: lookup(units),
    region: lookup(regions),
  };
}
