import { useTranslation } from 'react-i18next';
import { EmptyState, Screen } from '@/components/ui';

/** Mes annonces et publication : écran complet plus loin dans le lot 6b. */
export default function SellScreen() {
  const { t } = useTranslation();
  return (
    <Screen>
      <EmptyState title={t('tabs.sell')} />
    </Screen>
  );
}
