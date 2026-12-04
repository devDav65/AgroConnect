import {
  IDENTITY_DOCUMENT_CONTENT_TYPE,
  IDENTITY_DOCUMENT_MAX_BYTES,
  IDENTITY_PHOTO_MAX_SIDE,
  IDENTITY_PHOTO_QUALITY,
  type DocumentTicket,
  type SendVerificationDeps,
} from '@agriconnect/shared';
import { callBff } from './client-api';

/**
 * Pièce d'identité dans le navigateur (lot 10c, décision D1-A) : la photo choisie est réduite
 * (1280 px) et réencodée en JPEG dans un canvas — ce qui retire toutes les métadonnées EXIF, dont
 * la position GPS — puis envoyée directement au bucket privé par l'URL pré-signée. Elle ne vit
 * qu'en mémoire : rien n'est écrit dans le stockage du navigateur.
 */

export type IdentityBlob = { blob: Blob; width: number; height: number; sizeBytes: number };

/** Fichier source accepté : une image de taille raisonnable (le réencodage la réduira). */
export const IDENTITY_SOURCE_MAX_BYTES = 25 * 1024 * 1024;

/** Dimensions après réduction : le côté le plus long ne dépasse pas `max`. */
export function scaledSize(width: number, height: number, max = IDENTITY_PHOTO_MAX_SIDE) {
  const longest = Math.max(width, height);
  if (longest <= max) return { width, height };
  const ratio = max / longest;
  return { width: Math.round(width * ratio), height: Math.round(height * ratio) };
}

export class IdentityPhotoError extends Error {
  constructor(readonly code: 'MEDIA_TYPE_NOT_ALLOWED' | 'MEDIA_TOO_LARGE' | 'MEDIA_INVALID_IMAGE') {
    super(code);
  }
}

export async function reencodeIdentityPhoto(file: File): Promise<IdentityBlob> {
  if (!file.type.startsWith('image/')) throw new IdentityPhotoError('MEDIA_TYPE_NOT_ALLOWED');
  if (file.size > IDENTITY_SOURCE_MAX_BYTES) throw new IdentityPhotoError('MEDIA_TOO_LARGE');
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    throw new IdentityPhotoError('MEDIA_INVALID_IMAGE');
  }
  try {
    const { width, height } = scaledSize(bitmap.width, bitmap.height);
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext('2d');
    if (!context) throw new IdentityPhotoError('MEDIA_INVALID_IMAGE');
    context.drawImage(bitmap, 0, 0, width, height);
    const blob = await new Promise<Blob | null>((resolve) =>
      canvas.toBlob(resolve, IDENTITY_DOCUMENT_CONTENT_TYPE, IDENTITY_PHOTO_QUALITY),
    );
    canvas.width = 0;
    canvas.height = 0;
    if (!blob) throw new IdentityPhotoError('MEDIA_INVALID_IMAGE');
    if (blob.size > IDENTITY_DOCUMENT_MAX_BYTES) throw new IdentityPhotoError('MEDIA_TOO_LARGE');
    return { blob, width, height, sizeBytes: blob.size };
  } finally {
    bitmap.close();
  }
}

/** Dépendances réelles de `sendVerification` dans le navigateur. */
export const browserIdentityDeps: SendVerificationDeps<IdentityBlob, unknown> = {
  isOnline: async () => typeof navigator === 'undefined' || navigator.onLine !== false,
  startUpload: (photo) =>
    callBff<DocumentTicket>('/api/me/verification/documents', 'POST', {
      sizeBytes: photo.sizeBytes,
    }),
  putFile: async (photo, ticket) => {
    // Seul Content-Type compte (signé) ; la longueur est fixée par le navigateur.
    const headers = Object.fromEntries(
      Object.entries(ticket.headers).filter(([name]) => name.toLowerCase() === 'content-type'),
    );
    const response = await fetch(ticket.uploadUrl, {
      method: 'PUT',
      body: photo.blob,
      headers,
      credentials: 'omit',
      referrerPolicy: 'no-referrer',
      cache: 'no-store',
    });
    return response.status;
  },
  submit: (frontDocumentId, backDocumentId, consent) =>
    callBff('/api/me/verification', 'POST', {
      frontDocumentId,
      ...(backDocumentId ? { backDocumentId } : {}),
      consent,
    }),
  // Rien sur le disque : les photos ne vivent qu'en mémoire (l'écran les oublie après l'envoi).
  purge: () => {},
};
