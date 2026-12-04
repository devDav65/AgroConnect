import { shouldPersist } from './query-client';

// Hissé par Jest avant l'import.
jest.mock('expo-sqlite/kv-store', () => ({
  __esModule: true,
  default: { getItem: jest.fn(), setItem: jest.fn(), removeItem: jest.fn() },
}));

const ok = (queryKey: unknown[]) => ({ queryKey, state: { status: 'success' } }) as never;

describe('shouldPersist', () => {
  it('persiste le catalogue, le profil, les recherches et mes annonces', () => {
    expect(shouldPersist(ok(['catalog']))).toBe(true);
    expect(shouldPersist(ok(['me']))).toBe(true);
    expect(shouldPersist(ok(['my-listings', 'ALL']))).toBe(true);
    expect(shouldPersist(ok(['listings', 'search', { near: null }]))).toBe(true);
  });

  it("n'écrit ni une recherche avec position, ni les sessions, ni une requête en échec", () => {
    expect(
      shouldPersist(ok(['listings', 'search', { near: { latitude: 6.1, longitude: 1.2 } }])),
    ).toBe(false);
    expect(shouldPersist(ok(['sessions']))).toBe(false);
    expect(shouldPersist({ queryKey: ['catalog'], state: { status: 'error' } } as never)).toBe(
      false,
    );
  });

  it("ne persiste jamais la vérification d'identité ni les données de modération", () => {
    expect(shouldPersist(ok(['moderation', 'verification']))).toBe(false);
    expect(shouldPersist(ok(['moderation', 'ratings', 'u1']))).toBe(false);
    expect(shouldPersist(ok(['moderation', 'disputes']))).toBe(false);
  });
});
