import {
  addDaysIso,
  formatDateLome,
  openNeedSchema,
  PURCHASE_REQUEST_MAX_HORIZON_DAYS,
  purchaseRequestSchema,
  todayIso,
  type OpenNeedInput,
  type Problem,
} from '@agriconnect/shared';
import DateTimePicker from '@react-native-community/datetimepicker';
import { useQueryClient } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Controller, useForm, useWatch, type Resolver } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Platform } from 'react-native';
import { api, call } from '@/api/client';
import { FormTextField } from '@/components/form-text-field';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import {
  Banner,
  Button,
  Card,
  Chip,
  ErrorState,
  LoadingState,
  Screen,
  Text,
} from '@/components/ui';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { useListing } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { useFieldError } from '@/lib/problem-message';
import { purchaseRequestsKey } from '@/lib/purchase-requests';
import { fromIsoDate, toIsoDate } from '@/lib/drafts/draft';
import { validateOnly } from '@/lib/validate-only';
import { colors } from '@/theme/tokens';

/**
 * Demande d'achat : ciblée (depuis la fiche d'une annonce, `listingId`) ou besoin ouvert (produit
 * et région choisis). En ligne seulement : rien n'est confirmé avant la réponse du serveur. Même
 * identifiant et même `Idempotency-Key` pour tous les essais de cet écran.
 */
