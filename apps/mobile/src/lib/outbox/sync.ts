import type { Problem } from '@agriconnect/shared';
import type { DraftPhoto, ListingDraft } from '@/lib/drafts/draft';

type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

export type UploadTicket = { mediaId: string; uploadUrl: string; headers: Record<string, string> };

/** Accès au réseau et au stockage local, injectés (testables sans téléphone ni serveur). */
export type OutboxDeps = {
  startUpload: (photo: DraftPhoto) => Promise<Result<UploadTicket>>;
  /** PUT du fichier local vers l'URL pré-signée ; renvoie le statut HTTP, ou lève si pas de réseau. */
  putFile: (photo: DraftPhoto, ticket: UploadTicket) => Promise<number>;
  confirmUpload: (mediaId: string) => Promise<Result<unknown>>;
  createListing: (draft: ListingDraft) => Promise<Result<unknown>>;
  saveDraft: (draft: ListingDraft) => Promise<ListingDraft>;
  deleteDraft: (id: string) => Promise<void>;
};

/** `sent` : publiée ; `retry` : réseau ou serveur indisponible, on réessaiera ; `needsFix` : refusée. */
export type SyncOutcome =
  { kind: 'sent' } | { kind: 'retry'; problem: Problem } | { kind: 'needsFix'; problem: Problem };

/** Le serveur n'a pas tranché : on garde l'annonce dans la file. */
export function isTransient(problem: Problem): boolean {
  if (['NETWORK', 'OFFLINE', 'UNAUTHENTICATED', 'SESSION_EXPIRED'].includes(problem.code))
    return true;
  if (problem.code === 'IDEMPOTENCY_REQUEST_IN_PROGRESS') return true;
  const status = problem.status ?? 0;
  return status === 408 || status === 429 || status >= 500;
}

/** Problèmes de photo : on les renverra toutes à la prochaine publication. */
const MEDIA_PROBLEMS = new Set([
  'MEDIA_NOT_FOUND',
  'MEDIA_NOT_UPLOADED',
  'MEDIA_NOT_READY',
  'MEDIA_INVALID_IMAGE',
  'MEDIA_TOO_LARGE',
  'MEDIA_TYPE_NOT_ALLOWED',
  'LISTING_PHOTOS_INVALID',
  'LISTING_PHOTO_IN_USE',
]);

class Stop extends Error {
  constructor(readonly outcome: SyncOutcome) {
    super(outcome.kind);
  }
}

function fail(problem: Problem): never {
  throw new Stop(isTransient(problem) ? { kind: 'retry', problem } : { kind: 'needsFix', problem });
}

/** Envoie une photo : URL pré-signée, PUT (une nouvelle URL si la première a expiré), confirmation. */
async function uploadPhoto(photo: DraftPhoto, deps: OutboxDeps): Promise<string> {
  for (let attempt = 0; attempt < 2; attempt++) {
    const ticket = await deps.startUpload(photo);
    if (!ticket.ok) fail(ticket.problem);
    let status: number;
    try {
      status = await deps.putFile(photo, ticket.data);
    } catch {
      fail({ code: 'NETWORK' });
    }
    // 403 : signature expirée (réseau très lent entre la demande et l'envoi) → nouvelle URL.
    if (status === 403 && attempt === 0) continue;
    // Le stockage n'a pas accepté le fichier : on réessaiera plus tard.
    if (status < 200 || status >= 300) fail({ code: 'NETWORK' });
    const confirmed = await deps.confirmUpload(ticket.data.mediaId);
    if (!confirmed.ok) fail(confirmed.problem);
    return ticket.data.mediaId;
  }
  fail({ code: 'NETWORK' });
}

/**
 * Envoie une annonce de la file : photos une par une (la progression est enregistrée, un envoi
 * interrompu reprend où il s'est arrêté), puis création avec l'UUID du brouillon et sa clé
 * d'idempotence. Ne confirme rien localement avant la réponse du serveur.
 */
export async function syncDraft(initial: ListingDraft, deps: OutboxDeps): Promise<SyncOutcome> {
  let draft = initial;
  try {
    for (const photo of draft.photos) {
      if (photo.mediaId) continue;
      const mediaId = await uploadPhoto(photo, deps);
      draft = await deps.saveDraft({
        ...draft,
        photos: draft.photos.map((p) => (p.id === photo.id ? { ...p, mediaId } : p)),
      });
    }
    const created = await deps.createListing(draft);
    // Déjà créée (réponse perdue puis clé expirée) : c'est bien notre annonce, avec notre UUID.
    if (!created.ok && created.problem.code !== 'LISTING_ALREADY_EXISTS') fail(created.problem);
    await deps.deleteDraft(draft.id);
    return { kind: 'sent' };
  } catch (error) {
    if (!(error instanceof Stop)) throw error;
    if (error.outcome.kind === 'needsFix') {
      const problem = error.outcome.problem;
      await deps.saveDraft({
        ...draft,
        status: 'needsFix',
        problemCode: problem.code,
        // Photos refusées ou disparues côté serveur : on les renverra à la prochaine publication.
        photos: MEDIA_PROBLEMS.has(problem.code)
          ? draft.photos.map((p) => ({ ...p, mediaId: null }))
          : draft.photos,
      });
    }
    return error.outcome;
  }
}

/** Envoie toute la file, la plus ancienne d'abord ; s'arrête au premier problème de réseau. */
export async function syncQueue(drafts: ListingDraft[], deps: OutboxDeps) {
  const queued = drafts
    .filter((draft) => draft.status === 'queued')
    .sort((a, b) => a.updatedAt.localeCompare(b.updatedAt));
  const summary = { sent: 0, needsFix: 0, pending: queued.length };
  for (const draft of queued) {
    const outcome = await syncDraft(draft, deps);
    if (outcome.kind === 'retry') break;
    summary[outcome.kind] += 1;
    summary.pending -= 1;
  }
  return summary;
}
