import { IDENTITY_DOCUMENT_CONTENT_TYPE, IDENTITY_DOCUMENT_MAX_BYTES } from '@agriconnect/shared';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

const bodySchema = z.object({
  sizeBytes: z.number().int().positive().max(IDENTITY_DOCUMENT_MAX_BYTES),
});

/**
 * URL pré-signée (5 min) pour envoyer une photo de pièce d'identité directement au bucket privé.
 * Le navigateur envoie toujours un JPEG réencodé (sans métadonnées). Jamais mise en cache.
 */
export const POST = mutation(bodySchema, async (request, body) =>
  fromBackend(
    await requestContext(request)
      .api()
      .POST('/api/v1/me/verification/documents', {
        body: { contentType: IDENTITY_DOCUMENT_CONTENT_TYPE, sizeBytes: body.sizeBytes },
      }),
    (upload) =>
      okResponse(
        {
          documentId: upload.documentId,
          uploadUrl: upload.uploadUrl,
          headers: upload.headers ?? {},
        },
        { status: 201, headers: { 'Cache-Control': 'no-store' } },
      ),
  ),
);
