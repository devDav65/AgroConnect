'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { loginSchema, type Problem } from '@agriconnect/shared';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { StepHeader } from '@/components/step-header';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';
import { safeNext } from '@/lib/safe-next';

type LoginInput = { phone: string; password: string };

export function LoginForm({
  expired,
  reset,
  next,
}: {
  expired: boolean;
  reset: boolean;
  next: string;
}) {
  const t = useTranslations('Login');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { register, handleSubmit, formState } = useForm<LoginInput, unknown, LoginInput>({
    resolver: zodResolver(loginSchema),
    defaultValues: { phone: '', password: '' },
  });

  const onSubmit = handleSubmit(async (body) => {
    setProblem(null);
    const result = await callBff('/api/auth/login', 'POST', body);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    router.replace(safeNext(next));
    router.refresh();
  });

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      <StepHeader heading={t('heading')} />
      {expired ? <Alert tone="warning">{t('sessionExpired')}</Alert> : null}
      {reset ? <Alert tone="success">{t('passwordReset')}</Alert> : null}
      <FormField id="phone" label={t('phone')} error={fieldError(formState.errors.phone?.message)}>
        {(aria) => (
          <Input
            {...aria}
            {...register('phone')}
            type="tel"
            autoComplete="tel"
            inputMode="tel"
            placeholder="90 12 34 56"
          />
        )}
      </FormField>
      <FormField
        id="password"
        label={t('password')}
        error={fieldError(formState.errors.password?.message)}
      >
        {(aria) => (
          <Input
            {...aria}
            {...register('password')}
            type="password"
            autoComplete="current-password"
          />
        )}
      </FormField>
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        disabled={formState.isSubmitting || offline}
        aria-busy={formState.isSubmitting}
      >
        {t('submit')}
      </Button>
      {offline ? (
        <p className="text-sm text-muted-foreground">{tCommon('offlineDisabled')}</p>
      ) : null}
      <div className="flex flex-col gap-2 text-center">
        <Link
          href="/forgot-password"
          className="font-medium text-primary underline underline-offset-4"
        >
          {t('forgot')}
        </Link>
        <Link href="/register" className="font-medium text-primary underline underline-offset-4">
          {t('noAccount')}
        </Link>
      </div>
    </form>
  );
}
