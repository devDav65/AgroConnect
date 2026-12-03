import { File, UploadType } from 'expo-file-system';
import { create } from 'zustand';
import { api, call } from '@/api/client';
import { toListingFields } from '@/lib/drafts/draft';
import { deleteDraft, listDrafts, saveDraft } from '@/lib/drafts/draft-store';
import { syncQueue, type OutboxDeps } from './sync';

/** Délai maximal d'envoi d'une photo (réseau 2G) ; au-delà, on réessaiera plus tard. */
const PHOTO_UPLOAD_TIMEOUT_MS = 180_000;

const deps: OutboxDeps = {
  startUpload: async (photo) => {
    if (!new File(photo.uri).exists) {
      // Fichier local disparu (stockage nettoyé) : le vendeur doit reprendre ses photos.
      return { ok: false, problem: { code: 'MEDIA_NOT_FOUND', status: 404 } };
    }
    const result = await call(() =>
      api.POST('/api/v1/media/uploads', {
        body: { contentType: 'image/jpeg', sizeBytes: photo.sizeBytes },
      }),
    );
    if (!result.ok) return result;
    const { mediaId, uploadUrl, headers } = result.data;
    if (!mediaId || !uploadUrl) return { ok: false, problem: { code: 'UNKNOWN' } };
    return { ok: true, data: { mediaId, uploadUrl, headers: headers ?? {} } };
  },
  putFile: async (photo, ticket) => {
    // La longueur est fixée par le système à partir du fichier.
    const headers = Object.fromEntries(
      Object.entries(ticket.headers).filter(([name]) => name.toLowerCase() !== 'content-length'),
    );
    const task = new File(photo.uri).createUploadTask(ticket.uploadUrl, {
      httpMethod: 'PUT',
      uploadType: UploadType.BINARY_CONTENT,
      headers,
    });
    const timer = setTimeout(() => task.cancel(), PHOTO_UPLOAD_TIMEOUT_MS);
    try {
      return (await task.uploadAsync()).status;
    } finally {
      clearTimeout(timer);
      task.release();
    }
  },
  confirmUpload: (mediaId) =>
    call(() => api.POST('/api/v1/media/{id}/confirmation', { params: { path: { id: mediaId } } })),
  createListing: (draft) =>
    call(() =>
      api.POST('/api/v1/listings', {
        params: { header: { 'Idempotency-Key': draft.idempotencyKey } },
        body: { id: draft.id, listing: toListingFields(draft) },
      }),
    ),
  saveDraft,
  deleteDraft,
};

type OutboxState = {
  syncing: boolean;
  lastRun: { sent: number; needsFix: number; pending: number } | null;
};

export const useOutboxStore = create<OutboxState>(() => ({ syncing: false, lastRun: null }));

let running: Promise<OutboxState['lastRun']> | null = null;

/** Envoie la file d'un compte ; un seul envoi à la fois (les appels simultanés attendent le même). */
export function runOutbox(ownerId: string) {
  running ??= (async () => {
    useOutboxStore.setState({ syncing: true });
    try {
      const summary = await syncQueue(await listDrafts(ownerId), deps);
      useOutboxStore.setState({ lastRun: summary });
      return summary;
    } finally {
      useOutboxStore.setState({ syncing: false });
      running = null;
    }
  })();
  return running;
}
