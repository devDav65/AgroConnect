import {
  sendVerification,
  type IdentityPhoto,
  type SendVerificationDeps,
} from './send-verification';

const front: IdentityPhoto = {
  uri: 'file:///cache/identity-tmp/a.jpg',
  width: 1280,
  height: 800,
  sizeBytes: 1000,
};
const back: IdentityPhoto = {
  uri: 'file:///cache/identity-tmp/b.jpg',
  width: 1280,
  height: 800,
  sizeBytes: 900,
};

function deps(overrides: Partial<SendVerificationDeps<string>> = {}) {
  let n = 0;
  const d: SendVerificationDeps<string> = {
    isOnline: jest.fn(async () => true),
    startUpload: jest.fn(async () => {
      n += 1;
      return {
        ok: true as const,
        data: { documentId: `doc-${n}`, uploadUrl: `https://s3/${n}`, headers: {} },
      };
    }),
    putFile: jest.fn(async () => 200),
    submit: jest.fn(async () => ({ ok: true as const, data: 'PENDING' })),
    purge: jest.fn(),
    ...overrides,
  };
  return d;
}

describe('sendVerification', () => {
  it('uploads front and back to the presigned URLs, submits with consent, then deletes the photos', async () => {
    const d = deps();
    const result = await sendVerification({ front, back, consent: true }, d);
    expect(result).toEqual({ ok: true, data: 'PENDING' });
    expect(d.putFile).toHaveBeenNthCalledWith(
      1,
      front,
      expect.objectContaining({ uploadUrl: 'https://s3/1' }),
    );
    expect(d.putFile).toHaveBeenNthCalledWith(
      2,
      back,
      expect.objectContaining({ uploadUrl: 'https://s3/2' }),
    );
    expect(d.submit).toHaveBeenCalledWith('doc-1', 'doc-2', true);
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('sends without a back side', async () => {
    const d = deps();
    await sendVerification({ front, back: null, consent: true }, d);
    expect(d.startUpload).toHaveBeenCalledTimes(1);
    expect(d.submit).toHaveBeenCalledWith('doc-1', null, true);
  });

  it('sends nothing without consent, and still deletes the photos', async () => {
    const d = deps();
    const result = await sendVerification({ front, back, consent: false }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'VERIFICATION_CONSENT_REQUIRED' } });
    expect(d.startUpload).not.toHaveBeenCalled();
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('offline: no request, no queue, photos deleted', async () => {
    const d = deps({ isOnline: jest.fn(async () => false) });
    const result = await sendVerification({ front, back, consent: true }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'OFFLINE' } });
    expect(d.startUpload).not.toHaveBeenCalled();
    expect(d.submit).not.toHaveBeenCalled();
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('stops when the storage refuses the upload, and deletes the photos', async () => {
    const d = deps({ putFile: jest.fn(async () => 403) });
    const result = await sendVerification({ front, back, consent: true }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'MEDIA_NOT_UPLOADED' } });
    expect(d.submit).not.toHaveBeenCalled();
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('returns the API problem when the upload URL is refused', async () => {
    const d = deps({
      startUpload: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'TOO_MANY_REQUESTS', status: 429 },
      })),
    });
    const result = await sendVerification({ front, back: null, consent: true }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'TOO_MANY_REQUESTS', status: 429 } });
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('turns a connection loss during the upload into NETWORK, and deletes the photos', async () => {
    const d = deps({
      putFile: jest.fn(async () => {
        throw new Error('offline');
      }),
    });
    const result = await sendVerification({ front, back: null, consent: true }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'NETWORK' } });
    expect(d.purge).toHaveBeenCalledTimes(1);
  });

  it('deletes the photos even when the request itself is refused', async () => {
    const d = deps({
      submit: jest.fn(async () => ({
        ok: false as const,
        problem: { code: 'VERIFICATION_ALREADY_PENDING' },
      })),
    });
    const result = await sendVerification({ front, back: null, consent: true }, d);
    expect(result).toEqual({ ok: false, problem: { code: 'VERIFICATION_ALREADY_PENDING' } });
    expect(d.purge).toHaveBeenCalledTimes(1);
  });
});
