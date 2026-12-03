import type { components } from '@agriconnect/api-client';
import {
  listingAvailabilitySchema,
  listingDescriptionSchema,
  listingPhotosSchema,
  listingPlaceSchema,
  listingProductSchema,
  listingQuantitySchema,
  todayIso,
} from '@agriconnect/shared';
import type { GeoPoint } from '@/lib/search-filters';

type ListingFields = components['schemas']['ListingFields'];

/** Photo préparée sur le téléphone (compressée, sans métadonnées), copiée dans le dossier de l'app. */
export type DraftPhoto = {
  id: string;
  uri: string;
  width: number;
  height: number;
  sizeBytes: number;
  /** Renseigné une fois la photo envoyée et confirmée par le serveur. */
  mediaId: string | null;
};

/**
 * `draft` : en cours de saisie ; `queued` : prête, en attente d'envoi (outbox) ; `needsFix` : refusée
 * par le serveur, à corriger par le vendeur.
 */
export type DraftStatus = 'draft' | 'queued' | 'needsFix';

/** Annonce préparée sur le téléphone, y compris hors ligne. Les montants restent en texte saisi. */
export type ListingDraft = {
  /** UUID de la future annonce, envoyé au serveur (création hors ligne). */
  id: string;
  /** Clé d'idempotence stable : un renvoi ne crée jamais de doublon. */
  idempotencyKey: string;
  ownerId: string;
  status: DraftStatus;
  problemCode: string | null;
  categoryCode: string;
  productCode: string;
  quantity: string;
  unitCode: string;
  priceXof: string;
  negotiable: boolean;
  availableFrom: string;
  availableUntil: string | null;
  regionCode: string;
  locality: string;
  location: GeoPoint | null;
  photos: DraftPhoto[];
  description: string;
  createdAt: string;
  updatedAt: string;
};

export const DRAFT_STEPS = [
  'product',
  'quantity',
  'availability',
  'place',
  'photos',
  'review',
] as const;
export type DraftStep = (typeof DRAFT_STEPS)[number];

export function newDraft(
  ids: { id: string; idempotencyKey: string; ownerId: string },
  now = new Date(),
) {
  const timestamp = now.toISOString();
  return {
    ...ids,
    status: 'draft',
    problemCode: null,
    categoryCode: '',
    productCode: '',
    quantity: '',
    unitCode: '',
    priceXof: '',
    negotiable: true,
    availableFrom: todayIso(now),
    availableUntil: null,
    regionCode: '',
    locality: '',
    location: null,
    photos: [],
    description: '',
    createdAt: timestamp,
    updatedAt: timestamp,
  } satisfies ListingDraft;
}

function stepSchemas(today: string) {
  return {
    product: listingProductSchema,
    quantity: listingQuantitySchema,
    availability: listingAvailabilitySchema(today),
    place: listingPlaceSchema,
    photos: listingPhotosSchema,
    review: listingDescriptionSchema,
  } as const;
}

function stepInput(draft: ListingDraft, step: DraftStep) {
  switch (step) {
    case 'photos':
      return { photos: draft.photos.map((photo) => photo.uri) };
    default:
      return draft;
  }
}

/** Première étape incomplète ou invalide (`null` : prête à publier). */
export function firstInvalidStep(draft: ListingDraft, today = todayIso()): DraftStep | null {
  const schemas = stepSchemas(today);
  return (
    DRAFT_STEPS.find((step) => !schemas[step].safeParse(stepInput(draft, step)).success) ?? null
  );
}

/** Corps de `POST /api/v1/listings` ; à n'appeler que sur un brouillon valide et des photos envoyées. */
export function toListingFields(draft: ListingDraft): ListingFields {
  const quantity = listingQuantitySchema.parse(draft);
  const place = listingPlaceSchema.parse(draft);
  const photoIds = draft.photos.map((photo) => {
    if (!photo.mediaId) throw new Error('Photo non envoyée');
    return photo.mediaId;
  });
  const description = draft.description.trim();
  return {
    productCode: draft.productCode,
    quantity: quantity.quantity,
    unitCode: quantity.unitCode,
    priceXof: quantity.priceXof,
    negotiable: quantity.negotiable,
    availableFrom: draft.availableFrom,
    ...(draft.availableUntil ? { availableUntil: draft.availableUntil } : {}),
    regionCode: place.regionCode,
    ...(place.locality ? { locality: place.locality } : {}),
    ...(place.location ? { location: place.location } : {}),
    ...(description ? { description } : {}),
    photoIds,
  };
}

/** Date choisie dans le sélecteur (heure locale) → `AAAA-MM-JJ`. */
export function toIsoDate(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

/** `AAAA-MM-JJ` → date locale à minuit, pour le sélecteur. */
export function fromIsoDate(value: string): Date {
  const [year, month, day] = value.split('-').map(Number);
  return new Date(year, month - 1, day);
}
