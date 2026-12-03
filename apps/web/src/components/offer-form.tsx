'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import {
  addDaysIso,
  formatXof,
  OFFER_MAX_DELIVERY_DAYS,
  OFFER_NOTE_MAX_LENGTH,
  offerSchema,
  offerTotalXof,
  todayIso,
  type OfferInput,
  type OfferValues,
  type Problem,
} from '@agriconnect/shared';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';

/** Corps d'une offre pour le BFF (champs facultatifs omis). */
export type OfferBody = {
  quantity: string;
  unitPriceXof: number;
  deliveryDate?: string;
  note?: string;
};

/**
 * Saisie d'une offre : quantité (unité de l'annonce), prix par unité, date de livraison et
 * précision facultatives, avec l'aperçu du total. `onSubmit` renvoie le problème éventuel.
 */
export function OfferForm({
  unitLabel,
  defaults,
  submitLabel,
  onSubmit,
  onCancel,
}: {
  unitLabel: string;
  defaults: OfferInput;
  submitLabel: string;
  onSubmit: (offer: OfferBody) => Promise<Problem | null>;
  onCancel?: () => void;
}) {
  const t = useTranslations('Trade');
  const tc = useTranslations('Common');
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const today = todayIso();
  const { register, handleSubmit, formState, control } = useForm<OfferInput, unknown, OfferValues>({
    resolver: zodResolver(offerSchema(today)),
    defaultValues: defaults,
  });
  const [quantity, price] = useWatch({ control, name: ['quantity', 'unitPriceXof'] });
  const total = previewTotal(quantity, price);

  const submit = handleSubmit(async (values) => {
    setProblem(null);
    setProblem(
      await onSubmit({
        quantity: values.quantity,
        unitPriceXof: values.unitPriceXof,
        ...(values.deliveryDate ? { deliveryDate: values.deliveryDate } : {}),
        ...(values.note ? { note: values.note } : {}),
      }),
    );
  });

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void submit(event)}>
      <div className="grid gap-5 sm:grid-cols-2">
        <FormField
          id="quantity"
          label={t('offer.quantity', { unit: unitLabel })}
          hint={t('offer.quantityHint')}
          error={fieldError(formState.errors.quantity?.message)}
        >
          {(aria) => <Input {...aria} {...register('quantity')} inputMode="decimal" />}
        </FormField>
        <FormField
          id="unitPriceXof"
          label={t('offer.price', { unit: unitLabel })}
          error={fieldError(formState.errors.unitPriceXof?.message)}
        >
          {(aria) => <Input {...aria} {...register('unitPriceXof')} inputMode="numeric" />}
        </FormField>
        <FormField
          id="deliveryDate"
          label={t('offer.deliveryDate')}
          hint={t('offer.deliveryDateHint')}
          error={fieldError(formState.errors.deliveryDate?.message)}
        >
          {(aria) => (
            <Input
              {...aria}
              {...register('deliveryDate', { setValueAs: (v: string) => (v === '' ? null : v) })}
              type="date"
              min={today}
              max={addDaysIso(today, OFFER_MAX_DELIVERY_DAYS)}
            />
          )}
        </FormField>
        <div className="flex flex-col gap-1.5" aria-live="polite">
          <span className="text-sm text-muted-foreground">{t('offer.total')}</span>
          <span className="text-2xl font-bold">{total != null ? formatXof(total) : '—'}</span>
        </div>
      </div>
      <FormField
        id="note"
        label={t('offer.note')}
        hint={t('offer.noteHint')}
        error={fieldError(formState.errors.note?.message)}
      >
        {(aria) => (
          <textarea
            {...aria}
            {...register('note')}
            rows={3}
            maxLength={OFFER_NOTE_MAX_LENGTH}
            className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
          />
        )}
      </FormField>
      <p className="text-sm text-muted-foreground">{t('offer.commitment')}</p>
      <ProblemAlert problem={problem} />
      <div className="flex flex-wrap gap-3">
        <Button
          type="submit"
          disabled={formState.isSubmitting || offline}
          aria-busy={formState.isSubmitting}
        >
          {submitLabel}
        </Button>
        {onCancel ? (
          <Button type="button" variant="ghost" onClick={onCancel}>
            {tc('cancel')}
          </Button>
        ) : null}
      </div>
    </form>
  );
}

/** Total affiché pendant la saisie (« 12,5 » et « 23 000 » acceptés). */
function previewTotal(quantity: string, price: string): number | null {
  const q = quantity.trim().replace(/\s/g, '').replace(',', '.');
  const p = Number(price.replace(/[\s.]/g, ''));
  return q && Number.isSafeInteger(p) && p > 0 ? offerTotalXof(q, p) : null;
}
