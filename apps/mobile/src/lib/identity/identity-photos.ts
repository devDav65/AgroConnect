import {
  IDENTITY_DOCUMENT_CONTENT_TYPE,
  IDENTITY_PHOTO_MAX_SIDE,
  IDENTITY_PHOTO_QUALITY,
  type DocumentTicket,
  type SendVerificationDeps,
} from '@agriconnect/shared';
import { randomUUID } from 'expo-crypto';
import { Directory, File, Paths, UploadType } from 'expo-file-system';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { getNetworkStateAsync } from 'expo-network';
import { api, call } from '@/api/client';

/**
 * Photos de pièce d'identité sur le téléphone : uniquement dans `cache/identity-tmp/`, jamais
 * dans la galerie (pas de `saveToPhotos`), ni dans le cache des requêtes, l'outbox ou SQLite.
 * Ce dossier est vidé après chaque envoi, à l'ouverture de l'écran et au démarrage.
 */

const UPLOAD_TIMEOUT_MS = 180_000;

function tempDirectory(): Directory {
  return new Directory(Paths.cache, 'identity-tmp');
}

/** Supprime toutes les photos temporaires de pièce d'identité. Ne lève jamais. */
export function purgeIdentityPhotos(): void {
  try {
    const directory = tempDirectory();
    if (directory.exists) directory.delete();
  } catch {
    // Rien à faire : le système videra le cache.
  }
}

/** Supprime un fichier seulement s'il est dans le cache de l'application (jamais un original). */
export function deleteIfInAppCache(uri: string): void {
  try {
    if (!uri.startsWith(Paths.cache.uri)) return;
    const file = new File(uri);
    if (file.exists) file.delete();
  } catch {
    // Fichier déjà absent.
  }
}

/** Photo de pièce d'identité réencodée, dans `cache/identity-tmp/`. */
export type IdentityPhoto = { uri: string; width: number; height: number; sizeBytes: number };

export function deleteIdentityPhoto(photo: IdentityPhoto | null): void {
  if (photo) deleteIfInAppCache(photo.uri);
}

export type PickIdentityResult =
  { ok: true; photo: IdentityPhoto } | { ok: false; reason: 'canceled' | 'denied' };

/**
 * Appareil photo ou galerie, puis photo réduite (1280 px) et réencodée en JPEG 0,7, ce qui retire
 * les métadonnées EXIF (dont le GPS). La copie du sélecteur est aussitôt supprimée.
 */
export async function pickIdentityPhoto(source: 'camera' | 'library'): Promise<PickIdentityResult> {
  const permission =
    source === 'camera'
      ? await ImagePicker.requestCameraPermissionsAsync()
      : await ImagePicker.requestMediaLibraryPermissionsAsync();
  if (!permission.granted) return { ok: false, reason: 'denied' };
  const options: ImagePicker.ImagePickerOptions = {
    mediaTypes: ['images'],
    quality: 1,
    exif: false,
    base64: false,
    allowsMultipleSelection: false,
  };
  const result =
    source === 'camera'
      ? await ImagePicker.launchCameraAsync(options)
      : await ImagePicker.launchImageLibraryAsync(options);
  const asset = result.canceled ? undefined : result.assets[0];
  if (!asset) return { ok: false, reason: 'canceled' };
  try {
    return { ok: true, photo: await reencode(asset) };
  } finally {
    deleteIfInAppCache(asset.uri);
  }
}

async function reencode(asset: { uri: string; width: number; height: number }) {
  const context = ImageManipulator.manipulate(asset.uri);
  if (Math.max(asset.width, asset.height) > IDENTITY_PHOTO_MAX_SIDE) {
    context.resize(
      asset.width >= asset.height
        ? { width: IDENTITY_PHOTO_MAX_SIDE }
        : { height: IDENTITY_PHOTO_MAX_SIDE },
    );
  }
  const image = await context.renderAsync();
  const saved = await image.saveAsync({
    compress: IDENTITY_PHOTO_QUALITY,
    format: SaveFormat.JPEG,
  });
  context.release();
  image.release();

  const directory = tempDirectory();
  if (!directory.exists) directory.create({ intermediates: true });
  const file = new File(directory, `${randomUUID()}.jpg`);
  new File(saved.uri).moveSync(file);
  return { uri: file.uri, width: saved.width, height: saved.height, sizeBytes: file.size };
}

/** Dépendances réelles de `sendVerification`. */
export const identityDeps: SendVerificationDeps<IdentityPhoto, unknown> = {
  isOnline: async () => {
    const state = await getNetworkStateAsync();
    return state.isConnected !== false && state.isInternetReachable !== false;
  },
  startUpload: async (photo) => {
    const result = await call(() =>
      api.POST('/api/v1/me/verification/documents', {
        body: { contentType: IDENTITY_DOCUMENT_CONTENT_TYPE, sizeBytes: photo.sizeBytes },
      }),
    );
    if (!result.ok) return result;
    const { documentId, uploadUrl, headers } = result.data;
    if (!documentId || !uploadUrl) return { ok: false, problem: { code: 'UNKNOWN' } };
    const ticket: DocumentTicket = { documentId, uploadUrl, headers: headers ?? {} };
    return { ok: true, data: ticket };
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
    const timer = setTimeout(() => task.cancel(), UPLOAD_TIMEOUT_MS);
    try {
      return (await task.uploadAsync()).status;
    } finally {
      clearTimeout(timer);
      task.release();
    }
  },
  submit: (frontDocumentId, backDocumentId, consent) =>
    call(() =>
      api.POST('/api/v1/me/verification', {
        body: { frontDocumentId, ...(backDocumentId ? { backDocumentId } : {}), consent },
      }),
    ),
  purge: purgeIdentityPhotos,
};
