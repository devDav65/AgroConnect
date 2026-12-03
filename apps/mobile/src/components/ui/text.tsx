import { Text as RNText, type TextProps } from 'react-native';
import { colors, fontFamily, typography } from '@/theme/tokens';

type Variant = keyof typeof typography;

/** Texte du design system : variante typographique + couleur des jetons. */
export function Text({
  variant = 'body',
  color = colors.text,
  style,
  ...props
}: TextProps & { variant?: Variant; color?: string }) {
  return (
    <RNText
      style={[typography[variant], { color }, fontFamily ? { fontFamily } : null, style]}
      {...props}
    />
  );
}
