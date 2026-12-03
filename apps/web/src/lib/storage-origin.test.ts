import { describe, expect, it } from 'vitest';
import { storageOrigin } from './storage-origin';

describe('storageOrigin', () => {
  it("préfère l'URL publique et ne garde que l'origine", () => {
    expect(
      storageOrigin({
        S3_PUBLIC_ENDPOINT: 'https://media.example.tg/bucket',
        S3_ENDPOINT: 'http://s3:8333',
      }),
    ).toBe('https://media.example.tg');
    expect(storageOrigin({ S3_PUBLIC_ENDPOINT: '', S3_ENDPOINT: 'http://localhost:8333' })).toBe(
      'http://localhost:8333',
    );
  });

  it('refuse une valeur absente ou douteuse', () => {
    expect(storageOrigin({})).toBeNull();
    expect(storageOrigin({ S3_ENDPOINT: 'javascript:alert(1)' })).toBeNull();
    expect(storageOrigin({ S3_ENDPOINT: 'http://x; script-src *' })).toBeNull();
  });
});
