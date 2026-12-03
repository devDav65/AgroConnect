import { zodResolver } from '@hookform/resolvers/zod';
import {
  formatDateLome,
  formatQuantity,
  formatXof,
  listingDescriptionSchema,
  priceXofField,
} from '@agriconnect/shared';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import type { z } from 'zod';
import { FormTextField } from '@/components/form-text-field';
import { Banner, Button, Card, Text } from '@/components/ui';
import type { CatalogLabels } from '@/lib/catalog';
import type { DraftStep, ListingDraft } from '@/lib/drafts/draft';
import { colors, spacing } from '@/theme/tokens';

type Input = z.input<typeof listingDescriptionSchema>;

/** Récapitulatif, description facultative, puis mise en file d'envoi. */
export function ReviewStep({
  draft,
  labels,
  onEdit,
  onPublish,
  onKeepDraft,
  publishing,
}: {
  draft: ListingDraft;
  labels: CatalogLabels;
  onEdit: (step: DraftStep) => void;
  onPublish: (description: string) => void;
  onKeepDraft: (description: string) => void;
  publishing: boolean;
}) {
  const { t } = useTranslation();
  const { control, handleSubmit } = useForm<Input, unknown, Input>({
    resolver: zodResolver(listingDescriptionSchema),
    defaultValues: { description: draft.description },
  });
  const unit = labels.unit(draft.unitCode);
  const price = priceXofField.safeParse(draft.priceXof);

  return (
    <View style={styles.step}>
      <Text variant="heading" accessibilityRole="header">
        {t('wizard.review.title')}
      </Text>
      <Section title={t('filters.product')} onEdit={() => onEdit('product')}>
        <Text>{labels.product(draft.productCode)}</Text>
      </Section>
      <Section title={t('wizard.review.quantityPrice')} onEdit={() => onEdit('quantity')}>
        <Text>{`${formatQuantity(draft.quantity.replace(',', '.'))} × ${unit}`}</Text>
        <Text>
          {price.success
            ? t('listing.pricePerUnit', { price: formatXof(price.data), unit })
            : draft.priceXof}
          {' · '}
          {draft.negotiable ? t('listing.negotiable') : t('listing.fixedPrice')}
        </Text>
      </Section>
      <Section title={t('listing.available')} onEdit={() => onEdit('availability')}>
        <Text>
          {draft.availableUntil
            ? t('listing.availableBetween', {
                from: formatDateLome(draft.availableFrom),
                until: formatDateLome(draft.availableUntil),
              })
            : t('listing.availableFrom', { from: formatDateLome(draft.availableFrom) })}
        </Text>
      </Section>
      <Section title={t('listing.place')} onEdit={() => onEdit('place')}>
        <Text>{[draft.locality, labels.region(draft.regionCode)].filter(Boolean).join(', ')}</Text>
        {draft.location ? (
          <Text variant="small" color={colors.textMuted}>
            {t('wizard.place.positionSaved')}
          </Text>
        ) : null}
      </Section>
      <Section title={t('wizard.photos.title')} onEdit={() => onEdit('photos')}>
        <Text>{t('listing.photos', { count: draft.photos.length })}</Text>
      </Section>
      <FormTextField
        control={control}
        name="description"
        label={t('wizard.review.description')}
        hint={t('wizard.review.descriptionHint')}
        multiline
        numberOfLines={4}
      />
      <Banner tone="info" message={t('wizard.review.offlineNote')} />
      <Button
        label={t('wizard.review.publish')}
        loading={publishing}
        onPress={() => void handleSubmit((values) => onPublish(values.description.trim()))()}
      />
      <Button
        variant="text"
        label={t('wizard.review.keepDraft')}
        onPress={() => void handleSubmit((values) => onKeepDraft(values.description.trim()))()}
      />
    </View>
  );
}

function Section({
  title,
  onEdit,
  children,
}: {
  title: string;
  onEdit: () => void;
  children: React.ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <Card>
      <Text variant="small" color={colors.textMuted}>
        {title}
      </Text>
      {children}
      <Button
        variant="text"
        label={t('wizard.review.edit')}
        accessibilityHint={title}
        onPress={onEdit}
      />
    </Card>
  );
}

const styles = StyleSheet.create({
  step: { gap: spacing.lg },
});
