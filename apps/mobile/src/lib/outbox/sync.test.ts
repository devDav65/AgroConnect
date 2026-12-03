import type { ListingDraft } from '@/lib/drafts/draft';
import { isTransient, syncDraft, syncQueue, type OutboxDeps } from './sync';

function draft(id: string, overrides: Partial<ListingDraft> = {}): ListingDraft {
  return {
    id,
    idempotencyKey: `key-${id}`,
    ownerId: 'u1',
    status: 'queued',
    problemCode: null,
    categoryCode: 'CEREALS',
    productCode: 'MAIZE',
    quantity: '50',
    unitCode: 'BAG_100KG',
    priceXof: '25000',
    negotiable: true,
    availableFrom: '2026-12-03',
    availableUntil: null,
    regionCode: 'PLATEAUX',
    locality: '',
    location: null,
    photos: [
      { id: 'p1', uri: 'file:///p1.jpg', width: 1280, height: 960, sizeBytes: 100, mediaId: null },
      { id: 'p2', uri: 'file:///p2.jpg', width: 1280, height: 960, sizeBytes: 100, mediaId: null },
    ],
    description: '',
    createdAt: '2026-12-03T10:00:00Z',
    updatedAt: '2026-12-03T10:00:00Z',
    ...overrides,
  };
}

function fakeDeps(overrides: Partial<OutboxDeps> = {}) {
  const saved: ListingDraft[] = [];
  const deleted: string[] = [];
  const log: string[] = [];
  let counter = 0;
  const deps: OutboxDeps = {
    startUpload: jest.fn(async (photo) => {
      counter += 1;
      log.push(`start ${photo.id}`);
      return {
        ok: true as const,
        data: { mediaId: `m-${photo.id}-${counter}`, uploadUrl: 'https://s3/x', headers: {} },
      };
    }),
    putFile: jest.fn(async (photo) => {
      log.push(`put ${photo.id}`);
      return 200;
    }),
    confirmUpload: jest.fn(async (mediaId) => {
      log.push(`confirm ${mediaId}`);
      return { ok: true as const, data: {} };
    }),
    createListing: jest.fn(async (d) => {
      log.push(`create ${d.id} ${d.photos.map((p) => p.mediaId).join(',')}`);
      return { ok: true as const, data: {} };
    }),
    saveDraft: jest.fn(async (d) => {
      saved.push(d);
      return d;
    }),
    deleteDraft: jest.fn(async (id) => {
      deleted.push(id);
    }),
    ...overrides,
  };
  return { deps, saved, deleted, log };
}

