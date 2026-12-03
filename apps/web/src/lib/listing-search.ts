/**
 * Filtres de la recherche d'annonces, lus depuis l'URL (`/annonces?…`) : partageables et utilisables
 * sans JavaScript. Toute valeur invalide est ignorée (jamais transmise telle quelle au backend).
 */
export type WebSort = 'recent' | 'priceAsc' | 'priceDesc';

export type WebSearchFilters = {
  q: string;
  categoryCode: string | null;
  productCode: string | null;
  regionCode: string | null;
  minPriceXof: number | null;
  maxPriceXof: number | null;
  sort: WebSort;
  /** Page affichée, à partir de 1. */
  page: number;
};

export const PAGE_SIZE = 24;
const MAX_PAGE = 500;
const CODE = /^[A-Z][A-Z0-9_]{0,49}$/;
const SORTS: Record<WebSort, string | undefined> = {
  recent: undefined,
  priceAsc: 'priceXof,asc',
  priceDesc: 'priceXof,desc',
};

type RawParams = Record<string, string | string[] | undefined>;

function first(value: string | string[] | undefined): string {
  return (Array.isArray(value) ? value[0] : value)?.trim() ?? '';
}

function code(value: string | string[] | undefined): string | null {
  const text = first(value);
  return CODE.test(text) ? text : null;
}

function amount(value: string | string[] | undefined): number | null {
  const digits = first(value).replace(/[\s.]/g, '');
  if (!/^\d{1,13}$/.test(digits)) return null;
  return Number(digits);
}

export function parseSearchParams(params: RawParams): WebSearchFilters {
  const sort = first(params.sort);
  const page = Number(first(params.page));
  let minPriceXof = amount(params.minPriceXof);
  let maxPriceXof = amount(params.maxPriceXof);
  if (minPriceXof != null && maxPriceXof != null && minPriceXof > maxPriceXof) {
    [minPriceXof, maxPriceXof] = [maxPriceXof, minPriceXof];
  }
  return {
    q: first(params.q).slice(0, 100),
    categoryCode: code(params.categoryCode),
    productCode: code(params.productCode),
    regionCode: code(params.regionCode),
    minPriceXof,
    maxPriceXof,
    sort: sort in SORTS ? (sort as WebSort) : 'recent',
    page: Number.isInteger(page) && page >= 1 && page <= MAX_PAGE ? page : 1,
  };
}

/** Paramètres de `GET /api/v1/listings` (page à partir de 0). */
export function toApiQuery(filters: WebSearchFilters) {
  const sort = SORTS[filters.sort];
  return {
    ...(filters.q.length >= 2 ? { q: filters.q } : {}),
    ...(filters.categoryCode ? { categoryCode: filters.categoryCode } : {}),
    ...(filters.productCode ? { productCode: filters.productCode } : {}),
    ...(filters.regionCode ? { regionCode: filters.regionCode } : {}),
    ...(filters.minPriceXof != null ? { minPriceXof: filters.minPriceXof } : {}),
    ...(filters.maxPriceXof != null ? { maxPriceXof: filters.maxPriceXof } : {}),
    ...(sort ? { sort } : {}),
    page: filters.page - 1,
    size: PAGE_SIZE,
  };
}

/** Lien vers une autre page de la même recherche. */
export function searchHref(filters: WebSearchFilters, page: number): string {
  const params = new URLSearchParams();
  if (filters.q) params.set('q', filters.q);
  if (filters.categoryCode) params.set('categoryCode', filters.categoryCode);
  if (filters.productCode) params.set('productCode', filters.productCode);
  if (filters.regionCode) params.set('regionCode', filters.regionCode);
  if (filters.minPriceXof != null) params.set('minPriceXof', String(filters.minPriceXof));
  if (filters.maxPriceXof != null) params.set('maxPriceXof', String(filters.maxPriceXof));
  if (filters.sort !== 'recent') params.set('sort', filters.sort);
  if (page > 1) params.set('page', String(page));
  const query = params.toString();
  return query ? `/annonces?${query}` : '/annonces';
}

/** Identifiant d'annonce (UUID) accepté dans l'URL. */
export function isListingId(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}
