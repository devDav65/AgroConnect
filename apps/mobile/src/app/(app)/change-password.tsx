import { zodResolver } from '@hookform/resolvers/zod';
import { changePasswordSchema, type Problem } from '@agriconnect/shared';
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
import { sessionsQueryKey } from '@/lib/account';

type ChangePasswordInput = { currentPassword: string; password: string; confirmation: string };

export default function ChangePasswordScreen() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { control, handleSubmit, formState } = useForm<
    ChangePasswordInput,
    unknown,
    ChangePasswordInput
  >({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', password: '', confirmation: '' },
  });

  const onSubmit = handleSubmit(async ({ currentPassword, password }) => {
    setProblem(null);
    const result = await call(() =>
      api.PUT('/api/v1/me/password', { body: { currentPassword, newPassword: password } }),
    );
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    // Le serveur a fermé les autres sessions.
    void queryClient.invalidateQueries({ queryKey: sessionsQueryKey });
    router.dismissTo({ pathname: '/account', params: { saved: 'password' } });
  });

  return (
    <Screen>
      <FormTextField
        control={control}
        name="currentPassword"
        label={t('changePassword.current')}
        secureTextEntry
        autoComplete="current-password"
        textContentType="password"
      />
      <FormTextField
        control={control}
        name="password"
        label={t('changePassword.new')}
        hint={t('register.passwordHint')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <FormTextField
        control={control}
        name="confirmation"
        label={t('changePassword.confirmation')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('changePassword.submit')}
        onPress={() => void onSubmit()}
        loading={formState.isSubmitting}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
      />
    </Screen>
  );
}
