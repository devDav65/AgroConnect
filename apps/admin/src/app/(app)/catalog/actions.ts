'use server';

import { adminApi } from '@/lib/admin-session';
import { mutate, uuidSchema } from '@/lib/mutation';
import {
  catalogCodeSchema,
  catalogFormSchema,
  type ActionResult,
  type CatalogFormInput,
  type CatalogKind,
} from '@/lib/schemas';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

const PATHS: Record<CatalogKind, string> = {
  category: '/catalog',
  product: '/catalog/products',
  unit: '/catalog/units',
};

function names(values: { nameFr: string; nameEe: string; nameKbp: string }) {
  return {
    fr: values.nameFr,
    ...(values.nameEe ? { ee: values.nameEe } : {}),
    ...(values.nameKbp ? { kbp: values.nameKbp } : {}),
  };
}

/** Identifiant d'un élément : UUID (catégorie, produit) ou code (unité). */
function keyOf(kind: CatalogKind, key: string): string | null {
  const parsed =
    kind === 'unit' ? catalogCodeSchema('unit').safeParse(key) : uuidSchema.safeParse(key);
  return parsed.success ? parsed.data : null;
}

export async function createCatalogItemAction(
  kind: CatalogKind,
  input: CatalogFormInput,
): Promise<ActionResult<unknown>> {
  const parsed = catalogFormSchema(kind, 'create').safeParse(input);
  if (!parsed.success) return invalid;
  const values = parsed.data;
  const api = await adminApi();
  const common = { code: values.code, names: names(values), sortOrder: values.sortOrder };
  return mutate(() => {
    if (kind === 'category') return api.POST('/api/v1/admin/catalog/categories', { body: common });
    if (kind === 'product') {
      return api.POST('/api/v1/admin/catalog/products', {
        body: { ...common, categoryId: values.categoryId },
      });
    }
    return api.POST('/api/v1/admin/catalog/units', {
      body: { ...common, ...(values.kgFactor ? { kgFactor: values.kgFactor } : {}) },
    });
  }, PATHS[kind]);
}

export async function updateCatalogItemAction(
  kind: CatalogKind,
  key: string,
  version: number,
  input: CatalogFormInput,
): Promise<ActionResult<unknown>> {
  const id = keyOf(kind, key);
  const parsed = catalogFormSchema(kind, 'update').safeParse(input);
  if (!id || !parsed.success || !Number.isInteger(version)) return invalid;
  const values = parsed.data;
  const api = await adminApi();
  const common = { names: names(values), sortOrder: values.sortOrder, version };
  return mutate(() => {
    if (kind === 'category') {
      return api.PUT('/api/v1/admin/catalog/categories/{categoryId}', {
        params: { path: { categoryId: id } },
        body: common,
      });
    }
    if (kind === 'product') {
      return api.PUT('/api/v1/admin/catalog/products/{productId}', {
        params: { path: { productId: id } },
        body: { ...common, categoryId: values.categoryId },
      });
    }
    return api.PUT('/api/v1/admin/catalog/units/{unitCode}', {
      params: { path: { unitCode: id } },
      body: common,
    });
  }, PATHS[kind]);
}

export async function setCatalogItemActiveAction(
  kind: CatalogKind,
  key: string,
  active: boolean,
): Promise<ActionResult<unknown>> {
  const id = keyOf(kind, key);
  if (!id) return invalid;
  const api = await adminApi();
  return mutate(() => {
    if (kind === 'category') {
      const params = { params: { path: { categoryId: id } } };
      return active
        ? api.POST('/api/v1/admin/catalog/categories/{categoryId}/activation', params)
        : api.POST('/api/v1/admin/catalog/categories/{categoryId}/deactivation', params);
    }
    if (kind === 'product') {
      const params = { params: { path: { productId: id } } };
      return active
        ? api.POST('/api/v1/admin/catalog/products/{productId}/activation', params)
        : api.POST('/api/v1/admin/catalog/products/{productId}/deactivation', params);
    }
    const params = { params: { path: { unitCode: id } } };
    return active
      ? api.POST('/api/v1/admin/catalog/units/{unitCode}/activation', params)
      : api.POST('/api/v1/admin/catalog/units/{unitCode}/deactivation', params);
  }, PATHS[kind]);
}
