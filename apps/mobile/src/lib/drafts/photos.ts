import { randomUUID } from 'expo-crypto';
import { File } from 'expo-file-system';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import type { DraftPhoto } from './draft';
import { draftPhotoDirectory } from './draft-store';

/** Côté le plus long envoyé au serveur, et qualité JPEG (CLAUDE.md §4.5). */
export const PHOTO_MAX_SIDE = 1280;
export const PHOTO_QUALITY = 0.7;

export type PickResult =
  | { ok: true; assets: { uri: string; width: number; height: number }[] }
  | { ok: false; reason: 'canceled' | 'denied' };

/** Appareil photo ou galerie ; la permission est demandée au moment du choix. */
export async function pickPhotos(source: 'camera' | 'library', limit: number): Promise<PickResult> {
  const permission =
    source === 'camera'
      ? await ImagePicker.requestCameraPermissionsAsync()
      : await ImagePicker.requestMediaLibraryPermissionsAsync();
  if (!permission.granted) return { ok: false, reason: 'denied' };
  const options: ImagePicker.ImagePickerOptions = {
    mediaTypes: ['images'],
    quality: 1,
    exif: false,
  };
  const result =
    source === 'camera'
      ? await ImagePicker.launchCameraAsync(options)
      : await ImagePicker.launchImageLibraryAsync({
          ...options,
          allowsMultipleSelection: limit > 1,
          selectionLimit: limit,
          orderedSelection: true,
        });
  if (result.canceled) return { ok: false, reason: 'canceled' };
  return { ok: true, assets: result.assets.slice(0, limit) };
}

/**
 * Réduit la photo (1280 px), la réencode en JPEG 0,7 — ce qui retire les métadonnées EXIF, dont la
 * position GPS — puis la range dans le dossier du brouillon (la copie du sélecteur est temporaire).
 */
export async function preparePhoto(
  asset: { uri: string; width: number; height: number },
  draftId: string,
): Promise<DraftPhoto> {
  const context = ImageManipulator.manipulate(asset.uri);
  if (Math.max(asset.width, asset.height) > PHOTO_MAX_SIDE) {
    context.resize(
      asset.width >= asset.height ? { width: PHOTO_MAX_SIDE } : { height: PHOTO_MAX_SIDE },
    );
  }
  const image = await context.renderAsync();
  const saved = await image.saveAsync({ compress: PHOTO_QUALITY, format: SaveFormat.JPEG });
  context.release();
  image.release();

  const id = randomUUID();
  const directory = draftPhotoDirectory(draftId);
  if (!directory) throw new Error('Dossier des brouillons indisponible');
  const file = new File(directory, `${id}.jpg`);
  new File(saved.uri).moveSync(file);
  return {
    id,
    uri: file.uri,
    width: saved.width,
    height: saved.height,
    sizeBytes: file.size,
    mediaId: null,
  };
}

/** Supprime le fichier local d'une photo retirée du brouillon. */
export function deletePhotoFile(photo: DraftPhoto): void {
  const file = new File(photo.uri);
  if (file.exists) file.delete();
}
