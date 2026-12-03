'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import {
  addDaysIso,
  openNeedSchema,
  PURCHASE_REQUEST_MAX_HORIZON_DAYS,
  PURCHASE_REQUEST_MESSAGE_MAX_LENGTH,
  purchaseRequestSchema,
  todayIso,
  type OpenNeedInput,
  type OpenNeedValues,
  type Problem,
} from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm, useWatch, type Resolver } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

type Option = { code: string; label: string };

const selectClass =
  'h-12 w-full rounded-lg border-[1.5px] border-input bg-card px-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive';

/**
 * Formulaire d'une demande. Même identifiant et même `Idempotency-Key` pour tous les envois de
 * cette page : un double clic ou un nouvel essai après une coupure ne crée pas de doublon.
 */
export function RequestForm({
  listingId,
  defaultUnit,
  categories,
  units,
  regions,
}: {
  listingId: string | null;
  defaultUnit: string;
  categories: (Option & { products: Option[] })[];
  units: Option[];
  regions: Option[];
}) {
  const t = useTranslations('Requests');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [ids] = useState(() => ({ id: crypto.randomUUID(), key: crypto.randomUUID() }));
  const [problem, setProblem] = useState<Problem | null>(null);
  const today = todayIso();
  const schema = listingId ? purchaseRequestSchema(today) : openNeedSchema(today);
  const { register, handleSubmit, formState, control } = useForm<
    OpenNeedInput,
    unknown,
    OpenNeedValues
  >({
    // Demande ciblée : produit et région viennent de l'annonce (non saisis, non validés ici).
    resolver: zodResolver(schema) as unknown as Resolver<OpenNeedInput, unknown, OpenNeedValues>,
    defaultValues: {
      categoryCode: '',
      productCode: '',
      regionCode: '',
      quantity: '',
      unitCode: defaultUnit,
      proposedPriceXof: '',
      neededBy: null,
      message: '',
    },
  });
  const category = useWatch({ control, name: 'categoryCode' });
  const products = categories.find((c) => c.code === category)?.products ?? [];

  const onSubmit = handleSubmit(async (values) => {
    setProblem(null);
    const result = await callBff<{ id: string }>('/api/me/purchase-requests', 'POST', {
      id: ids.id,
      idempotencyKey: ids.key,
      request: {
        ...(listingId
          ? { listingId }
          : { productCode: values.productCode, regionCode: values.regionCode }),
        quantity: values.quantity,
        unitCode: values.unitCode,
        ...(values.proposedPriceXof != null ? { proposedPriceXof: values.proposedPriceXof } : {}),
        ...(values.neededBy ? { neededBy: values.neededBy } : {}),
        ...(values.message ? { message: values.message } : {}),
      },
    });
    // Déjà créée par un envoi précédent dont la réponse s'est perdue : on l'affiche.
    if (!result.ok && result.problem.code !== 'PURCHASE_REQUEST_ALREADY_EXISTS') {
      setProblem(result.problem);
      return;
    }
    router.push(`/account/requests/${ids.id}?sent=1`);
  });

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      {listingId ? null : (
        <>
          <FormField
            id="categoryCode"
            label={t('category')}
            error={fieldError(formState.errors.categoryCode?.message)}
          >
            {(aria) => (
              <select {...aria} {...register('categoryCode')} className={selectClass}>
                <option value="">{t('choose')}</option>
                {categories.map((c) => (
                  <option key={c.code} value={c.code}>
                    {c.label}
                  </option>
                ))}
              </select>
            )}
          </FormField>
          <FormField
            id="productCode"
            label={t('product')}
            error={fieldError(formState.errors.productCode?.message)}
          >
            {(aria) => (
              <select
                {...aria}
                {...register('productCode')}
                className={selectClass}
                disabled={products.length === 0}
              >
                <option value="">{t('choose')}</option>
                {products.map((p) => (
                  <option key={p.code} value={p.code}>
                    {p.label}
                  </option>
                ))}
              </select>
            )}
          </FormField>
          <FormField
            id="regionCode"
            label={t('deliveryRegion')}
            error={fieldError(formState.errors.regionCode?.message)}
          >
            {(aria) => (
              <select {...aria} {...register('regionCode')} className={selectClass}>
                <option value="">{t('choose')}</option>
                {regions.map((r) => (
                  <option key={r.code} value={r.code}>
                    {r.label}
                  </option>
                ))}
              </select>
            )}
          </FormField>
        </>
      )}
      <div className="grid gap-5 sm:grid-cols-2">
        <FormField
          id="unitCode"
          label={t('unit')}
          error={fieldError(formState.errors.unitCode?.message)}
        >
          {(aria) => (
            <select {...aria} {...register('unitCode')} className={selectClass}>
              <option value="">{t('choose')}</option>
              {units.map((u) => (
                <option key={u.code} value={u.code}>
                  {u.label}
                </option>
              ))}
            </select>
          )}
        </FormField>
        <FormField
          id="quantity"
          label={t('quantity')}
          hint={t('quantityHint')}
          error={fieldError(formState.errors.quantity?.message)}
        >
          {(aria) => <Input {...aria} {...register('quantity')} inputMode="decimal" />}
        </FormField>
        <FormField
          id="proposedPriceXof"
          label={t('priceLabel')}
          hint={t('priceHint')}
          error={fieldError(formState.errors.proposedPriceXof?.message)}
        >
          {(aria) => <Input {...aria} {...register('proposedPriceXof')} inputMode="numeric" />}
        </FormField>
        <FormField
          id="neededBy"
          label={t('neededByLabel')}
          hint={t('neededByHint')}
          error={fieldError(formState.errors.neededBy?.message)}
        >
          {(aria) => (
            <Input
              {...aria}
              {...register('neededBy', { setValueAs: (v: string) => (v === '' ? null : v) })}
              type="date"
              min={today}
              max={addDaysIso(today, PURCHASE_REQUEST_MAX_HORIZON_DAYS)}
            />
          )}
        </FormField>
      </div>
      <FormField
        id="message"
        label={t('messageLabel')}
        hint={t('messageHint')}
        error={fieldError(formState.errors.message?.message)}
      >
        {(aria) => (
          <textarea
            {...aria}
            {...register('message')}
            rows={4}
            maxLength={PURCHASE_REQUEST_MESSAGE_MAX_LENGTH}
            className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
          />
        )}
      </FormField>
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={formState.isSubmitting || offline}
        aria-busy={formState.isSubmitting}
      >
        {listingId ? t('send') : t('publish')}
      </Button>
    </form>
  );
}
