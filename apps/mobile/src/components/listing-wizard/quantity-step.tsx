import { listingQuantitySchema } from '@agriconnect/shared';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import type { z } from 'zod';
import { FormTextField } from '@/components/form-text-field';
import { Banner, Chip } from '@/components/ui';
import type { Catalog, CatalogLabels } from '@/lib/catalog';
import type { ListingDraft } from '@/lib/drafts/draft';
import { validateOnly } from '@/lib/validate-only';
import { ChipGroup, StepLayout, type StepProps } from './step-layout';

type Value = Pick<ListingDraft, 'quantity' | 'unitCode' | 'priceXof' | 'negotiable'>;
type Input = z.input<typeof listingQuantitySchema>;

export function QuantityStep({
  value,
  onNext,
  nextLabel,
  busy,
  catalog,
  labels,
}: StepProps<Value> & { catalog: Catalog | undefined; labels: CatalogLabels }) {
  const { t } = useTranslation();
  const { control, handleSubmit, formState } = useForm<Input, unknown, Input>({
    // Validé par le schéma partagé ; le texte saisi (« 25 000 ») reste dans le brouillon.
    resolver: validateOnly(listingQuantitySchema),
    defaultValues: value,
  });
  const unit = useWatch({ control, name: 'unitCode' });

  return (
    <StepLayout
      title={t('wizard.quantity.title')}
      nextLabel={nextLabel}
      busy={busy}
      onNext={() => void handleSubmit(onNext)()}
    >
      <ChipGroup label={t('wizard.quantity.unit')}>
        {(catalog?.units ?? []).map((u) => (
          <Controller
            key={u.code}
            control={control}
            name="unitCode"
            render={({ field }) => (
              <Chip
                label={labels.unit(u.code)}
                selected={field.value === u.code}
                onPress={() => field.onChange(u.code)}
              />
            )}
          />
        ))}
      </ChipGroup>
      {formState.errors.unitCode ? (
        <Banner tone="danger" message={t('wizard.quantity.unitMissing')} />
      ) : null}
      <FormTextField
        control={control}
        name="quantity"
        label={t('wizard.quantity.quantity', {
          unit: unit ? labels.unit(unit) : t('wizard.quantity.units'),
        })}
        hint={t('wizard.quantity.quantityHint')}
        keyboardType="decimal-pad"
      />
      <FormTextField
        control={control}
        name="priceXof"
        label={t('wizard.quantity.price', {
          unit: unit ? labels.unit(unit) : t('wizard.quantity.unitWord'),
        })}
        hint={t('wizard.quantity.priceHint')}
        keyboardType="number-pad"
      />
      <Controller
        control={control}
        name="negotiable"
        render={({ field }) => (
          <ChipGroup label={t('wizard.quantity.negotiable')}>
            <Chip
              label={t('common.yes')}
              selected={field.value}
              onPress={() => field.onChange(true)}
            />
            <Chip
              label={t('common.no')}
              selected={!field.value}
              onPress={() => field.onChange(false)}
            />
          </ChipGroup>
        )}
      />
    </StepLayout>
  );
}
