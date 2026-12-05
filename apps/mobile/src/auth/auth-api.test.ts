/**
 * `deviceId` (ADR 0004) : généré une fois, conservé dans le stockage sécurisé et envoyé à
 * l'inscription, à la connexion et au rafraîchissement.
 */
const mockSecureStore = new Map<string, string>();

jest.mock('expo-secure-store', () => ({
  AFTER_FIRST_UNLOCK_THIS_DEVICE_ONLY: 'afterFirstUnlockThisDeviceOnly',
  getItemAsync: jest.fn(async (key: string) => mockSecureStore.get(key) ?? null),
  setItemAsync: jest.fn(async (key: string, value: string) => void mockSecureStore.set(key, value)),
  deleteItemAsync: jest.fn(async (key: string) => void mockSecureStore.delete(key)),
}));

let mockUuidCounter = 0;
jest.mock('expo-crypto', () => ({
  randomUUID: jest.fn(() => `0193a5e2-7c1d-7b3e-9f20-00000000000${++mockUuidCounter}`),
}));

jest.mock('expo-device', () => ({ manufacturer: 'TECNO', modelName: 'Spark 10' }));

type Call = { path: string; body: Record<string, unknown> | null };
const calls: Call[] = [];

function tokenBody(n: number) {
  return {
    accessToken: `access-${n}`,
    refreshToken: `refresh-${n}`,
    accessTokenExpiresAt: '2999-01-01T00:00:00Z',
  };
}

beforeEach(() => {
  mockSecureStore.clear();
  calls.length = 0;
  mockUuidCounter = 0;
  jest.resetModules();
  globalThis.fetch = jest.fn(async (input: RequestInfo | URL) => {
    const request = input as Request;
    const path = new URL(request.url).pathname;
    const text = await request.text();
    calls.push({ path, body: text ? JSON.parse(text) : null });
    if (path === '/api/v1/me' && request.headers.get('Authorization') === 'Bearer access-1') {
      return new Response(JSON.stringify({ code: 'UNAUTHENTICATED' }), { status: 401 });
    }
    if (path === '/api/v1/me') return new Response('{}', { status: 200 });
    return new Response(JSON.stringify(tokenBody(calls.length)), {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    });
  }) as typeof fetch;
});

/* eslint-disable @typescript-eslint/no-require-imports -- jest.resetModules() + require() simule
   un nouveau lancement de l'application ; import() exigerait --experimental-vm-modules. */
async function load() {
  return {
    authApi: require('./auth-api') as typeof import('./auth-api'),
    client: require('@/api/client') as typeof import('@/api/client'),
    deviceIdModule: require('./device-id') as typeof import('./device-id'),
  };
}
/* eslint-enable @typescript-eslint/no-require-imports */

const DEVICE_ID = '0193a5e2-7c1d-7b3e-9f20-000000000001';

it('sends the deviceId and device name at registration', async () => {
  const { authApi } = await load();
  await authApi.register({
    displayName: 'Ama',
    phone: '+22890123456',
    password: 'igname-de-kara',
    otp: '123456',
    roles: ['PRODUCER'],
  });
  expect(calls[0]).toMatchObject({
    path: '/api/v1/auth/register',
    body: { deviceId: DEVICE_ID, deviceName: 'TECNO Spark 10', acceptTerms: true },
  });
});

it('sends the same deviceId at login and at refresh', async () => {
  const { authApi, client } = await load();
  const result = await authApi.login('+22890123456', 'igname-de-kara');
  expect(result.ok).toBe(true);

  // access-1 est refusé par /me : le client rafraîchit puis rejoue.
  const me = await client.call(() => client.api.GET('/api/v1/me'));
  expect(me.ok).toBe(true);

  const login = calls.find((c) => c.path === '/api/v1/auth/login');
  const refresh = calls.find((c) => c.path === '/api/v1/auth/refresh');
  expect(login?.body).toMatchObject({ deviceId: DEVICE_ID });
  expect(refresh?.body).toEqual({ refreshToken: 'refresh-1', deviceId: DEVICE_ID });
});

it('keeps the deviceId from one launch to the next', async () => {
  const first = await (await load()).deviceIdModule.getDeviceId();
  jest.resetModules();
  const second = await (await load()).deviceIdModule.getDeviceId();
  expect(second).toBe(first);
  expect(mockSecureStore.get('device_id')).toBe(first);
});

it('keeps tokens in the secure store only', async () => {
  const { authApi } = await load();
  await authApi.login('+22890123456', 'igname-de-kara');
  expect(JSON.parse(mockSecureStore.get('auth_tokens') ?? '{}')).toMatchObject({
    refreshToken: 'refresh-1',
  });
  await authApi.logout();
  expect(mockSecureStore.has('auth_tokens')).toBe(false);
});

it('removes this device from push before revoking the session at logout (ADR 0013)', async () => {
  jest.doMock('@/lib/push/push-device', () => ({
    unregisterDevice: jest.fn(async () => void calls.push({ path: 'push:unregister', body: null })),
  }));
  const { authApi } = await load();
  await authApi.login('+22890123456', 'igname-de-kara');
  await authApi.logout();
  const paths = calls.map((c) => c.path);
  expect(paths.indexOf('push:unregister')).toBeGreaterThan(-1);
  expect(paths.indexOf('push:unregister')).toBeLessThan(paths.indexOf('/api/v1/auth/logout'));
  jest.dontMock('@/lib/push/push-device');
});
