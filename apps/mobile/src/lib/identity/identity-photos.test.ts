import * as ImagePicker from 'expo-image-picker';
import { deleteIfInAppCache, pickIdentityPhoto, purgeIdentityPhotos } from './identity-photos';

const CACHE = 'file:///data/app/cache/';
const mockDeleted: string[] = [];
const mockMoves: { from: string; to: string }[] = [];
let mockDirExists = true;

jest.mock('expo-file-system', () => {
  class Directory {
    uri: string;
    constructor(...parts: ({ uri: string } | string)[]) {
      this.uri = parts.map((p) => (typeof p === 'string' ? p : p.uri.replace(/\/$/, ''))).join('/');
    }
    get exists() {
      return mockDirExists;
    }
    create() {}
    delete() {
      mockDeleted.push(this.uri);
    }
  }
  class File {
    uri: string;
    size = 4321;
    constructor(...parts: ({ uri: string } | string)[]) {
      this.uri = parts.map((p) => (typeof p === 'string' ? p : p.uri.replace(/\/$/, ''))).join('/');
    }
    get exists() {
      return true;
    }
    delete() {
      mockDeleted.push(this.uri);
    }
    moveSync(target: { uri: string }) {
      mockMoves.push({ from: this.uri, to: target.uri });
    }
  }
  return { Directory, File, Paths: { cache: { uri: 'file:///data/app/cache/' } }, UploadType: {} };
});
jest.mock('expo-crypto', () => ({ randomUUID: () => 'uuid-1' }));
jest.mock('expo-network', () => ({ getNetworkStateAsync: jest.fn() }));
jest.mock('@/api/client', () => ({ api: {}, call: jest.fn() }));
jest.mock('expo-image-manipulator', () => ({
  SaveFormat: { JPEG: 'jpeg' },
  ImageManipulator: {
    manipulate: () => ({
      resize: jest.fn(),
      release: jest.fn(),
      renderAsync: async () => ({
        release: jest.fn(),
        saveAsync: async (options: unknown) => {
          mockSaveOptions.push(options);
          return {
            uri: 'file:///data/app/cache/ImageManipulator/out.jpg',
            width: 1280,
            height: 853,
          };
        },
      }),
    }),
  },
}));
const mockSaveOptions: unknown[] = [];
jest.mock('expo-image-picker', () => ({
  requestCameraPermissionsAsync: jest.fn(async () => ({ granted: true })),
  requestMediaLibraryPermissionsAsync: jest.fn(async () => ({ granted: true })),
  launchCameraAsync: jest.fn(),
  launchImageLibraryAsync: jest.fn(),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockDeleted.length = 0;
  mockMoves.length = 0;
  mockSaveOptions.length = 0;
  mockDirExists = true;
});

describe('identity photos', () => {
  it('re-encodes the camera photo into the temporary folder and deletes the picker copy', async () => {
    jest.mocked(ImagePicker.launchCameraAsync).mockResolvedValue({
      canceled: false,
      assets: [{ uri: `${CACHE}ImagePicker/raw.jpg`, width: 4000, height: 3000 }],
    } as ImagePicker.ImagePickerResult);
    const result = await pickIdentityPhoto('camera');
    expect(result).toEqual({
      ok: true,
      photo: { uri: `${CACHE}identity-tmp/uuid-1.jpg`, width: 1280, height: 853, sizeBytes: 4321 },
    });
    expect(mockSaveOptions).toEqual([{ compress: 0.7, format: 'jpeg' }]);
    expect(mockMoves).toEqual([
      { from: `${CACHE}ImageManipulator/out.jpg`, to: `${CACHE}identity-tmp/uuid-1.jpg` },
    ]);
    expect(mockDeleted).toEqual([`${CACHE}ImagePicker/raw.jpg`]);
    const options = jest.mocked(ImagePicker.launchCameraAsync).mock.calls[0]?.[0];
    expect(options).toMatchObject({ exif: false, base64: false });
    expect(options).not.toHaveProperty('saveToPhotos');
  });

  it('never deletes a file outside the app cache (original in the gallery)', () => {
    deleteIfInAppCache('content://media/external/images/1');
    deleteIfInAppCache('file:///storage/emulated/0/DCIM/photo.jpg');
    expect(mockDeleted).toEqual([]);
  });

  it('stops when the permission is refused', async () => {
    jest.mocked(ImagePicker.requestCameraPermissionsAsync).mockResolvedValueOnce({
      granted: false,
    } as ImagePicker.CameraPermissionResponse);
    expect(await pickIdentityPhoto('camera')).toEqual({ ok: false, reason: 'denied' });
    expect(ImagePicker.launchCameraAsync).not.toHaveBeenCalled();
  });

  it('purges the whole temporary folder', () => {
    purgeIdentityPhotos();
    expect(mockDeleted).toEqual([`${CACHE}identity-tmp`]);
  });
});
