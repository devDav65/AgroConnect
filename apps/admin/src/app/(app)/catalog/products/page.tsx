import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { CatalogItemDialog } from '@/components/catalog-item-dialog';
import { CatalogTable } from '@/components/catalog-table';
import { EmptyState, Forbidden, ServerUnavailable } from '@/components/states';
import { Label, Select } from '@/components/ui/input';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { productRow } from '@/lib/catalog';
import { PERMISSIONS } from '@/lib/permissions';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export default async function ProductsPage({ searchParams }: PageProps<'/catalog/products'>) {
  if (!(await hasPermission(PERMISSIONS.catalogManage))) return <Forbidden />;
  const search = await searchParams;
  const categoryId =
    typeof search.category === 'string' && UUID.test(search.category) ? search.category : undefined;
  const [t, tCommon, api] = await Promise.all([
    getTranslations('Catalog'),
    getTranslations('Common'),
    adminApi(),
  ]);
  const [categories, products] = await Promise.all([
    api.GET('/api/v1/admin/catalog/categories'),
    api.GET('/api/v1/admin/catalog/products', { params: { query: { categoryId } } }),
  ]);
  if (!categories.data || !products.data) {
    problemCode(products.response, products.error);
    return <ServerUnavailable />;
  }
  const options = categories.data.map((category) => ({
    id: category.id ?? '',
    name: category.names?.fr ?? '',
    active: category.active ?? false,
  }));
  const nameOf = new Map(options.map((option) => [option.id, option.name]));
  return (
    <section aria-labelledby="products-title" className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="products-title" className="text-lg font-semibold">
          {t('products')}
        </h2>
        <CatalogItemDialog
          kind="product"
          categories={options}
          defaultCategoryId={categoryId ?? ''}
        />
      </div>
      <form
        method="get"
        action="/catalog/products"
        role="search"
        className="flex flex-wrap items-end gap-3 rounded-xl border p-4"
      >
        <div className="flex min-w-60 flex-col gap-1.5">
          <Label htmlFor="category">{t('category')}</Label>
          <Select id="category" name="category" defaultValue={categoryId ?? ''}>
            <option value="">{tCommon('all')}</option>
            {options.map((option) => (
              <option key={option.id} value={option.id}>
                {option.name}
              </option>
            ))}
          </Select>
        </div>
        <button
          type="submit"
          className="inline-flex h-11 items-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground md:h-9"
        >
          {t('filter')}
        </button>
        <Link
          href="/catalog/products"
          className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
        >
          {tCommon('reset')}
        </Link>
      </form>
      {products.data.length === 0 ? (
        <EmptyState>{t('emptyProducts')}</EmptyState>
      ) : (
        <CatalogTable
          kind="product"
          detailHeader={t('category')}
          categories={options}
          rows={products.data.map((product) =>
            productRow(product, nameOf.get(product.categoryId ?? '') ?? ''),
          )}
        />
      )}
    </section>
  );
}
