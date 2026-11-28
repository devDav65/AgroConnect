/**
 * Montants en francs CFA (XOF). Toujours des entiers : le FCFA n'a pas de subdivision utilisée
 * (CLAUDE.md §4.2). Exemple : formatXof(150000) → « 150 000 FCFA ».
 */
/** Espace insécable (U+00A0). */
const NBSP = String.fromCharCode(0xa0);

const xofFormatter = new Intl.NumberFormat('fr-FR', {
  maximumFractionDigits: 0,
  useGrouping: true,
});

export function formatXof(amount: number): string {
  if (!Number.isSafeInteger(amount)) {
    throw new RangeError(`Montant FCFA invalide (entier attendu) : ${amount}`);
  }
  // Intl utilise une espace fine insécable (U+202F) comme séparateur de milliers en fr-FR ;
  // on la garde, puis une espace insécable avant l'unité pour éviter un retour à la ligne.
  return `${xofFormatter.format(amount)}${NBSP}FCFA`;
}
