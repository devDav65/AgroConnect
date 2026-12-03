import { zodResolver } from '@hookform/resolvers/zod';
import { profileSchema, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router } from 'expo-router';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { api, call } from '@/api/client';
import { FormTextField } from '@/components/form-text-field';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Button, Screen } from '@/components/ui';
import { meQueryKey, useMe } from '@/lib/account';

type ProfileInput = { displayName: string };

export default function EditNameScreen() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const me = useMe();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { control, handleSubmit, formState } = useForm<ProfileInput, unknown, ProfileInput>({
    resolver: zodResolver(profileSchema),
    values: { displayName: me.data?.displayName ?? '' },
  });

  const onSubmit = handleSubmit(async (body) => {
    setProblem(null);
    const result = await call(() => api.PATCH('/api/v1/me', { body }));
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    queryClient.setQueryData(meQueryKey, result.data);
    router.dismissTo({ pathname: '/account', params: { saved: 'name' } });
  });

  return (
    <Screen>
      <FormTextField
        control={control}
        name="displayName"
        label={t('editName.label')}
        hint={t('register.displayNameHint')}
        autoComplete="name"
        autoCapitalize="words"
        onSubmitEditing={() => void onSubmit()}
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('common.save')}
        onPress={() => void onSubmit()}
        loading={formState.isSubmitting}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
      />
    </Screen>
  );
}
