'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState, useTransition } from 'react';
import { useForm } from 'react-hook-form';
import type { z } from 'zod';
import { Button } from '@/components/ui/button';
import { Alert } from '@/components/ui/card';
import { Field, Input } from '@/components/ui/input';
import { loginSchema, mfaCodeSchema, newPasswordSchema, type ActionResult } from '@/lib/schemas';
import { useActionError, useFieldError } from '@/lib/use-action-error';
import {
  confirmEnrollmentAction,
  loginAction,
  replacePasswordAction,
  startEnrollmentAction,
  verifyMfaAction,
  type Enrollment,
} from './actions';

/** Appelle une action serveur ; une coupure réseau devient un message, pas une page blanche. */
function useServerAction() {
  const [pending, startTransition] = useTransition();
  const [error, setError] = useState<string | null>(null);
  const toMessage = useActionError();
  const tCommon = useTranslations('Common');
  const run = <T,>(
    action: () => Promise<ActionResult<T> | undefined>,
    onSuccess?: (result: ActionResult<T>) => void,
  ) =>
    startTransition(async () => {
      setError(null);
      try {
        const result = await action();
        if (result && !result.ok) setError(toMessage(result));
        else if (result) onSuccess?.(result);
      } catch (cause) {
        // redirect() d'une action serveur est géré par Next.js ; le reste est une panne réseau.
        if (cause instanceof Error && cause.message === 'NEXT_REDIRECT') throw cause;
        setError(tCommon('offline'));
      }
    });
  return { pending, error, run };
}

function RestartLink() {
  const t = useTranslations('Login');
  return (
    <Link href="/login" className="text-sm underline underline-offset-4">
      {t('restart')}
    </Link>
  );
}

export function LoginForm() {
  const t = useTranslations('Login');
  const fieldError = useFieldError();
  const next = useSearchParams().get('next') ?? '/';
  const { pending, error, run } = useServerAction();
  const form = useForm<z.input<typeof loginSchema>>({ resolver: zodResolver(loginSchema) });
  const errors = form.formState.errors;

  return (
    <form
      noValidate
      className="mt-6 flex flex-col gap-4"
      onSubmit={form.handleSubmit((values) => run(() => loginAction({ ...values, next })))}
    >
      <h1 className="text-2xl font-semibold tracking-tight">{t('title')}</h1>
      {error ? <Alert>{error}</Alert> : null}
      <Field
        id="phone"
        label={t('phone')}
        hint={t('phoneHint')}
        error={fieldError(errors.phone?.message)}
      >
        <Input
          id="phone"
          type="tel"
          inputMode="tel"
          autoComplete="username"
          aria-invalid={!!errors.phone}
          aria-describedby={errors.phone ? 'phone-error' : 'phone-hint'}
          {...form.register('phone')}
        />
      </Field>
      <Field id="password" label={t('password')} error={fieldError(errors.password?.message)}>
        <Input
          id="password"
          type="password"
          autoComplete="current-password"
          aria-invalid={!!errors.password}
          aria-describedby={errors.password ? 'password-error' : undefined}
          {...form.register('password')}
        />
      </Field>
      <Button type="submit" size="lg" disabled={pending} className="h-11">
        {pending ? t('submitting') : t('submit')}
      </Button>
    </form>
  );
}

export function PasswordForm() {
  const t = useTranslations('Login');
  const fieldError = useFieldError();
  const next = useSearchParams().get('next') ?? '/';
  const { pending, error, run } = useServerAction();
  const form = useForm<z.input<typeof newPasswordSchema>>({
    resolver: zodResolver(newPasswordSchema),
  });
  const errors = form.formState.errors;

  return (
    <form
      noValidate
      className="mt-6 flex flex-col gap-4"
      onSubmit={form.handleSubmit((values) =>
        run(() => replacePasswordAction({ ...values, next })),
      )}
    >
      <h1 className="text-2xl font-semibold tracking-tight">{t('passwordTitle')}</h1>
      <p className="text-sm text-muted-foreground">{t('passwordIntro')}</p>
      {error ? <Alert>{error}</Alert> : null}
      <Field
        id="newPassword"
        label={t('newPassword')}
        hint={t('newPasswordHint')}
        error={fieldError(errors.newPassword?.message)}
      >
        <Input
          id="newPassword"
          type="password"
          autoComplete="new-password"
          aria-invalid={!!errors.newPassword}
          aria-describedby={errors.newPassword ? 'newPassword-error' : 'newPassword-hint'}
          {...form.register('newPassword')}
        />
      </Field>
      <Field
        id="confirmation"
        label={t('confirmation')}
        error={fieldError(errors.confirmation?.message)}
      >
        <Input
          id="confirmation"
          type="password"
          autoComplete="new-password"
          aria-invalid={!!errors.confirmation}
          aria-describedby={errors.confirmation ? 'confirmation-error' : undefined}
          {...form.register('confirmation')}
        />
      </Field>
      <Button type="submit" size="lg" disabled={pending} className="h-11">
        {pending ? t('submitting') : t('submit')}
      </Button>
      <RestartLink />
    </form>
  );
}

