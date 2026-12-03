import { useTranslation } from 'react-i18next';
import { EmptyState, Screen } from '@/components/ui';

/** Recherche d'annonces : écran complet à l'étape suivante du lot 6b. */
export default function BuyScreen() {
  const { t } = useTranslation();
  return (
    <Screen>
      <EmptyState title={t('tabs.buy')} />
    </Screen>
  );
}
