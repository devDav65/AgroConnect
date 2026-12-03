import { priceXofField } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Banner, Button, Chip, Screen, Text, TextField } from '@/components/ui';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { currentPosition } from '@/lib/location';
import { usePrefsStore } from '@/lib/prefs-store';
import {
  EMPTY_FILTERS,
  useSearchStore,
  type SearchFilters,
  type SearchSort,
} from '@/lib/search-filters';
import { spacing } from '@/theme/tokens';

const SORTS: SearchSort[] = ['recent', 'priceAsc', 'priceDesc', 'distance'];

function parsePrice(value: string): number | null | 'invalid' {
  if (!value.trim()) return null;
  const parsed = priceXofField.safeParse(value);
  return parsed.success ? parsed.data : 'invalid';
}

/** Filtres de la recherche : catégorie, produit, région, prix, position, tri. */
export default function SearchFiltersScreen() {
  const { t } = useTranslation();
  const language = usePrefsStore((s) => s.language);
  const current = useSearchStore((s) => s.filters);
  const setFilters = useSearchStore((s) => s.setFilters);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const [draft, setDraft] = useState<SearchFilters>(current);
  const [minPrice, setMinPrice] = useState(current.minPriceXof?.toString() ?? '');
  const [maxPrice, setMaxPrice] = useState(current.maxPriceXof?.toString() ?? '');
  const [locating, setLocating] = useState(false);
  const [locationError, setLocationError] = useState<string | null>(null);

  const categories = catalog.data?.categories ?? [];
  const products = categories.find((c) => c.code === draft.categoryCode)?.products ?? [];
  const min = parsePrice(minPrice);
  const max = parsePrice(maxPrice);
  const priceError =
    min === 'invalid' || max === 'invalid'
      ? t('forms.priceInvalid')
      : min != null && max != null && min > max
        ? t('filters.priceOrder')
        : undefined;

  const update = (changes: Partial<SearchFilters>) => setDraft((d) => ({ ...d, ...changes }));

  async function locate() {
    setLocating(true);
    setLocationError(null);
    const result = await currentPosition();
    setLocating(false);
    if (result.ok) update({ near: result.point, sort: 'distance' });
    else
      setLocationError(t(result.reason === 'denied' ? 'location.denied' : 'location.unavailable'));
  }

  return (
    <Screen>
      <Section title={t('filters.category')}>
        <Chip
          label={t('filters.all')}
          selected={!draft.categoryCode}
          onPress={() => update({ categoryCode: null, productCode: null })}
        />
        {categories.map((category) => (
          <Chip
            key={category.code}
            label={labels.category(category.code)}
            selected={draft.categoryCode === category.code}
            onPress={() => update({ categoryCode: category.code ?? null, productCode: null })}
          />
        ))}
      </Section>

      {products.length > 0 ? (
        <Section title={t('filters.product')}>
          <Chip
            label={t('filters.all')}
            selected={!draft.productCode}
            onPress={() => update({ productCode: null })}
          />
          {products.map((product) => (
            <Chip
              key={product.code}
              label={labels.product(product.code)}
              selected={draft.productCode === product.code}
              onPress={() => update({ productCode: product.code ?? null })}
            />
          ))}
        </Section>
      ) : null}

      <Section title={t('filters.region')}>
        <Chip
          label={t('filters.all')}
          selected={!draft.regionCode}
          onPress={() => update({ regionCode: null })}
        />
        {(catalog.data?.regions ?? []).map((region) => (
          <Chip
            key={region.code}
            label={labels.region(region.code)}
            selected={draft.regionCode === region.code}
            onPress={() => update({ regionCode: region.code ?? null })}
          />
        ))}
      </Section>

      <View style={styles.section}>
        <Text variant="heading">{t('filters.price')}</Text>
        <TextField
          label={t('filters.minPrice')}
          keyboardType="number-pad"
          value={minPrice}
          onChangeText={setMinPrice}
        />
        <TextField
          label={t('filters.maxPrice')}
          keyboardType="number-pad"
          value={maxPrice}
          onChangeText={setMaxPrice}
          error={priceError}
        />
      </View>

      <View style={styles.section}>
        <Text variant="heading">{t('filters.nearMe')}</Text>
        <Text>{t('filters.nearMeHint')}</Text>
        {locationError ? <Banner tone="warning" message={locationError} /> : null}
        {draft.near ? (
          <Button
            variant="secondary"
            label={t('filters.forgetPosition')}
            onPress={() =>
              update({ near: null, sort: draft.sort === 'distance' ? 'recent' : draft.sort })
            }
          />
        ) : (
          <Button
            variant="secondary"
            label={t('filters.useMyPosition')}
            loading={locating}
            onPress={locate}
          />
        )}
      </View>

      <Section title={t('filters.sort')}>
        {SORTS.map((sort) => (
          <Chip
            key={sort}
            label={t(`filters.sorts.${sort}`)}
            selected={draft.sort === sort}
            disabled={sort === 'distance' && !draft.near}
            onPress={() => update({ sort })}
          />
        ))}
      </Section>

      <Button
        label={t('filters.apply')}
        disabled={Boolean(priceError)}
        onPress={() => {
          setFilters({
            ...draft,
            minPriceXof: typeof min === 'number' ? min : null,
            maxPriceXof: typeof max === 'number' ? max : null,
          });
          router.back();
        }}
      />
      <Button
        variant="text"
        label={t('filters.reset')}
        onPress={() => {
          setDraft({ ...EMPTY_FILTERS, q: draft.q });
          setMinPrice('');
          setMaxPrice('');
        }}
      />
    </Screen>
  );
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <View style={styles.section}>
      <Text variant="heading">{title}</Text>
      <View style={styles.chips}>{children}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: spacing.sm },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
});