function CodeField({
  label,
  error,
  register,
}: {
  label: string;
  error?: string;
  register: object;
}) {
  return (
    <Field id="code" label={label} error={error}>
      <Input
        id="code"
        autoComplete="one-time-code"
        inputMode="text"
        autoCapitalize="characters"
        aria-invalid={!!error}
        aria-describedby={error ? 'code-error' : undefined}
        className="font-mono tracking-widest"
        {...register}
      />
    </Field>
  );
}

export function EnrollForm() {
  const t = useTranslations('Login');
  const fieldError = useFieldError();
  const next = useSearchParams().get('next') ?? '/';
  const { pending, error, run } = useServerAction();
  const [enrollment, setEnrollment] = useState<Enrollment | null>(null);
  const [backupCodes, setBackupCodes] = useState<string[] | null>(null);
  const [copied, setCopied] = useState(false);
  const form = useForm<z.input<typeof mfaCodeSchema>>({ resolver: zodResolver(mfaCodeSchema) });

  if (backupCodes) {
    return (
      <div className="mt-6 flex flex-col gap-4">
        <h1 className="text-2xl font-semibold tracking-tight">{t('backupTitle')}</h1>
        <p className="text-sm text-muted-foreground">{t('backupIntro')}</p>
        <ul
          className="grid grid-cols-2 gap-2 rounded-lg bg-muted p-4 font-mono text-sm"
          aria-label={t('backupTitle')}
        >
          {backupCodes.map((code) => (
            <li key={code}>{code}</li>
          ))}
        </ul>
        <Button
          variant="outline"
          className="h-11"
          onClick={() =>
            navigator.clipboard?.writeText(backupCodes.join('\n')).then(
              () => setCopied(true),
              () => setCopied(false),
            )
          }
        >
          {t('backupCopy')}
        </Button>
        <p role="status" className="text-sm text-muted-foreground">
          {copied ? t('backupCopied') : ''}
        </p>
        <Link
          href={next.startsWith('/') && !next.startsWith('//') ? next : '/'}
          className="inline-flex h-11 items-center justify-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground"
        >
          {t('backupDone')}
        </Link>
      </div>
    );
  }

  return (
    <div className="mt-6 flex flex-col gap-4">
      <h1 className="text-2xl font-semibold tracking-tight">{t('enrollTitle')}</h1>
      <p className="text-sm text-muted-foreground">{t('enrollIntro')}</p>
      {error ? <Alert>{error}</Alert> : null}
      {enrollment ? (
        <form
          noValidate
          className="flex flex-col gap-4"
          onSubmit={form.handleSubmit((values) =>
            run(
              () => confirmEnrollmentAction(values),
              (result) => {
                if (result.ok) setBackupCodes(result.data);
              },
            ),
          )}
        >
          <p className="text-sm">{t('enrollScan')}</p>
          {/* eslint-disable-next-line @next/next/no-img-element -- SVG généré côté serveur, en data URI */}
          <img
            src={enrollment.qrCode}
            alt={t('qrAlt')}
            width={208}
            height={208}
            className="mx-auto bg-white p-2"
          />
          <p className="text-sm text-muted-foreground">{t('manualSecret')}</p>
          <code className="rounded bg-muted px-2 py-1 text-center font-mono text-sm break-all">
            {enrollment.secret}
          </code>
          <CodeField
            label={t('code')}
            error={fieldError(form.formState.errors.code?.message)}
            register={form.register('code')}
          />
          <Button type="submit" size="lg" disabled={pending} className="h-11">
            {pending ? t('submitting') : t('verify')}
          </Button>
        </form>
      ) : (
        <Button
          size="lg"
          className="h-11"
          disabled={pending}
          onClick={() =>
            run(startEnrollmentAction, (result) => {
              if (result.ok) setEnrollment(result.data);
            })
          }
        >
          {pending ? t('submitting') : t('enrollStart')}
        </Button>
      )}
      <RestartLink />
    </div>
  );
}

export function VerifyForm() {
  const t = useTranslations('Login');
  const fieldError = useFieldError();
  const next = useSearchParams().get('next') ?? '/';
  const { pending, error, run } = useServerAction();
  const form = useForm<z.input<typeof mfaCodeSchema>>({ resolver: zodResolver(mfaCodeSchema) });

  return (
    <form
      noValidate
      className="mt-6 flex flex-col gap-4"
      onSubmit={form.handleSubmit((values) => run(() => verifyMfaAction({ ...values, next })))}
    >
      <h1 className="text-2xl font-semibold tracking-tight">{t('verifyTitle')}</h1>
      <p className="text-sm text-muted-foreground">{t('verifyIntro')}</p>
      {error ? <Alert>{error}</Alert> : null}
      <CodeField
        label={t('codeOrBackup')}
        error={fieldError(form.formState.errors.code?.message)}
        register={form.register('code')}
      />
      <Button type="submit" size="lg" disabled={pending} className="h-11">
        {pending ? t('submitting') : t('verify')}
      </Button>
      <RestartLink />
    </form>
  );
}
