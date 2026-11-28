/**
 * Dates : stockées et échangées en UTC (ISO 8601), affichées à l'heure de Lomé
 * (Africa/Lome, UTC+0, sans heure d'été).
 */
export const LOME_TIME_ZONE = 'Africa/Lome';

const dateFormatter = new Intl.DateTimeFormat('fr-FR', {
  timeZone: LOME_TIME_ZONE,
  dateStyle: 'long',
});

const dateTimeFormatter = new Intl.DateTimeFormat('fr-FR', {
  timeZone: LOME_TIME_ZONE,
  dateStyle: 'short',
  timeStyle: 'short',
});

function toDate(value: Date | string): Date {
  const date = typeof value === 'string' ? new Date(value) : value;
  if (Number.isNaN(date.getTime())) {
    throw new RangeError(`Date invalide : ${String(value)}`);
  }
  return date;
}

/** Ex. « 27 novembre 2026 ». */
export function formatDateLome(value: Date | string): string {
  return dateFormatter.format(toDate(value));
}

/** Ex. « 27/11/2026 14:05 ». */
export function formatDateTimeLome(value: Date | string): string {
  return dateTimeFormatter.format(toDate(value));
}
