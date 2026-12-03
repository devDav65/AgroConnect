'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { profileSchema, type Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

type ProfileInput = { displayName: string };

export function EditNameForm({ initial }: { initial: string }) {
  const t = useTranslations('Account');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const [saved, setSaved] = useState(false);
  const { register, handleSubmit, formState } = useForm<ProfileInput, unknown, ProfileInput>({
    resolver: zodResolver(profileSchema),
    defaultValues: { displayName: initial },
  });
  const onSubmit = handleSubmit(async (body) => {
    setProblem(null);
    setSaved(false);
    const result = await callBff('/api/me', 'PATCH', body);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    setSaved(true);
    router.refresh();
  });
  return (
    <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void onSubmit(event)}>
      <FormField
        id="displayName"
        label={t('nameLabel')}
        error={fieldError(formState.errors.displayName?.message)}
      >
        {(aria) => <Input {...aria} {...register('displayName')} autoComplete="name" />}
      </FormField>
      {saved ? <Alert tone="success">{t('nameSaved')}</Alert> : null}
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={formState.isSubmitting || offline}
        aria-busy={formState.isSubmitting}
      >
        {tCommon('save')}
      </Button>
    </form>
  );
}
