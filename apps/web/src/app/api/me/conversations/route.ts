import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

const openSchema = z.object({ purchaseRequestId: z.uuid(), sellerId: z.uuid().optional() });

/** Ouvre (ou retrouve) la conversation d'une demande d'achat. */
export const POST = mutation(openSchema, async (request, body) =>
  fromBackend(
    await requestContext(request).api().POST('/api/v1/conversations', { body }),
    (conversation) => okResponse(conversation),
  ),
);
