import { router } from 'expo-router';
import { LanguagePicker } from '@/components/language-picker';

export default function ChangeLanguageScreen() {
  return <LanguagePicker onDone={() => router.back()} />;
}
