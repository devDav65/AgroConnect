import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { resetPassword } from '@/auth/auth-api';
import { OtpStep } from '@/components/otp-step';
import { Button } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';

export default function ForgotOtpScreen() {
  const { t } = useTranslation();
  return (
    <OtpStep
      purpose="PASSWORD_RESET"
      step={{ current: 3, total: 3 }}
      onSubmit={async (otp) => {
        const { phone, password } = useFlowStore.getState();
        const result = await resetPassword({ phone, newPassword: password, otp });
        if (result.ok) {
          useFlowStore.getState().set({ password: '', otpSentAt: null }); // garde le numéro
          router.dismissTo({ pathname: '/login', params: { reset: '1' } });
        }
        return result;
      }}
      renderProblemAction={(problem) =>
        problem.code === 'PASSWORD_TOO_WEAK' ? (
          <Button
            variant="secondary"
            label={t('forgot.editPassword')}
            onPress={() => router.back()}
          />
        ) : null
      }
    />
  );
}
