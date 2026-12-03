import DateTimePicker from '@react-native-community/datetimepicker';
import {
  addDaysIso,
  formatDateLome,
  LISTING_MAX_HORIZON_DAYS,
  listingAvailabilitySchema,
  todayIso,
} from '@agriconnect/shared';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Platform, View } from 'react-native';
import { Banner, Button, Chip, Text } from '@/components/ui';
import { fromIsoDate, toIsoDate, type ListingDraft } from '@/lib/drafts/draft';
import { useFieldError } from '@/lib/problem-message';
import { colors } from '@/theme/tokens';
import { ChipGroup, StepLayout, type StepProps } from './step-layout';

type Value = Pick<ListingDraft, 'availableFrom' | 'availableUntil'>;
type Field = keyof Value;

/** Disponibilité : à partir de quand, et jusqu'à quand (facultatif). Sélecteur de date natif. */
export function AvailabilityStep({ value, onNext }: StepProps<Value>) {
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const today = todayIso();
  const [from, setFrom] = useState(value.availableFrom < today ? today : value.availableFrom);
  const [until, setUntil] = useState(value.availableUntil);
  const [picking, setPicking] = useState<Field | null>(null);
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});

  const pickerValue = picking === 'availableUntil' ? (until ?? from) : from;

  function choose(field: Field, date: Date | undefined) {
    if (Platform.OS !== 'ios') setPicking(null);
    if (!date) return;
    if (field === 'availableFrom') setFrom(toIsoDate(date));
    else setUntil(toIsoDate(date));
  }

  return (
    <StepLayout
      title={t('wizard.availability.title')}
      onNext={() => {
        const result = listingAvailabilitySchema(today).safeParse({
          availableFrom: from,
          availableUntil: until,
        });
        if (result.success) {
          onNext({ availableFrom: from, availableUntil: until });
          return;
        }
        setErrors(
          Object.fromEntries(
            result.error.issues.map((issue) => [String(issue.path[0]), issue.message]),
          ),
        );
      }}
    >
      <View>
        <Text variant="bodyStrong">{t('wizard.availability.from')}</Text>
        <Text>{from === today ? t('wizard.availability.today') : formatDateLome(from)}</Text>
        <Button
          variant="secondary"
          label={t('wizard.availability.change')}
          onPress={() => setPicking('availableFrom')}
        />
        {errors.availableFrom ? (
          <Banner tone="danger" message={fieldError(errors.availableFrom) ?? ''} />
        ) : null}
      </View>
      <ChipGroup label={t('wizard.availability.until')}>
        <Chip
          label={t('wizard.availability.noEnd')}
          selected={until === null}
          onPress={() => setUntil(null)}
        />
        <Chip
          label={until ? formatDateLome(until) : t('wizard.availability.chooseEnd')}
          selected={until !== null}
          onPress={() => {
            if (!until) setUntil(addDaysIso(from, 30));
            setPicking('availableUntil');
          }}
        />
      </ChipGroup>
      <Text color={colors.textMuted}>{t('wizard.availability.noEndHint')}</Text>
      {errors.availableUntil ? (
        <Banner tone="danger" message={fieldError(errors.availableUntil) ?? ''} />
      ) : null}
      {picking ? (
        <>
          <DateTimePicker
            value={fromIsoDate(pickerValue)}
            mode="date"
            display={Platform.OS === 'ios' ? 'inline' : 'default'}
            minimumDate={fromIsoDate(picking === 'availableUntil' ? from : today)}
            maximumDate={fromIsoDate(addDaysIso(today, LISTING_MAX_HORIZON_DAYS))}
            onChange={(event, date) =>
              choose(picking, event.type === 'dismissed' ? undefined : date)
            }
          />
          {Platform.OS === 'ios' ? (
            <Button label={t('common.done')} onPress={() => setPicking(null)} />
          ) : null}
        </>
      ) : null}
    </StepLayout>
  );
}