export default function NewPurchaseRequestScreen() {
  const { listingId } = useLocalSearchParams<{ listingId?: string }>();
  const { t } = useTranslation();
  const listing = useListing(listingId ?? '');
  if (listingId && listing.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (listingId && !listing.data) {
    return (
      <Screen>
        <ErrorState
          title={t('listing.loadError')}
          action={{ label: t('common.retry'), onPress: () => void listing.refetch() }}
        />
      </Screen>
    );
  }
  return (
    <RequestForm
      listingId={listingId ?? null}
      defaults={{
        categoryCode: listing.data?.categoryCode ?? '',
        productCode: listing.data?.productCode ?? '',
        unitCode: listing.data?.unitCode ?? '',
        regionCode: '',
      }}
    />
  );
}

function RequestForm({
  listingId,
  defaults,
}: {
  listingId: string | null;
  defaults: Pick<OpenNeedInput, 'categoryCode' | 'productCode' | 'unitCode' | 'regionCode'>;
}) {
  const { t } = useTranslation();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const [ids] = useState(() => ({ id: randomUUID(), key: randomUUID() }));
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [picking, setPicking] = useState(false);
  const today = todayIso();
  const schema = listingId ? purchaseRequestSchema(today) : openNeedSchema(today);

  const { control, handleSubmit, formState, setValue } = useForm<OpenNeedInput>({
    // Le schéma ciblé ne lit pas produit et région (ceux de l'annonce font foi côté serveur) :
    // ses entrées sont un sous-ensemble de celles du formulaire.
    resolver: validateOnly(schema) as unknown as Resolver<OpenNeedInput>,
    defaultValues: {
      ...defaults,
      quantity: '',
      proposedPriceXof: '',
      neededBy: null,
      message: '',
    },
  });
  const category = useWatch({ control, name: 'categoryCode' });
  const unit = useWatch({ control, name: 'unitCode' });
  const neededBy = useWatch({ control, name: 'neededBy' });
  const products = catalog.data?.categories?.find((c) => c.code === category)?.products ?? [];

  async function send(input: OpenNeedInput) {
    // Champs communs convertis (« 23 000 » → 23000) ; produit et région déjà validés.
    const values = purchaseRequestSchema(today).parse(input);
    setSending(true);
    setProblem(null);
    const result = await call(() =>
      api.POST('/api/v1/purchase-requests', {
        params: { header: { 'Idempotency-Key': ids.key } },
        body: {
          id: ids.id,
          request: {
            ...(listingId
              ? { listingId }
              : { productCode: input.productCode, regionCode: input.regionCode }),
            quantity: values.quantity,
            unitCode: values.unitCode,
            ...(values.proposedPriceXof != null
              ? { proposedPriceXof: values.proposedPriceXof }
              : {}),
            ...(values.neededBy ? { neededBy: values.neededBy } : {}),
            ...(values.message ? { message: values.message } : {}),
          },
        },
      }),
    );
    setSending(false);
    // Déjà créée par un essai précédent dont la réponse s'est perdue : on l'affiche.
    if (!result.ok && result.problem.code !== 'PURCHASE_REQUEST_ALREADY_EXISTS') {
      setProblem(result.problem);
      return;
    }
    await queryClient.invalidateQueries({ queryKey: purchaseRequestsKey });
    router.replace({ pathname: '/purchase-requests/[id]', params: { id: ids.id, sent: '1' } });
  }

  const unitLabel = unit ? labels.unit(unit) : t('wizard.quantity.unitWord');
  return (
    <Screen>
      <Stack.Screen
        options={{
          title: listingId ? t('purchaseRequest.newTitle') : t('purchaseRequest.newNeedTitle'),
        }}
      />
      {offline ? <Banner tone="offline" message={t('purchaseRequest.offline')} /> : null}
      <Text color={colors.textMuted}>
        {listingId ? t('purchaseRequest.newHint') : t('purchaseRequest.newNeedHint')}
      </Text>
      {listingId ? (
        <Card>
          <Text variant="bodyStrong">{labels.product(defaults.productCode)}</Text>
        </Card>
      ) : (
        <>
          <Controller
            control={control}
            name="categoryCode"
            render={({ field }) => (
              <ChipGroup label={t('filters.category')}>
                {(catalog.data?.categories ?? []).map((c) => (
                  <Chip
                    key={c.code}
                    label={labels.category(c.code)}
                    selected={field.value === c.code}
                    onPress={() => {
                      field.onChange(c.code ?? '');
                      setValue('productCode', '');
                    }}
                  />
                ))}
              </ChipGroup>
            )}
          />
          {products.length > 0 ? (
            <Controller
              control={control}
              name="productCode"
              render={({ field }) => (
                <ChipGroup label={t('filters.product')}>
                  {products.map((p) => (
                    <Chip
                      key={p.code}
                      label={labels.product(p.code)}
                      selected={field.value === p.code}
                      onPress={() => field.onChange(p.code ?? '')}
                    />
                  ))}
                </ChipGroup>
              )}
            />
          ) : null}
          {formState.errors.productCode ? (
            <Banner tone="danger" message={t('wizard.product.missing')} />
          ) : null}
          <Controller
            control={control}
            name="regionCode"
            render={({ field }) => (
              <ChipGroup label={t('purchaseRequest.deliveryRegion')}>
                {(catalog.data?.regions ?? []).map((r) => (
                  <Chip
                    key={r.code}
                    label={labels.region(r.code)}
                    selected={field.value === r.code}
                    onPress={() => field.onChange(r.code ?? '')}
                  />
                ))}
              </ChipGroup>
            )}
          />
          {formState.errors.regionCode ? (
            <Banner tone="danger" message={t('purchaseRequest.regionMissing')} />
          ) : null}
        </>
      )}
      <Controller
        control={control}
        name="unitCode"
        render={({ field }) => (
          <ChipGroup label={t('wizard.quantity.unit')}>
            {(catalog.data?.units ?? []).map((u) => (
              <Chip
                key={u.code}
                label={labels.unit(u.code)}
                selected={field.value === u.code}
                onPress={() => field.onChange(u.code)}
              />
            ))}
          </ChipGroup>
        )}
      />
      {formState.errors.unitCode ? (
        <Banner tone="danger" message={t('wizard.quantity.unitMissing')} />
      ) : null}
      <FormTextField
        control={control}
        name="quantity"
        label={t('purchaseRequest.quantity', {
          unit: unit ? labels.unit(unit) : t('wizard.quantity.units'),
        })}
        hint={t('wizard.quantity.quantityHint')}
        keyboardType="decimal-pad"
      />
      <FormTextField
        control={control}
        name="proposedPriceXof"
        label={t('purchaseRequest.priceLabel', { unit: unitLabel })}
        hint={t('purchaseRequest.priceHint')}
        keyboardType="number-pad"
      />
      <ChipGroup label={t('purchaseRequest.neededByLabel')}>
        <Chip
          label={t('purchaseRequest.noDate')}
          selected={neededBy === null}
          onPress={() => setValue('neededBy', null)}
        />
        <Chip
          label={neededBy ? formatDateLome(neededBy) : t('purchaseRequest.chooseDate')}
          selected={neededBy !== null}
          onPress={() => {
            if (!neededBy) setValue('neededBy', addDaysIso(today, 14));
            setPicking(true);
          }}
        />
      </ChipGroup>
      <Text variant="small" color={colors.textMuted}>
        {t('purchaseRequest.neededByHint')}
      </Text>
      {formState.errors.neededBy ? (
        <Banner tone="danger" message={fieldError(formState.errors.neededBy.message) ?? ''} />
      ) : null}
      {picking ? (
        <>
          <DateTimePicker
            value={fromIsoDate(neededBy ?? today)}
            mode="date"
            display={Platform.OS === 'ios' ? 'inline' : 'default'}
            minimumDate={fromIsoDate(today)}
            maximumDate={fromIsoDate(addDaysIso(today, PURCHASE_REQUEST_MAX_HORIZON_DAYS))}
            onChange={(event, date) => {
              if (Platform.OS !== 'ios') setPicking(false);
              if (event.type !== 'dismissed' && date) setValue('neededBy', toIsoDate(date));
            }}
          />
          {Platform.OS === 'ios' ? (
            <Button label={t('common.done')} onPress={() => setPicking(false)} />
          ) : null}
        </>
      ) : null}
      <FormTextField
        control={control}
        name="message"
        label={t('purchaseRequest.messageLabel')}
        hint={t('purchaseRequest.messageHint')}
        multiline
        maxLength={500}
      />
      <ProblemBanner problem={problem} />
      <Button
        label={listingId ? t('purchaseRequest.send') : t('purchaseRequest.publish')}
        loading={sending}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
        onPress={() => void handleSubmit(send)()}
      />
    </Screen>
  );
}
