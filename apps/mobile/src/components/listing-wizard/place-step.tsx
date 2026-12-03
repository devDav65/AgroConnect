import { zodResolver } from '@hookform/resolvers/zod';
import { listingPlaceSchema } from '@agriconnect/shared';
import { useState } from 'react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import type { z } from 'zod';
import { FormTextField } from '@/components/form-text-field';
import { Banner, Button, Chip, Text } from '@/components/ui';
import type { Catalog, CatalogLabels } from '@/lib/catalog';
import type { ListingDraft } from '@/lib/drafts/draft';
import { currentPosition } from '@/lib/location';
import { colors } from '@/theme/tokens';
import { ChipGroup, StepLayout, type StepProps } from './step-layout';

type Value = Pick<ListingDraft, 'regionCode' | 'locality' | 'location'>;
type Input = z.input<typeof listingPlaceSchema>;

/** Lieu : région (obligatoire), village ou marché, position exacte facultative (jamais montrée). */
export function PlaceStep({
  value,
  onNext,
  catalog,
  labels,
}: StepProps<Value> & { catalog: Catalog | undefined; labels: CatalogLabels }) {
  const { t } = useTranslation();
  const [locating, setLocating] = useState(false);
  const [locationError, setLocationError] = useState<string | null>(null);
  const { control, handleSubmit, formState, setValue } = useForm<Input, unknown, Input>({
    resolver: zodResolver(listingPlaceSchema),
    defaultValues: value,
  });
  const location = useWatch({ control, name: 'location' });

  async function locate() {
    setLocating(true);
    setLocationError(null);
    const result = await currentPosition();
    setLocating(false);
    if (result.ok) setValue('location', result.point);
    else
      setLocationError(t(result.reason === 'denied' ? 'location.denied' : 'location.unavailable'));
  }

  return (
    <StepLayout
      title={t('wizard.place.title')}
      onNext={() =>
        void handleSubmit((values) => onNext({ ...values, locality: values.locality.trim() }))()
      }
    >
      <Controller
        control={control}
        name="regionCode"
        render={({ field }) => (
          <ChipGroup label={t('filters.region')}>
            {(catalog?.regions ?? []).map((region) => (
              <Chip
                key={region.code}
                label={labels.region(region.code)}
                selected={field.value === region.code}
                onPress={() => field.onChange(region.code)}
              />
            ))}
          </ChipGroup>
        )}
      />
      {formState.errors.regionCode ? (
        <Banner tone="danger" message={t('wizard.place.regionMissing')} />
      ) : null}
      <FormTextField
        control={control}
        name="locality"
        label={t('wizard.place.locality')}
        hint={t('wizard.place.localityHint')}
        autoCapitalize="words"
      />
      <View>
        <Text variant="bodyStrong">{t('wizard.place.position')}</Text>
        <Text color={colors.textMuted}>{t('wizard.place.positionHint')}</Text>
      </View>
      {locationError ? <Banner tone="warning" message={locationError} /> : null}
      {location ? (
        <>
          <Banner tone="success" message={t('wizard.place.positionSaved')} />
          <Button
            variant="text"
            label={t('wizard.place.positionRemove')}
            onPress={() => setValue('location', null)}
          />
        </>
      ) : (
        <Button
          variant="secondary"
          label={t('wizard.place.positionAdd')}
          loading={locating}
          onPress={locate}
        />
      )}
    </StepLayout>
  );
}
