import { formatDateLome, formatDateTimeLome } from '@agriconnect/shared';

/** Date et heure de Lomé, ou `fallback` si absente. */
export function dateTime(value: string | undefined | null, fallback: string): string {
  return value ? formatDateTimeLome(value) : fallback;
}

export function date(value: string | undefined | null, fallback: string): string {
  return value ? formatDateLome(value) : fallback;
}

export const USER_ROLES = [
  'PRODUCER',
  'BUYER',
  'SUPPLIER',
  'TRANSPORTER',
  'COOPERATIVE_MANAGER',
  'EXPERT',
  'FINANCIAL_PARTNER',
] as const;
export const ACCOUNT_STATUSES = ['ACTIVE', 'SUSPENDED', 'DELETED'] as const;
export const VERIFICATION_STATUSES = ['UNVERIFIED', 'PENDING', 'VERIFIED', 'REJECTED'] as const;

/** Paramètre d'URL limité à une liste de valeurs connues. */
export function oneOf<T extends string>(value: unknown, allowed: readonly T[]): T | undefined {
  return typeof value === 'string' && (allowed as readonly string[]).includes(value)
    ? (value as T)
    : undefined;
}

export function pageNumber(value: unknown): number {
  const page = typeof value === 'string' ? Number.parseInt(value, 10) : 0;
  return Number.isFinite(page) && page >= 0 && page < 10_000 ? page : 0;
}

export function statusTone(status: string | undefined): 'success' | 'danger' | 'neutral' {
  return status === 'ACTIVE' ? 'success' : status === 'SUSPENDED' ? 'danger' : 'neutral';
}
