import type { ReportTargetType } from '@agriconnect/shared';

/** Lien vers la page « Signaler » (dans le compte : connexion exigée). */
export function reportHref(type: ReportTargetType, id: string, subject?: string): string {
  const params = new URLSearchParams({ type, id });
  if (subject) params.set('subject', subject.slice(0, 120));
  return `/account/report?${params.toString()}`;
}
