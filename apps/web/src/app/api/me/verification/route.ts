import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

const bodySchema = z.object({
  frontDocumentId: z.uuid(),
  backDocumentId: z.uuid().optional(),
  consent: z.literal(true),
});

/** Dépôt de la demande de vérification (consentement explicite exigé). */
export const POST = mutation(bodySchema, async (request, body) =>
  fromBackend(
    await requestContext(request).api().POST('/api/v1/me/verification', { body }),
    (verification) => okResponse(verification, { status: 201 }),
  ),
);
