import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useMe } from '@/lib/account';
import type { ListingDraft } from './draft';
import { deleteDraft, getDraft, listDrafts, saveDraft } from './draft-store';

/** Clé de cache des brouillons : jamais persistée par TanStack (SQLite est la source). */
export const draftsQueryKey = (ownerId: string | undefined) => ['drafts', ownerId] as const;

export function useDrafts() {
  const ownerId = useMe().data?.id;
  return useQuery({
    queryKey: draftsQueryKey(ownerId),
    queryFn: () => listDrafts(ownerId ?? ''),
    enabled: Boolean(ownerId),
    networkMode: 'always',
    staleTime: Infinity,
  });
}

export function useDraft(id: string) {
  const ownerId = useMe().data?.id;
  return useQuery({
    queryKey: [...draftsQueryKey(ownerId), id],
    queryFn: () => getDraft(id, ownerId ?? ''),
    enabled: Boolean(ownerId),
    networkMode: 'always',
    staleTime: Infinity,
    gcTime: 0,
  });
}

/** Écritures locales ; la liste des brouillons est rechargée ensuite. */
export function useDraftActions() {
  const queryClient = useQueryClient();
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['drafts'] });
  return {
    save: async (draft: ListingDraft) => {
      const saved = await saveDraft(draft);
      await refresh();
      return saved;
    },
    remove: async (id: string) => {
      await deleteDraft(id);
      await refresh();
    },
  };
}
