import { MaterialCommunityIcons } from '@expo/vector-icons';
import { SELF_ASSIGNABLE_ROLES, rolesSchema, type SelfAssignableRole } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useState, type ComponentProps } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { CheckboxCard } from '@/components/checkbox-card';
import { StepHeader } from '@/components/step-header';
import { Banner, Button, Screen } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';
import { spacing } from '@/theme/tokens';

const ICONS: Record<SelfAssignableRole, ComponentProps<typeof MaterialCommunityIcons>['name']> = {
  PRODUCER: 'sprout',
  BUYER: 'cart-outline',
  SUPPLIER: 'storefront-outline',
  TRANSPORTER: 'truck-outline',
};

export default function RolesScreen() {
  const { t } = useTranslation();
  const [roles, setRoles] = useState<SelfAssignableRole[]>(useFlowStore.getState().roles);
  const [error, setError] = useState(false);

  function toggle(role: SelfAssignableRole) {
    setError(false);
    setRoles((current) =>
      current.includes(role) ? current.filter((r) => r !== role) : [...current, role],
    );
  }

  function next() {
    if (!rolesSchema.safeParse({ roles }).success) {
      setError(true);
      return;
    }
    useFlowStore.getState().set({ roles });
    router.push('/register/info');
  }

  return (
    <Screen>
      <StepHeader
        heading={t('roles.heading')}
        intro={t('roles.intro')}
        step={{ current: 1, total: 3 }}
      />
      <View style={{ gap: spacing.md }}>
        {SELF_ASSIGNABLE_ROLES.map((role) => (
          <CheckboxCard
            key={role}
            icon={ICONS[role]}
            label={t(`roles.${role}`)}
            description={t(`roles.${role}_hint`)}
            checked={roles.includes(role)}
            onToggle={() => toggle(role)}
          />
        ))}
      </View>
      {error ? <Banner tone="danger" message={t('forms.rolesRequired')} /> : null}
      <Button label={t('common.continue')} onPress={next} />
    </Screen>
  );
}