describe('syncDraft', () => {
  it('envoie les photos une par une, puis crée l’annonce et retire le brouillon', async () => {
    const { deps, deleted, log } = fakeDeps();
    expect(await syncDraft(draft('d1'), deps)).toEqual({ kind: 'sent' });
    expect(log).toEqual([
      'start p1',
      'put p1',
      'confirm m-p1-1',
      'start p2',
      'put p2',
      'confirm m-p2-2',
      'create d1 m-p1-1,m-p2-2',
    ]);
    expect(deleted).toEqual(['d1']);
  });

  it('reprend après une coupure sans renvoyer les photos déjà confirmées', async () => {
    let fail = true;
    const { deps, saved } = fakeDeps({
      putFile: jest.fn(async (photo) => {
        if (photo.id === 'p2' && fail) throw new Error('réseau');
        return 200;
      }),
    });
    const first = await syncDraft(draft('d1'), deps);
    expect(first).toEqual({ kind: 'retry', problem: { code: 'NETWORK' } });
    const progress = saved.at(-1)!;
    expect(progress.status).toBe('queued');
    expect(progress.photos.map((p) => p.mediaId)).toEqual(['m-p1-1', null]);

    fail = false;
    expect(await syncDraft(progress, deps)).toEqual({ kind: 'sent' });
    expect(deps.startUpload).toHaveBeenCalledTimes(3);
  });

  it('redemande une URL quand la première a expiré (403)', async () => {
    let calls = 0;
    const { deps } = fakeDeps({ putFile: jest.fn(async () => (++calls === 1 ? 403 : 200)) });
    expect(await syncDraft(draft('d1', { photos: draft('x').photos.slice(0, 1) }), deps)).toEqual({
      kind: 'sent',
    });
    expect(deps.startUpload).toHaveBeenCalledTimes(2);
  });

  it('envoie la même clé d’idempotence et l’UUID du brouillon', async () => {
    const { deps } = fakeDeps();
    await syncDraft(draft('d1'), deps);
    const sent = (deps.createListing as jest.Mock).mock.calls[0][0] as ListingDraft;
    expect(sent.id).toBe('d1');
    expect(sent.idempotencyKey).toBe('key-d1');
  });

  it('marque « à corriger » une annonce refusée, sans la supprimer', async () => {
    const { deps, saved, deleted } = fakeDeps({
      createListing: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'LISTING_PRODUCT_INVALID', status: 422 },
      })),
    });
    expect(await syncDraft(draft('d1'), deps)).toMatchObject({ kind: 'needsFix' });
    expect(saved.at(-1)).toMatchObject({
      status: 'needsFix',
      problemCode: 'LISTING_PRODUCT_INVALID',
    });
    expect(saved.at(-1)!.photos.every((p) => p.mediaId)).toBe(true);
    expect(deleted).toEqual([]);
  });

  it('renverra les photos si le serveur les refuse', async () => {
    const { deps, saved } = fakeDeps({
      confirmUpload: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'MEDIA_INVALID_IMAGE', status: 422 },
      })),
    });
    expect(await syncDraft(draft('d1'), deps)).toMatchObject({ kind: 'needsFix' });
    expect(saved.at(-1)!.photos.map((p) => p.mediaId)).toEqual([null, null]);
  });

  it('considère comme envoyée une annonce déjà créée avec cet UUID', async () => {
    const { deps, deleted } = fakeDeps({
      createListing: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'LISTING_ALREADY_EXISTS', status: 409 },
      })),
    });
    expect(await syncDraft(draft('d1'), deps)).toEqual({ kind: 'sent' });
    expect(deleted).toEqual(['d1']);
  });

  it('garde l’annonce dans la file si le serveur est indisponible', async () => {
    const { deps, saved } = fakeDeps({
      createListing: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'INTERNAL_ERROR', status: 503 },
      })),
    });
    expect(await syncDraft(draft('d1'), deps)).toMatchObject({ kind: 'retry' });
    expect(saved.every((d) => d.status === 'queued')).toBe(true);
  });
});

describe('syncQueue', () => {
  it('envoie la plus ancienne d’abord, ignore les brouillons et s’arrête sur une coupure', async () => {
    const { deps } = fakeDeps({
      createListing: jest.fn(async (d) =>
        d.id === 'b'
          ? { ok: false as const, problem: { code: 'NETWORK' } }
          : { ok: true as const, data: {} },
      ),
    });
    const summary = await syncQueue(
      [
        draft('c', { updatedAt: '2026-12-03T12:00:00Z' }),
        draft('b', { updatedAt: '2026-12-03T11:00:00Z' }),
        draft('a', { updatedAt: '2026-12-03T10:00:00Z' }),
        draft('z', { status: 'draft' }),
      ],
      deps,
    );
    expect(summary).toEqual({ sent: 1, needsFix: 0, pending: 2 });
    expect((deps.createListing as jest.Mock).mock.calls.map(([d]) => d.id)).toEqual(['a', 'b']);
  });

  it('distingue les erreurs passagères des refus', () => {
    expect(isTransient({ code: 'NETWORK' })).toBe(true);
    expect(isTransient({ code: 'TOO_MANY_REQUESTS', status: 429 })).toBe(true);
    expect(isTransient({ code: 'LISTING_REGION_INVALID', status: 422 })).toBe(false);
  });
});
