import {
  createTokenManager,
  NetworkError,
  type RefreshResult,
  type TokenPair,
  type TokenStore,
} from './token-manager';

const API = 'http://api.test';
const OLD: TokenPair = { accessToken: 'access-1', refreshToken: 'refresh-1' };
const NEW: TokenPair = { accessToken: 'access-2', refreshToken: 'refresh-2' };

/** Stockage en mémoire qui journalise les écritures (pour vérifier l'ordre des opérations). */
function memoryStore(
  initial: TokenPair | null,
  log: string[],
): TokenStore & { value: TokenPair | null } {
  return {
    value: initial,
    async load() {
      return this.value;
    },
    async save(tokens) {
      await Promise.resolve();
      log.push(`save:${tokens.refreshToken}`);
      this.value = tokens;
    },
    async clear() {
      log.push('clear');
      this.value = null;
    },
  };
}

/** Serveur simulé : 200 si le bon access token est présenté, 401 sinon. */
function server(validToken: () => string, log: string[]) {
  return jest.fn(async (request: Request) => {
    const auth = request.headers.get('Authorization');
    log.push(`fetch:${new URL(request.url).pathname}:${auth ?? 'none'}`);
    if (auth === `Bearer ${validToken()}`) {
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    }
    return new Response(JSON.stringify({ code: 'UNAUTHENTICATED' }), { status: 401 });
  });
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((r) => (resolve = r));
  return { promise, resolve };
}

