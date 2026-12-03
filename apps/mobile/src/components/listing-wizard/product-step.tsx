import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Banner, Chip } from '@/components/ui';
import type { Catalog, CatalogLabels } from '@/lib/catalog';
import type { ListingDraft } from '@/lib/drafts/draft';
import { ChipGroup, StepLayout, type StepProps } from './step-layout';

type Value = Pick<ListingDraft, 'categoryCode' | 'productCode'>;

export function ProductStep({
  value,
  onNext,
  catalog,
  labels,
}: StepProps<Value> & { catalog: Catalog | undefined; labels: CatalogLabels }) {
  const { t } = useTranslation();
  const [category, setCategory] = useState(value.categoryCode);
  const [product, setProduct] = useState(value.productCode);
  const [missing, setMissing] = useState(false);
  const categories = catalog?.categories ?? [];
  const products = categories.find((c) => c.code === category)?.products ?? [];

  return (
    <StepLayout
      title={t('wizard.product.title')}
      onNext={() => {
        if (!category || !product) {
          setMissing(true);
          return;
        }
        onNext({ categoryCode: category, productCode: product });
      }}
    >
      <ChipGroup label={t('filters.category')}>
        {categories.map((c) => (
          <Chip
            key={c.code}
            label={labels.category(c.code)}
            selected={category === c.code}
            onPress={() => {
              setCategory(c.code ?? '');
              setProduct('');
            }}
          />
        ))}
      </ChipGroup>
      {products.length > 0 ? (
        <ChipGroup label={t('filters.product')}>
          {products.map((p) => (
            <Chip
              key={p.code}
              label={labels.product(p.code)}
              selected={product === p.code}
              onPress={() => setProduct(p.code ?? '')}
            />
          ))}
        </ChipGroup>
      ) : null}
      {missing && !product ? <Banner tone="danger" message={t('wizard.product.missing')} /> : null}
    </StepLayout>
  );
}
