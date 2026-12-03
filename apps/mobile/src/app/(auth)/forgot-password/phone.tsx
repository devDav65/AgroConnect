import { zodResolver } from '@hookform/resolvers/zod';
import { phoneSchema } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { FormTextField } from '@/components/form-text-field';
import { StepHeader } from '@/components/step-header';
import { Button, Screen } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';

type PhoneInput = { phone: string };

export default function ForgotPhoneScreen() {
  const { t } = useTranslation();
  const { control, handleSubmit } = useForm<PhoneInput, unknown, PhoneInput>({
    resolver: zodResolver(phoneSchema),
    defaultValues: { phone: useFlowStore.getState().phone },
  });
  const onSubmit = handleSubmit(({ phone }) => {
    useFlowStore.getState().set({ phone, password: '', otpSentAt: null });
    router.push('/forgot-password/password');
  });
  return (
    <Screen>
      <StepHeader
        heading={t('forgot.phoneHeading')}
        intro={t('forgot.phoneIntro')}
        step={{ current: 1, total: 3 }}
      />
      <FormTextField
        control={control}
        name="phone"
        label={t('login.phone')}
        keyboardType="phone-pad"
        autoComplete="tel"
        textContentType="telephoneNumber"
        placeholder="90 12 34 56"
        onSubmitEditing={() => void onSubmit()}
      />
      <Button label={t('common.continue')} onPress={() => void onSubmit()} />
    </Screen>
  );
}
