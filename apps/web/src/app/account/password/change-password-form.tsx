'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { changePasswordSchema, type Problem } from '@agriconnect/shared';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

type Input_ = { currentPassword: string; password: string; confirmation: string };

export function ChangePasswordForm() {
  const t = useTranslations('ChangePassword');
  const tRegister = useTranslations('Register');
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const [done, setDone] = useState(false);
  const { register, handleSubmit, formState, reset } = useForm<Input_, unknown, Input_>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', password: '', confirmation: '' },
  });
  const errors = formState.errors;
  const onSubmit = handleSubmit(async (body) => {
    setProblem(null);
    setDone(false);
    const result = await callBff('/api/me/password', 'PUT', body);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    reset();
    setDone(true);
  });
  return (
    <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void onSubmit(event)}>
      <FormField
        id="currentPassword"
        label={t('current')}
        error={fieldError(errors.currentPassword?.message)}
      >
        {(aria) => (
          <Input
            {...aria}
            {...register('currentPassword')}
            type="password"
            autoComplete="current-password"
          />
        )}
      </FormField>
      <FormField
        id="password"
        label={t('new')}
        hint={tRegister('passwordHint')}
        error={fieldError(errors.password?.message)}
      >
        {(aria) => (
          <Input {...aria} {...register('password')} type="password" autoComplete="new-password" />
        )}
      </FormField>
      <FormField
        id="confirmation"
        label={t('confirmation')}
        error={fieldError(errors.confirmation?.message)}
      >
        {(aria) => (
          <Input
            {...aria}
            {...register('confirmation')}
            type="password"
            autoComplete="new-password"
          />
        )}
      </FormField>
      {done ? <Alert tone="success">{t('done')}</Alert> : null}
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={formState.isSubmitting || offline}
        aria-busy={formState.isSubmitting}
      >
        {t('submit')}
      </Button>
    </form>
  );
}
