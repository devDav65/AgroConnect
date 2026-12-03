import {
  addDaysIso,
  formatDateLome,
  formatXof,
  OFFER_MAX_DELIVERY_DAYS,
  OFFER_NOTE_MAX_LENGTH,
  offerSchema,
  offerTotalXof,
  todayIso,
  type OfferInput,
  type Problem,
} from '@agriconnect/shared';
import DateTimePicker from '@react-native-community/datetimepicker';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Platform } from 'react-native';
import { FormTextField } from '@/components/form-text-field';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, Card, Chip, Text } from '@/components/ui';
import { fromIsoDate, toIsoDate } from '@/lib/drafts/draft';
import { useFieldError } from '@/lib/problem-message';
import { toOfferFields, type OfferFields } from '@/lib/trade';
import { validateOnly } from '@/lib/validate-only';
import { colors } from '@/theme/tokens';

/**
 * Saisie d'une offre : quantité (unité de l'annonce), prix par unité, date de livraison et note
 * facultatives, avec l'aperçu du total. L'envoi est confié à l'écran (`onSubmit`).
 */
export function OfferForm({
  unitLabel,
  defaults,
  submitLabel,
  sending,
  disabled,
  disabledHint,
  problem,
  onSubmit,
  onCancel,
}: {
  unitLabel: string;
  defaults: OfferInput;
  submitLabel: string;
  sending: boolean;
  disabled: boolean;
  disabledHint?: string;
  problem: Problem | null;
  onSubmit: (offer: OfferFields) => void;
  onCancel?: () => void;
}) {
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const [picking, setPicking] = useState(false);
  const today = todayIso();
  const { control, handleSubmit, formState, setValue } = useForm<OfferInput>({
    resolver: validateOnly(offerSchema(today)),
    defaultValues: defaults,
  });
  const [quantity, price, deliveryDate] = useWatch({
    control,
    name: ['quantity', 'unitPriceXof', 'deliveryDate'],
  });
  const total = previewTotal(quantity, price);

  return (
    <>
      <FormTextField
        control={control}
        name="quantity"
        label={t('trade.offer.quantity', { unit: unitLabel })}
        hint={t('wizard.quantity.quantityHint')}
        keyboardType="decimal-pad"
      />
      <FormTextField
        control={control}
        name="unitPriceXof"
        label={t('trade.offer.price', { unit: unitLabel })}
        keyboardType="number-pad"
      />
      <Card>
        <Text variant="small" color={colors.textMuted}>
          {t('trade.offer.total')}
        </Text>
        <Text variant="heading" accessibilityLiveRegion="polite">
          {total != null ? formatXof(total) : '—'}
        </Text>
      </Card>
      <ChipGroup label={t('trade.offer.deliveryDate')}>
        <Chip
          label={t('trade.offer.noDate')}
          selected={deliveryDate === null}
          onPress={() => setValue('deliveryDate', null)}
        />
        <Chip
          label={deliveryDate ? formatDateLome(deliveryDate) : t('trade.offer.chooseDate')}
          selected={deliveryDate !== null}
          onPress={() => {
            if (!deliveryDate) setValue('deliveryDate', addDaysIso(today, 7));
            setPicking(true);
          }}
        />
      </ChipGroup>
      {formState.errors.deliveryDate ? (
        <Banner tone="danger" message={fieldError(formState.errors.deliveryDate.message) ?? ''} />
      ) : null}
      {picking ? (
        <>
          <DateTimePicker
            value={fromIsoDate(deliveryDate ?? today)}
            mode="date"
            display={Platform.OS === 'ios' ? 'inline' : 'default'}
            minimumDate={fromIsoDate(today)}
            maximumDate={fromIsoDate(addDaysIso(today, OFFER_MAX_DELIVERY_DAYS))}
            onChange={(event, date) => {
              if (Platform.OS !== 'ios') setPicking(false);
              if (event.type !== 'dismissed' && date) setValue('deliveryDate', toIsoDate(date));
            }}
          />
          {Platform.OS === 'ios' ? (
            <Button label={t('common.done')} onPress={() => setPicking(false)} />
          ) : null}
        </>
      ) : null}
      <FormTextField
        control={control}
        name="note"
        label={t('trade.offer.note')}
        hint={t('trade.offer.noteHint')}
        multiline
        maxLength={OFFER_NOTE_MAX_LENGTH}
      />
      <Text variant="small" color={colors.textMuted}>
        {t('trade.offer.commitment')}
      </Text>
      <ProblemBanner problem={problem} />
      <Button
        label={submitLabel}
        loading={sending}
        disabled={disabled}
        accessibilityHint={disabled ? disabledHint : undefined}
        onPress={() => void handleSubmit((input) => onSubmit(toOfferFields(input, today)))()}
      />
      {onCancel ? <Button variant="text" label={t('common.cancel')} onPress={onCancel} /> : null}
    </>
  );
}

/** Total affiché pendant la saisie (« 12,5 » et « 23 000 » acceptés). */
function previewTotal(quantity: string, price: string): number | null {
  const q = quantity.trim().replace(/\s/g, '').replace(',', '.');
  const p = Number(price.replace(/[\s.]/g, ''));
  return q && Number.isSafeInteger(p) && p > 0 ? offerTotalXof(q, p) : null;
}
