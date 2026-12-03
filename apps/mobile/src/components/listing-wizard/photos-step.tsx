import { LISTING_MAX_PHOTOS } from '@agriconnect/shared';
import { Image } from 'expo-image';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, View } from 'react-native';
import { Banner, Button, LoadingState, Text } from '@/components/ui';
import type { DraftPhoto, ListingDraft } from '@/lib/drafts/draft';
import { deletePhotoFile, pickPhotos, preparePhoto } from '@/lib/drafts/photos';
import { colors, radius, spacing, touchTarget } from '@/theme/tokens';
import { StepLayout, type StepProps } from './step-layout';

type Value = Pick<ListingDraft, 'photos'>;

/** 1 à 5 photos : appareil photo ou galerie, réduites et nettoyées sur le téléphone. */
export function PhotosStep({ value, onNext, draftId }: StepProps<Value> & { draftId: string }) {
  const { t } = useTranslation();
  const [photos, setPhotos] = useState<DraftPhoto[]>(value.photos);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const remaining = LISTING_MAX_PHOTOS - photos.length;

  async function add(source: 'camera' | 'library') {
    setError(null);
    const picked = await pickPhotos(source, remaining);
    if (!picked.ok) {
      if (picked.reason === 'denied') {
        setError(
          t(source === 'camera' ? 'wizard.photos.cameraDenied' : 'wizard.photos.libraryDenied'),
        );
      }
      return;
    }
    setBusy(true);
    try {
      const prepared: DraftPhoto[] = [];
      for (const asset of picked.assets) prepared.push(await preparePhoto(asset, draftId));
      setPhotos((current) => [...current, ...prepared].slice(0, LISTING_MAX_PHOTOS));
    } catch {
      setError(t('wizard.photos.prepareError'));
    } finally {
      setBusy(false);
    }
  }

  function remove(photo: DraftPhoto) {
    deletePhotoFile(photo);
    setPhotos((current) => current.filter((p) => p.id !== photo.id));
  }

  return (
    <StepLayout
      title={t('wizard.photos.title')}
      hint={t('wizard.photos.hint', { max: LISTING_MAX_PHOTOS })}
      nextDisabled={busy}
      onNext={() => {
        if (photos.length === 0) {
          setError(t('forms.photosRequired'));
          return;
        }
        onNext({ photos });
      }}
    >
      <View style={styles.grid}>
        {photos.map((photo, index) => (
          <View key={photo.id} style={styles.tile}>
            <Image
              source={{ uri: photo.uri }}
              style={styles.image}
              contentFit="cover"
              accessibilityLabel={t('listing.photoN', { n: index + 1, total: photos.length })}
            />
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={t('wizard.photos.remove', { n: index + 1 })}
              onPress={() => remove(photo)}
              style={styles.remove}
            >
              <Text variant="small" color={colors.onPrimary}>
                {t('wizard.photos.removeShort')}
              </Text>
            </Pressable>
          </View>
        ))}
      </View>
      {busy ? <LoadingState label={t('wizard.photos.preparing')} /> : null}
      {error ? <Banner tone="danger" message={error} /> : null}
      {remaining > 0 && !busy ? (
        <View style={styles.actions}>
          <Button
            variant="secondary"
            label={t('wizard.photos.camera')}
            onPress={() => void add('camera')}
          />
          <Button
            variant="secondary"
            label={t('wizard.photos.library')}
            onPress={() => void add('library')}
          />
        </View>
      ) : null}
      <Text color={colors.textMuted}>
        {t('wizard.photos.count', { count: photos.length, max: LISTING_MAX_PHOTOS })}
      </Text>
    </StepLayout>
  );
}

const TILE = 104;

const styles = StyleSheet.create({
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  tile: { width: TILE, gap: spacing.xs },
  image: { width: TILE, height: TILE, borderRadius: radius.md },
  remove: {
    minHeight: touchTarget,
    justifyContent: 'center',
    alignItems: 'center',
    borderRadius: radius.md,
    backgroundColor: colors.danger,
  },
  actions: { gap: spacing.sm },
});
