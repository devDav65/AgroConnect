import { getRequestConfig } from 'next-intl/server';
import { defaultLocale } from './config';
import fr from '../../messages/fr.json';

export default getRequestConfig(async () => {
  // Une seule langue active pour l'instant. Quand ee/kbp arriveront, fusionner leurs
  // messages par-dessus `fr` pour garder le repli sur le français.
  return {
    locale: defaultLocale,
    timeZone: 'Africa/Lome',
    messages: fr,
  };
});
