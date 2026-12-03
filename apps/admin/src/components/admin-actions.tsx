'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useTranslations } from 'next-intl';
import { useState, useTransition } from 'react';
import { useForm } from 'react-hook-form';
import type { z } from 'zod';
import {
  changeAdminRoleAction,
  changeAdminStatusAction,
  createAdminAction,
  resetAdminMfaAction,
  type CreatedAdmin,
} from '@/app/(app)/admins/actions';
import { ConfirmAction } from '@/components/reason-dialog';
import { Button } from '@/components/ui/button';
import { Alert } from '@/components/ui/card';
import { Dialog } from '@/components/ui/dialog';
import { Field, Input, Label, Select } from '@/components/ui/input';
import { INTERNAL_ROLES, createAdminSchema } from '@/lib/schemas';
import { useActionError, useFieldError } from '@/lib/use-action-error';

export function CreateAdminDialog() {
  const t = useTranslations('Admins');
  const tUsers = useTranslations('Users');
  const tLogin = useTranslations('Login');
  const tRoles = useTranslations('Roles');
  const tCommon = useTranslations('Common');
  const toMessage = useActionError();
  const fieldError = useFieldError();
  const [open, setOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState<CreatedAdmin | null>(null);
  const [pending, startTransition] = useTransition();
  const form = useForm<z.input<typeof createAdminSchema>>({
    resolver: zodResolver(createAdminSchema),
    defaultValues: { phone: '', displayName: '', role: 'SUPPORT' },
  });
  const errors = form.formState.errors;

  const close = (next: boolean) => {
    setOpen(next);
    if (!next) {
      setCreated(null);
      setError(null);
      form.reset();
    }
  };

  return (
    <>
      <Button className="h-11 md:h-9" onClick={() => setOpen(true)}>
        {t('create')}
      </Button>
      <Dialog
        open={open}
        onOpenChange={close}
        title={created ? t('createdTitle') : t('createTitle')}
        description={created ? undefined : t('createDescription')}
      >
        {created ? (
          <div className="flex flex-col gap-3">
            <p className="text-sm">{t('temporaryPassword', { name: created.displayName })}</p>
            <code className="rounded bg-muted px-3 py-2 text-center font-mono text-lg select-all">
              {created.temporaryPassword}
            </code>
            <Alert tone="info">{t('temporaryPasswordNote')}</Alert>
            <div className="flex justify-end gap-2">
              <Link
                href={`/admins/${created.id}`}
                className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
              >
                {tUsers('detailTitle')}
              </Link>
              <Button className="h-11 md:h-9" onClick={() => close(false)}>
                {tCommon('confirm')}
              </Button>
            </div>
          </div>
        ) : (
          <form
            noValidate
            className="flex flex-col gap-4"
            onSubmit={form.handleSubmit((values) =>
              startTransition(async () => {
                setError(null);
                try {
                  const result = await createAdminAction(values);
                  if (result.ok) setCreated(result.data);
                  else setError(toMessage(result));
                } catch {
                  setError(tCommon('offline'));
                }
              }),
            )}
          >
            {error ? <Alert>{error}</Alert> : null}
            <Field
              id="admin-phone"
              label={tLogin('phone')}
              hint={tLogin('phoneHint')}
              error={fieldError(errors.phone?.message)}
            >
              <Input
                id="admin-phone"
                type="tel"
                inputMode="tel"
                aria-invalid={!!errors.phone}
                aria-describedby={errors.phone ? 'admin-phone-error' : 'admin-phone-hint'}
                {...form.register('phone')}
              />
            </Field>
            <Field
              id="admin-name"
              label={t('displayName')}
              error={fieldError(errors.displayName?.message)}
            >
              <Input
                id="admin-name"
                maxLength={100}
                aria-invalid={!!errors.displayName}
                aria-describedby={errors.displayName ? 'admin-name-error' : undefined}
                {...form.register('displayName')}
              />
            </Field>
            <Field id="admin-role" label={t('role')}>
              <Select id="admin-role" {...form.register('role')}>
                {INTERNAL_ROLES.map((role) => (
                  <option key={role} value={role}>
                    {tRoles(role)}
                  </option>
                ))}
              </Select>
            </Field>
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
                {t('create')}
              </Button>
            </div>
          </form>
        )}
      </Dialog>
    </>
  );
}

export function AdminAccountActions({
  adminId,
  name,
  status,
  role,
}: {
  adminId: string;
  name: string;
  status?: string;
  role?: string;
}) {
  const t = useTranslations('Admins');
  const tRoles = useTranslations('Roles');
  const tCommon = useTranslations('Common');
  const toMessage = useActionError();
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();

  return (
    <div className="flex w-full flex-col gap-4">
      {error ? <Alert>{error}</Alert> : null}
      <form
        className="flex flex-wrap items-end gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          const next = new FormData(event.currentTarget).get('role');
          if (typeof next !== 'string') return;
          startTransition(async () => {
            setError(null);
            try {
              const result = await changeAdminRoleAction(adminId, next);
              if (!result.ok) setError(toMessage(result));
            } catch {
              setError(tCommon('offline'));
            }
          });
        }}
      >
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="internal-role">{t('changeRole')}</Label>
          <Select
            id="internal-role"
            name="role"
            defaultValue={role}
            aria-describedby="internal-role-note"
          >
            {INTERNAL_ROLES.map((value) => (
              <option key={value} value={value}>
                {tRoles(value)}
              </option>
            ))}
          </Select>
        </div>
        <Button type="submit" variant="outline" disabled={pending} className="h-11 md:h-9">
          {t('changeRoleSubmit')}
        </Button>
        <p id="internal-role-note" className="w-full text-xs text-muted-foreground">
          {t('changeRoleNote')}
        </p>
      </form>
      <div className="flex flex-wrap gap-2">
        {status === 'ACTIVE' ? (
          <ConfirmAction
            destructive
            label={t('deactivate')}
            title={t('deactivateTitle', { name })}
            description={t('deactivateDescription')}
            action={(reason) => changeAdminStatusAction(adminId, 'deactivation', { reason })}
          />
        ) : status === 'SUSPENDED' ? (
          <ConfirmAction
            label={t('reactivate')}
            title={t('reactivateTitle', { name })}
            description={t('reactivateDescription')}
            action={(reason) => changeAdminStatusAction(adminId, 'reactivation', { reason })}
          />
        ) : null}
        <ConfirmAction
          withReason={false}
          destructive
          label={t('resetMfa')}
          title={t('resetMfaTitle', { name })}
          description={t('resetMfaDescription')}
          action={() => resetAdminMfaAction(adminId)}
        />
      </div>
    </div>
  );
}
