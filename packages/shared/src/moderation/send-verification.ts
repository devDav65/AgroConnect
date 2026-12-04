import type { Problem } from '@agriconnect/shared';

/**
 * Envoi d'une demande de vérification d'identité (ADR 0012, lot 10c) : chaque photo part
 * directement vers le bucket privé par l'URL pré-signée, puis la demande est déposée. Jamais de
 * file d'attente : sans réseau, rien n'est envoyé ni gardé. Les fichiers temporaires sont
 * supprimés quoi qu'il arrive (réussite, refus, coupure).
 */

type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

export type IdentityPhoto = { uri: string; width: number; height: number; sizeBytes: number };
export type DocumentTicket = {
  documentId: string;
  uploadUrl: string;
  headers: Record<string, string>;
};

/** Accès au réseau et aux fichiers, injectés (testables sans téléphone ni serveur). */
export type SendVerificationDeps<R> = {
  isOnline: () => Promise<boolean>;
  startUpload: (photo: IdentityPhoto) => Promise<Result<DocumentTicket>>;
  /** PUT du fichier vers l'URL pré-signée ; renvoie le statut HTTP, ou lève sans réseau. */
  putFile: (photo: IdentityPhoto, ticket: DocumentTicket) => Promise<number>;
  submit: (
    frontDocumentId: string,
    backDocumentId: string | null,
    consent: true,
  ) => Promise<Result<R>>;
  /** Supprime toutes les photos temporaires de la pièce d'identité. */
  purge: () => void;
};

export const OFFLINE_PROBLEM: Problem = Object.freeze({ code: 'OFFLINE' });

export async function sendVerification<R>(
  request: { front: IdentityPhoto; back: IdentityPhoto | null; consent: boolean },
  deps: SendVerificationDeps<R>,
): Promise<Result<R>> {
  try {
    if (!request.consent) return { ok: false, problem: { code: 'VERIFICATION_CONSENT_REQUIRED' } };
    if (!(await deps.isOnline())) return { ok: false, problem: OFFLINE_PROBLEM };
    const front = await upload(request.front, deps);
    if (!front.ok) return front;
    let backId: string | null = null;
    if (request.back) {
      const back = await upload(request.back, deps);
      if (!back.ok) return back;
      backId = back.data;
    }
    return await deps.submit(front.data, backId, true);
  } catch {
    return { ok: false, problem: { code: 'NETWORK' } };
  } finally {
    deps.purge();
  }
}

async function upload<R>(
  photo: IdentityPhoto,
  deps: SendVerificationDeps<R>,
): Promise<Result<string>> {
  const ticket = await deps.startUpload(photo);
  if (!ticket.ok) return ticket;
  const status = await deps.putFile(photo, ticket.data);
  if (status < 200 || status >= 300) {
    return {
      ok: false,
      problem: { code: status >= 500 ? 'INTERNAL_ERROR' : 'MEDIA_NOT_UPLOADED' },
    };
  }
  return { ok: true, data: ticket.data.documentId };
}