describe('token manager', () => {
  it('two simultaneous 401 trigger a single refresh, then both requests are replayed', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    let valid = 'access-2'; // le serveur n'accepte déjà plus access-1
    const gate = deferred<RefreshResult>();
    const refresh = jest.fn(() => {
      log.push('refresh');
      return gate.promise;
    });
    const fetch = server(() => valid, log);
    const manager = createTokenManager({ store, refresh, onSessionExpired: jest.fn(), fetch });

    const first = manager.authFetch(new Request(`${API}/api/v1/me`));
    const second = manager.authFetch(new Request(`${API}/api/v1/me/sessions`));
    // Laisse les deux requêtes recevoir leur 401 avant de terminer le rafraîchissement.
    await new Promise((r) => setTimeout(r, 0));
    gate.resolve({ ok: true, tokens: NEW });

    const responses = await Promise.all([first, second]);
    expect(responses.map((r) => r.status)).toEqual([200, 200]);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(refresh).toHaveBeenCalledWith('refresh-1');
    expect(store.value).toEqual(NEW);
    valid = 'unused';
  });

  it('saves the new tokens before any request is replayed or sent', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    const refresh = jest.fn(async (): Promise<RefreshResult> => {
      log.push('refresh');
      return { ok: true, tokens: NEW };
    });
    const manager = createTokenManager({
      store,
      refresh,
      onSessionExpired: jest.fn(),
      fetch: server(() => 'access-2', log),
    });

    await manager.authFetch(new Request(`${API}/api/v1/me`));

    expect(log).toEqual([
      'fetch:/api/v1/me:Bearer access-1',
      'refresh',
      'save:refresh-2',
      'fetch:/api/v1/me:Bearer access-2',
    ]);
  });

  it('a request started during a refresh waits for it and uses the new token', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    const gate = deferred<RefreshResult>();
    const manager = createTokenManager({
      store,
      refresh: () => gate.promise,
      onSessionExpired: jest.fn(),
      fetch: server(() => 'access-2', log),
    });

    const first = manager.authFetch(new Request(`${API}/api/v1/me`));
    await new Promise((r) => setTimeout(r, 0));
    const late = manager.authFetch(new Request(`${API}/api/v1/me/sessions`));
    gate.resolve({ ok: true, tokens: NEW });
    await Promise.all([first, late]);

    expect(log.filter((l) => l.includes('sessions'))).toEqual([
      'fetch:/api/v1/me/sessions:Bearer access-2',
    ]);
  });

  it('refreshes before sending when the access token is known to be expired', async () => {
    const log: string[] = [];
    const store = memoryStore({ ...OLD, accessTokenExpiresAt: '2026-12-03T10:00:00Z' }, log);
    const refresh = jest.fn(async (): Promise<RefreshResult> => ({ ok: true, tokens: NEW }));
    const manager = createTokenManager({
      store,
      refresh,
      onSessionExpired: jest.fn(),
      fetch: server(() => 'access-2', log),
      now: () => Date.parse('2026-12-03T10:00:05Z'),
    });

    const response = await manager.authFetch(new Request(`${API}/api/v1/me`));

    expect(response.status).toBe(200);
    expect(log).toEqual(['save:refresh-2', 'fetch:/api/v1/me:Bearer access-2']);
  });

  it('refresh rejected (revoked family) → tokens cleared and session expired', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    const onSessionExpired = jest.fn();
    const manager = createTokenManager({
      store,
      refresh: async () => ({ ok: false, kind: 'rejected' }),
      onSessionExpired,
      fetch: server(() => 'nothing-valid', log),
    });

    const [a, b] = await Promise.all([
      manager.authFetch(new Request(`${API}/api/v1/me`)),
      manager.authFetch(new Request(`${API}/api/v1/me/sessions`)),
    ]);

    expect([a.status, b.status]).toEqual([401, 401]);
    expect(onSessionExpired).toHaveBeenCalledTimes(1);
    expect(store.value).toBeNull();
    expect(await manager.getTokens()).toBeNull();
  });

  it('refresh failing on the network keeps the session and reports a network error', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    const onSessionExpired = jest.fn();
    const manager = createTokenManager({
      store,
      refresh: async () => ({ ok: false, kind: 'network' }),
      onSessionExpired,
      fetch: server(() => 'access-2', log),
    });

    await expect(manager.authFetch(new Request(`${API}/api/v1/me`))).rejects.toBeInstanceOf(
      NetworkError,
    );
    expect(onSessionExpired).not.toHaveBeenCalled();
    expect(store.value).toEqual(OLD);
  });

  it('a 401 from a public endpoint (wrong password) never triggers a refresh', async () => {
    const log: string[] = [];
    const refresh = jest.fn();
    const manager = createTokenManager({
      store: memoryStore(OLD, log),
      refresh,
      onSessionExpired: jest.fn(),
      fetch: server(() => 'access-1', log),
    });

    const response = await manager.authFetch(
      new Request(`${API}/api/v1/auth/login`, { method: 'POST', body: '{}' }),
    );

    expect(response.status).toBe(401);
    expect(refresh).not.toHaveBeenCalled();
    expect(log).toEqual(['fetch:/api/v1/auth/login:none']);
  });

  it('a 401 after another call already refreshed is replayed without a second refresh', async () => {
    const log: string[] = [];
    const store = memoryStore(OLD, log);
    const refresh = jest.fn();
    const manager = createTokenManager({
      store,
      refresh,
      onSessionExpired: jest.fn(),
      fetch: jest.fn(async (request: Request) => {
        // Pendant que la requête est en route, une autre a obtenu une nouvelle paire.
        await manager.setTokens(NEW);
        return request.headers.get('Authorization') === 'Bearer access-2'
          ? new Response('{}', { status: 200 })
          : new Response('{}', { status: 401 });
      }),
    });

    const response = await manager.authFetch(new Request(`${API}/api/v1/me`));

    expect(response.status).toBe(200);
    expect(refresh).not.toHaveBeenCalled();
  });

  it('a timeout becomes a network error', async () => {
    const manager = createTokenManager({
      store: memoryStore(OLD, []),
      refresh: jest.fn(),
      onSessionExpired: jest.fn(),
      timeoutMs: 10,
      fetch: (request) =>
        new Promise((_, reject) =>
          request.signal.addEventListener('abort', () => reject(new Error('aborted'))),
        ),
    });

    await expect(manager.authFetch(new Request(`${API}/api/v1/me`))).rejects.toBeInstanceOf(
      NetworkError,
    );
  });
});
