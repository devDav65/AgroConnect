import type { Problem } from '../errors';

/**
 * Envoi d'une demande de vérification d'identité (ADR 0012, lot 10c), mobile et web : chaque
 * photo part directement vers le bucket privé par l'URL pré-signée, puis la demande est déposée.
 * Jamais de file d'attente : sans réseau, rien n'est envoyé ni gardé. Les photos temporaires sont
 * supprimées quoi qu'il arrive (réussite, refus, coupure).
 */

type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/** Photo réencodée prête à l'envoi : fichier local (mobile) ou `Blob` (web), et sa taille. */
export type IdentityUpload = { sizeBytes: number };

export type DocumentTicket = {
  documentId: string;
  uploadUrl: string;
  headers: Record<string, string>;
};

/** Accès au réseau et aux fichiers, injectés (testables sans téléphone, navigateur ni serveur). */
export type SendVerificationDeps<P extends IdentityUpload, R> = {
  isOnline: () => Promise<boolean>;
  startUpload: (photo: P) => Promise<Result<DocumentTicket>>;
  /** PUT de la photo vers l'URL pré-signée ; renvoie le statut HTTP, ou lève sans réseau. */
  putFile: (photo: P, ticket: DocumentTicket) => Promise<number>;
  submit: (
    frontDocumentId: string,
    backDocumentId: string | null,
    consent: true,
  ) => Promise<Result<R>>;
  /** Supprime toutes les photos temporaires de la pièce d'identité. */
  purge: () => void;
};

export const OFFLINE_PROBLEM: Problem = Object.freeze({ code: 'OFFLINE' });

export async function sendVerification<P extends IdentityUpload, R>(
  request: { front: P; back: P | null; consent: boolean },
  deps: SendVerificationDeps<P, R>,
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

async function upload<P extends IdentityUpload, R>(
  photo: P,
  deps: SendVerificationDeps<P, R>,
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
