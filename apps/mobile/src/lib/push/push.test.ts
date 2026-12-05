import * as Notifications from 'expo-notifications';
import {
  disablePush,
  enablePush,
  pushHref,
  pushStatus,
  syncPushRegistration,
  unregisterDevice,
} from './push';

const mockPut = jest.fn();
const mockDelete = jest.fn();
let mockStored: string | null = null;
let mockEnvironment = 'bare';
let mockOs = 'android';

jest.mock('react-native', () => ({
  Platform: {
    get OS() {
      return mockOs;
    },
  },
}));
jest.mock('expo-constants', () => ({
  __esModule: true,
  ExecutionEnvironment: { StoreClient: 'storeClient' },
  default: {
    get executionEnvironment() {
      return mockEnvironment;
    },
  },
}));
jest.mock('expo-notifications', () => ({
  AndroidImportance: { DEFAULT: 3 },
  getPermissionsAsync: jest.fn(),
  requestPermissionsAsync: jest.fn(),
  getDevicePushTokenAsync: jest.fn(),
  setNotificationChannelAsync: jest.fn(async () => null),
}));
jest.mock('@/api/client', () => ({
  api: {
    PUT: (...args: unknown[]) => mockPut(...args),
    DELETE: (...args: unknown[]) => mockDelete(...args),
  },
  call: async (request: () => Promise<{ response: { ok: boolean } }>) => {
    const { response } = await request();
    return response.ok ? { ok: true, data: undefined } : { ok: false, problem: { code: 'X' } };
  },
}));
jest.mock('@/auth/secure-storage', () => ({
  secureValues: {
    getPushEnabled: async () => mockStored,
    setPushEnabled: async (value: boolean) => {
      mockStored = value ? '1' : '0';
    },
  },
}));

const N = Notifications as jest.Mocked<typeof Notifications>;
const ok = { response: { ok: true } };
const ID = '0190a6f2-0000-7000-8000-000000000001';

beforeEach(() => {
  jest.clearAllMocks();
  mockStored = null;
  mockEnvironment = 'bare';
  mockOs = 'android';
  mockPut.mockResolvedValue(ok);
  mockDelete.mockResolvedValue(ok);
  N.getPermissionsAsync.mockResolvedValue({ granted: true } as never);
  N.requestPermissionsAsync.mockResolvedValue({ granted: true } as never);
  N.getDevicePushTokenAsync.mockResolvedValue({ type: 'android', data: 'fcm-token' });
});

describe('pushStatus', () => {
  it("n'est pas disponible dans Expo Go ni sur iPhone (Android seulement, ADR 0013)", async () => {
    mockEnvironment = 'storeClient';
    expect(await pushStatus()).toBe('unsupported');
    mockEnvironment = 'bare';
    mockOs = 'ios';
    expect(await pushStatus()).toBe('unsupported');
  });

  it("dépend du choix de l'utilisateur puis de l'autorisation du téléphone", async () => {
    expect(await pushStatus()).toBe('off');
    mockStored = '1';
    expect(await pushStatus()).toBe('on');
    N.getPermissionsAsync.mockResolvedValue({ granted: false } as never);
    expect(await pushStatus()).toBe('denied');
  });
});

describe('enablePush', () => {
  it("demande l'autorisation, enregistre l'appareil puis retient le choix", async () => {
    expect(await enablePush('Notifications AgriConnect')).toBe('on');
    expect(N.setNotificationChannelAsync).toHaveBeenCalledWith('default', {
      name: 'Notifications AgriConnect',
      importance: 3,
    });
    expect(mockPut).toHaveBeenCalledWith('/api/v1/me/push-devices/current', {
      body: { platform: 'ANDROID', token: 'fcm-token' },
    });
    expect(mockStored).toBe('1');
  });

  it("ne retient rien si l'autorisation est refusée ou si aucun jeton n'existe", async () => {
    N.requestPermissionsAsync.mockResolvedValueOnce({ granted: false } as never);
    expect(await enablePush('x')).toBe('denied');
    N.getDevicePushTokenAsync.mockRejectedValueOnce(new Error('no Firebase'));
    expect(await enablePush('x')).toBe('unsupported');
    expect(mockPut).not.toHaveBeenCalled();
    expect(mockStored).toBeNull();
  });

  it("échoue sans rien retenir si le serveur refuse l'enregistrement", async () => {
    mockPut.mockResolvedValue({ response: { ok: false } });
    await expect(enablePush('x')).rejects.toThrow();
    expect(mockStored).toBeNull();
  });
});

describe('enregistrement et retrait', () => {
  it('réenregistre au démarrage seulement si le push est activé et autorisé', async () => {
    await syncPushRegistration('x');
    expect(mockPut).not.toHaveBeenCalled();
    mockStored = '1';
    await syncPushRegistration('x');
    expect(mockPut).toHaveBeenCalledTimes(1);
  });

  it("désactiver retire l'appareil côté serveur et retient le choix", async () => {
    mockStored = '1';
    await disablePush();
    expect(mockDelete).toHaveBeenCalledWith('/api/v1/me/push-devices/current');
    expect(mockStored).toBe('0');
  });

  it("ne tente aucun retrait là où le push n'existe pas", async () => {
    mockEnvironment = 'storeClient';
    await unregisterDevice();
    expect(mockDelete).not.toHaveBeenCalled();
  });
});

describe('pushHref', () => {
  it("ouvre l'écran du sujet, et seulement avec un identifiant valide", () => {
    expect(pushHref({ subjectType: 'CONVERSATION', subjectId: ID })).toEqual({
      pathname: '/conversations/[id]',
      params: { id: ID },
    });
    expect(pushHref({ subjectType: 'ACCOUNT', subjectId: ID })).toBe('/verification');
    expect(pushHref({ subjectType: 'ORDER', subjectId: '../x' })).toBeNull();
    expect(pushHref({ subjectType: 'UNKNOWN', subjectId: ID })).toBeNull();
    expect(pushHref(undefined)).toBeNull();
  });
});
