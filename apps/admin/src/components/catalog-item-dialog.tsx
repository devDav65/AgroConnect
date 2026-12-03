'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { useTranslations } from 'next-intl';
import { useState, useTransition } from 'react';
import { useForm } from 'react-hook-form';
import { createCatalogItemAction, updateCatalogItemAction } from '@/app/(app)/catalog/actions';
import { Button } from '@/components/ui/button';
import { Alert } from '@/components/ui/card';
import { Dialog } from '@/components/ui/dialog';
import { Field, Input, Select } from '@/components/ui/input';
import {
  catalogFormSchema,
  type CatalogFormInput,
  type CatalogFormOutput,
  type CatalogKind,
} from '@/lib/schemas';
import { useActionError, useFieldError } from '@/lib/use-action-error';

export type CategoryOption = { id: string; name: string; active: boolean };

/** Élément existant à modifier ; absent = création. */
export type CatalogItem = {
  key: string;
  code: string;
  version: number;
  values: CatalogFormInput;
};

const EMPTY: CatalogFormInput = {
  code: '',
  nameFr: '',
  nameEe: '',
  nameKbp: '',
  sortOrder: '0',
  categoryId: '',
  kgFactor: '',
};

/** Création ou modification d'une catégorie, d'un produit ou d'une unité. */
export function CatalogItemDialog({
  kind,
  item,
  categories = [],
  defaultCategoryId = '',
}: {
  kind: CatalogKind;
  item?: CatalogItem;
  categories?: CategoryOption[];
  defaultCategoryId?: string;
}) {
  const t = useTranslations('Catalog');
  const tCommon = useTranslations('Common');
  const toMessage = useActionError();
  const fieldError = useFieldError();
  const mode = item ? 'update' : 'create';
  const [open, setOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  const defaults = item?.values ?? { ...EMPTY, categoryId: defaultCategoryId };
  const form = useForm<CatalogFormInput, unknown, CatalogFormOutput>({
    resolver: zodResolver(catalogFormSchema(kind, mode)),
    defaultValues: defaults,
  });
  const errors = form.formState.errors;
  const id = (field: string) => `${kind}-${item?.key ?? 'new'}-${field}`;
  const describedBy = (field: keyof CatalogFormInput, hint = false) =>
    errors[field] ? `${id(field)}-error` : hint ? `${id(field)}-hint` : undefined;

  const close = (next: boolean) => {
    setOpen(next);
    if (!next) {
      setError(null);
      form.reset(defaults);
    }
  };

  // Valeurs saisies (chaînes) : l'action serveur les valide de nouveau avec le même schéma.
  const submit = form.handleSubmit(() =>
    startTransition(async () => {
      const values = form.getValues();
      setError(null);
      try {
        const result = item
          ? await updateCatalogItemAction(kind, item.key, item.version, values)
          : await createCatalogItemAction(kind, values);
        if (result.ok) close(false);
        else setError(toMessage(result));
      } catch {
        setError(tCommon('offline'));
      }
    }),
  );

  return (
    <>
      <Button
        variant={item ? 'outline' : 'default'}
        className="h-11 md:h-9"
        onClick={() => setOpen(true)}
        aria-label={item ? t('editLabel', { code: item.code }) : undefined}
      >
        {item ? t('edit') : t(`create_${kind}`)}
      </Button>
      <Dialog
        open={open}
        onOpenChange={close}
        title={item ? t(`editTitle_${kind}`, { code: item.code }) : t(`createTitle_${kind}`)}
        description={item ? t('editDescription') : t('createDescription')}
      >
        <form noValidate onSubmit={submit} className="flex flex-col gap-4">
          {error ? <Alert>{error}</Alert> : null}
          {item ? null : (
            <Field
              id={id('code')}
              label={t('code')}
              hint={t('codeHint')}
              error={fieldError(errors.code?.message)}
            >
              <Input
                id={id('code')}
                autoCapitalize="characters"
                spellCheck={false}
                className="font-mono"
                maxLength={kind === 'unit' ? 32 : 48}
                aria-invalid={!!errors.code}
                aria-describedby={describedBy('code', true)}
                {...form.register('code')}
              />
            </Field>
          )}
          {kind === 'product' ? (
            <Field
              id={id('categoryId')}
              label={t('category')}
              error={fieldError(errors.categoryId?.message)}
            >
              <Select
                id={id('categoryId')}
                aria-invalid={!!errors.categoryId}
                aria-describedby={describedBy('categoryId')}
                {...form.register('categoryId')}
              >
                <option value="">{t('chooseCategory')}</option>
                {categories.map((category) => (
                  <option key={category.id} value={category.id}>
                    {category.active ? category.name : t('inactiveOption', { name: category.name })}
                  </option>
                ))}
              </Select>
            </Field>
          ) : null}
          <Field id={id('nameFr')} label={t('nameFr')} error={fieldError(errors.nameFr?.message)}>
            <Input
              id={id('nameFr')}
              maxLength={80}
              aria-invalid={!!errors.nameFr}
              aria-describedby={describedBy('nameFr')}
              {...form.register('nameFr')}
            />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field
              id={id('nameEe')}
              label={t('nameEe')}
              hint={t('translationHint')}
              error={fieldError(errors.nameEe?.message)}
            >
              <Input
                id={id('nameEe')}
                lang="ee"
                maxLength={80}
                aria-invalid={!!errors.nameEe}
                aria-describedby={describedBy('nameEe', true)}
                {...form.register('nameEe')}
              />
            </Field>
            <Field
              id={id('nameKbp')}
              label={t('nameKbp')}
              hint={t('translationHint')}
              error={fieldError(errors.nameKbp?.message)}
            >
              <Input
                id={id('nameKbp')}
                lang="kbp"
                maxLength={80}
                aria-invalid={!!errors.nameKbp}
                aria-describedby={describedBy('nameKbp', true)}
                {...form.register('nameKbp')}
              />
            </Field>
          </div>
          <Field
            id={id('sortOrder')}
            label={t('sortOrder')}
            hint={t('sortOrderHint')}
            error={fieldError(errors.sortOrder?.message)}
          >
            <Input
              id={id('sortOrder')}
              inputMode="numeric"
              maxLength={4}
              aria-invalid={!!errors.sortOrder}
              aria-describedby={describedBy('sortOrder', true)}
              {...form.register('sortOrder')}
            />
          </Field>
          {kind === 'unit' ? (
            item ? (
              <p className="text-sm text-muted-foreground">
                {t('kgFactorLocked', {
                  factor: item.values.kgFactor ? item.values.kgFactor : t('noConversion'),
                })}
              </p>
            ) : (
              <Field
                id={id('kgFactor')}
                label={t('kgFactor')}
                hint={t('kgFactorHint')}
                error={fieldError(errors.kgFactor?.message)}
              >
                <Input
                  id={id('kgFactor')}
                  inputMode="decimal"
                  aria-invalid={!!errors.kgFactor}
                  aria-describedby={describedBy('kgFactor', true)}
                  {...form.register('kgFactor')}
                />
              </Field>
            )
          ) : null}
          <div className="flex justify-end gap-2">
            <Button
              type="button"
              variant="ghost"
              className="h-11 md:h-9"
              onClick={() => close(false)}
            >
              {tCommon('cancel')}
            </Button>
            <Button type="submit" disabled={pending} className="h-11 md:h-9">
              {tCommon('save')}
            </Button>
          </div>
        </form>
      </Dialog>
    </>
  );
}
