/**
 * Jetons du design system mobile — PROVISOIRES en attendant le logo et la charte.
 * C'est le seul fichier à modifier pour changer les couleurs, la police ou les espacements :
 * les composants de `components/ui` n'utilisent jamais de valeur en dur.
 *
 * Contrastes (WCAG 2.2) vérifiés sur fond blanc (`surface`) : text 17:1, textMuted 8,9:1,
 * primary 7,9:1, secondary 9,3:1, danger 6,5:1, warningText 5,9:1, disabled 4,5:1 (texte AA
 * ≥ 4,5:1) ; bordure des champs 3,5:1 (composants ≥ 3:1). Sur les fonds « soft » : ≥ 4,6:1.
 */

const palette = {
  green900: '#1B5E20',
  green700: '#2E7D32',
  green50: '#E8F5E9',
  earth700: '#5D4037',
  earth500: '#8D6E63',
  earth50: '#EFEBE9',
  ochre800: '#8A5A00',
  ochre50: '#FFF5DC',
  red800: '#B3261E',
  red50: '#FDECEA',
  slate700: '#37474F',
  slate100: '#ECEFF1',
  ink: '#1B1B1B',
  grey700: '#4A4A4A',
  grey500: '#767676',
  grey450: '#8A8A8A',
  grey200: '#DDDDDA',
  grey100: '#F5F5F2',
  white: '#FFFFFF',
} as const;

export const colors = {
  primary: palette.green900,
  primaryPressed: palette.green700,
  onPrimary: palette.white,
  primarySoft: palette.green50,
  secondary: palette.earth700,
  secondarySoft: palette.earth50,
  background: palette.grey100,
  surface: palette.white,
  text: palette.ink,
  textMuted: palette.grey700,
  /** Bordure des champs : ≥ 3:1 (WCAG 1.4.11). */
  border: palette.grey450,
  divider: palette.grey200,
  borderStrong: palette.earth500,
  disabled: palette.grey500,
  danger: palette.red800,
  dangerSoft: palette.red50,
  warningText: palette.ochre800,
  warningSoft: palette.ochre50,
  offline: palette.slate700,
  offlineSoft: palette.slate100,
  success: palette.green700,
  successSoft: palette.green50,
} as const;

/** Police : `undefined` = police système (Roboto sur Android, SF sur iOS). */
export const fontFamily: string | undefined = undefined;

/**
 * Tailles en points : elles suivent la taille de police choisie dans les réglages du téléphone
 * (`allowFontScaling`, activé par défaut). Base 17 pour la lisibilité en extérieur.
 */
export const typography = {
  title: { fontSize: 26, lineHeight: 32, fontWeight: '700' },
  heading: { fontSize: 20, lineHeight: 26, fontWeight: '700' },
  body: { fontSize: 17, lineHeight: 24, fontWeight: '400' },
  bodyStrong: { fontSize: 17, lineHeight: 24, fontWeight: '600' },
  small: { fontSize: 15, lineHeight: 20, fontWeight: '400' },
  otp: { fontSize: 28, lineHeight: 34, fontWeight: '700' },
} as const;

/** Grille de 4. */
export const spacing = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32 } as const;

export const radius = { sm: 6, md: 10, lg: 16, pill: 999 } as const;

/** Zone tactile minimale (CLAUDE.md §4.5). */
export const touchTarget = 48;
