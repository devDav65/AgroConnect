import { create } from 'zustand';

export type GeoPoint = { latitude: number; longitude: number };
export type SearchSort = 'recent' | 'priceAsc' | 'priceDesc' | 'distance';

export type SearchFilters = {
  q: string;
  categoryCode: string | null;
  productCode: string | null;
  regionCode: string | null;
  minPriceXof: number | null;
  maxPriceXof: number | null;
  near: GeoPoint | null;
  sort: SearchSort;
};

export const EMPTY_FILTERS: SearchFilters = {
  q: '',
  categoryCode: null,
  productCode: null,
  regionCode: null,
  minPriceXof: null,
  maxPriceXof: null,
  near: null,
  sort: 'recent',
};

const SORTS: Record<SearchSort, string | undefined> = {
  recent: undefined,
  priceAsc: 'priceXof,asc',
  priceDesc: 'priceXof,desc',
  distance: 'distance,asc',
};

/** Filtres de l'écran → paramètres de `GET /api/v1/listings` (champs vides omis). */
export function toSearchQuery(filters: SearchFilters, page: number, size: number) {
  const q = filters.q.trim();
  const sort = filters.sort === 'distance' && !filters.near ? undefined : SORTS[filters.sort];
  return {
    ...(q.length >= 2 ? { q } : {}),
    ...(filters.categoryCode ? { categoryCode: filters.categoryCode } : {}),
    ...(filters.productCode ? { productCode: filters.productCode } : {}),
    ...(filters.regionCode ? { regionCode: filters.regionCode } : {}),
    ...(filters.minPriceXof != null ? { minPriceXof: filters.minPriceXof } : {}),
    ...(filters.maxPriceXof != null ? { maxPriceXof: filters.maxPriceXof } : {}),
    ...(filters.near
      ? {
          // 3 décimales (~100 m) suffisent pour une distance arrondie au km.
          latitude: Math.round(filters.near.latitude * 1000) / 1000,
          longitude: Math.round(filters.near.longitude * 1000) / 1000,
        }
      : {}),
    ...(sort ? { sort } : {}),
    page,
    size,
  };
}

/** Nombre de filtres actifs (hors texte et tri), pour le libellé du bouton « Filtres ». */
export function activeFilterCount(filters: SearchFilters): number {
  return [
    filters.categoryCode,
    filters.productCode,
    filters.regionCode,
    filters.minPriceXof,
    filters.maxPriceXof,
    filters.near,
  ].filter((value) => value != null).length;
}

type SearchStore = {
  filters: SearchFilters;
  setFilters: (filters: SearchFilters) => void;
  setQuery: (q: string) => void;
};

/** Filtres de la recherche en cours (mémoire seulement : la position n'est jamais enregistrée). */
export const useSearchStore = create<SearchStore>((set) => ({
  filters: EMPTY_FILTERS,
  setFilters: (filters) => set({ filters }),
  setQuery: (q) => set((state) => ({ filters: { ...state.filters, q } })),
}));
