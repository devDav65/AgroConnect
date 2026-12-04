import { FlashList } from '@shopify/flash-list';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { RefreshControl, StyleSheet, View } from 'react-native';
import { ListingCard } from '@/components/listing-card';
import { NotificationsLink } from '@/components/messaging';
import { useIsOffline } from '@/components/network-banner';
import {
  Banner,
  Button,
  EmptyState,
  ErrorState,
  LoadingState,
  Text,
  TextField,
} from '@/components/ui';
import { problemOf, useMe } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { useListingSearch } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { activeFilterCount, EMPTY_FILTERS, useSearchStore } from '@/lib/search-filters';
import { colors, spacing } from '@/theme/tokens';

/** Onglet « Acheter » : recherche des annonces publiées, filtres, défilement infini. */
export default function BuyScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const filters = useSearchStore((s) => s.filters);
  const setFilters = useSearchStore((s) => s.setFilters);
  const setQuery = useSearchStore((s) => s.setQuery);
  const [text, setText] = useState(filters.q);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const search = useListingSearch(filters);
  const isBuyer = useMe().data?.roles?.includes('BUYER') ?? false;

  const items = search.data?.pages.flatMap((page) => page.items ?? []) ?? [];
  const total = search.data?.pages[0]?.totalElements ?? 0;
  const filterCount = activeFilterCount(filters);
  const filtered = filterCount > 0 || filters.q.trim().length > 0;

  const header = (
    <View style={styles.header}>
      {offline && search.data ? <Banner tone="offline" message={t('buy.cachedOffline')} /> : null}
      <TextField
        label={t('buy.searchLabel')}
        placeholder={t('buy.searchPlaceholder')}
        value={text}
        onChangeText={setText}
        returnKeyType="search"
        onSubmitEditing={() => setQuery(text)}
        autoCorrect={false}
      />
      <View style={styles.actions}>
        <Button label={t('buy.search')} onPress={() => setQuery(text)} />
        <Button
          variant="secondary"
          label={filterCount > 0 ? t('buy.filtersCount', { count: filterCount }) : t('buy.filters')}
          onPress={() => router.push('/search-filters')}
        />
      </View>
      <NotificationsLink />
      {isBuyer ? (
        <View style={styles.links}>
          <Button
            variant="text"
            label={t('purchaseRequest.mine')}
            onPress={() => router.push('/purchase-requests')}
          />
          <Button
            variant="text"
            label={t('trade.mine')}
            onPress={() => router.push('/negotiations')}
          />
          <Button
            variant="text"
            label={t('trade.order.purchasesLink')}
            onPress={() => router.push({ pathname: '/orders', params: { side: 'BUYER' } })}
          />
          <Button
            variant="text"
            label={t('messaging.mine')}
            onPress={() => router.push('/conversations')}
          />
        </View>
      ) : null}
      {search.data ? (
        <Text variant="small" color={colors.textMuted} accessibilityLiveRegion="polite">
          {t('buy.results', { count: total })}
        </Text>
      ) : null}
    </View>
  );

  let empty;
  if (search.isPending) {
    empty = <LoadingState label={t('common.loading')} />;
  } else if (search.isError && !search.data) {
    empty = (
      <ErrorState
        title={t('buy.loadError')}
        message={message(problemOf(search.error))}
        action={{ label: t('common.retry'), onPress: () => void search.refetch() }}
      />
    );
  } else {
    empty = (
      <EmptyState
        title={filtered ? t('buy.noMatch') : t('buy.empty')}
        message={filtered ? t('buy.noMatchHint') : undefined}
        action={
          filtered
            ? {
                label: t('buy.clearFilters'),
                onPress: () => {
                  setText('');
                  setFilters(EMPTY_FILTERS);
                },
              }
            : undefined
        }
      />
    );
  }

  return (
    <View style={styles.screen}>
      <FlashList
        data={items}
        keyExtractor={(item) => item.id ?? ''}
        contentContainerStyle={styles.list}
        ListHeaderComponent={header}
        ListEmptyComponent={empty}
        ItemSeparatorComponent={Separator}
        renderItem={({ item }) => (
          <ListingCard
            listing={item}
            labels={labels}
            onPress={() =>
              router.push({ pathname: '/listings/[id]', params: { id: item.id ?? '' } })
            }
          />
        )}
        onEndReachedThreshold={0.5}
        onEndReached={() => {
          if (search.hasNextPage && !search.isFetchingNextPage && !offline)
            void search.fetchNextPage();
        }}
        ListFooterComponent={
          search.isFetchingNextPage ? <LoadingState label={t('common.loading')} /> : null
        }
        refreshControl={
          <RefreshControl
            refreshing={search.isRefetching && !search.isFetchingNextPage}
            onRefresh={() => void search.refetch()}
            colors={[colors.primary]}
          />
        }
      />
    </View>
  );
}

function Separator() {
  return <View style={{ height: spacing.md }} />;
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.background },
  list: { padding: spacing.lg },
  header: { gap: spacing.md, marginBottom: spacing.lg },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  links: { gap: spacing.xs },
});
