import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { register } from '@/auth/auth-api';
import { OtpStep } from '@/components/otp-step';
import { Button } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';

export default function RegisterOtpScreen() {
  const { t } = useTranslation();
  return (
    <OtpStep
      purpose="SIGNUP"
      step={{ current: 3, total: 3 }}
      onSubmit={async (otp) => {
        const { displayName, phone, password, roles } = useFlowStore.getState();
        const result = await register({ displayName, phone, password, roles, otp });
        // Succès : la garde de navigation ouvre l'espace connecté ; on oublie le mot de passe.
        if (result.ok) useFlowStore.getState().reset();
        return result;
      }}
      renderProblemAction={(problem) => {
        if (problem.code === 'PHONE_ALREADY_REGISTERED') {
          return (
            <Button
              variant="secondary"
              label={t('register.goToLogin')}
              onPress={() => router.replace('/login')}
            />
          );
        }
        if (problem.code === 'PASSWORD_TOO_WEAK' || problem.code === 'VALIDATION_FAILED') {
          return (
            <Button
              variant="secondary"
              label={t('register.editInfo')}
              onPress={() => router.back()}
            />
          );
        }
        return null;
      }}
    />
  );
}
