import { Geist } from 'next/font/google';

/**
 * Police de l'interface — PROVISOIRE. Pour la changer : remplacer `Geist` par une autre police
 * de `next/font/google` (ou `next/font/local` pour un fichier de la charte). La variable CSS
 * `--font-sans` est reprise par Tailwind (globals.css).
 */
export const sans = Geist({ subsets: ['latin'], variable: '--font-sans', display: 'swap' });
