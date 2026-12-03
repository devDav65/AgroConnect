import { Stack, router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AvailabilityStep } from '@/components/listing-wizard/availability-step';
import { PhotosStep } from '@/components/listing-wizard/photos-step';
import { PlaceStep } from '@/components/listing-wizard/place-step';
import { ProductStep } from '@/components/listing-wizard/product-step';
import { QuantityStep } from '@/components/listing-wizard/quantity-step';
import { ReviewStep } from '@/components/listing-wizard/review-step';
import { Banner, Button, EmptyState, LoadingState, Screen, Text } from '@/components/ui';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import {
  DRAFT_STEPS,
  firstInvalidStep,
  type DraftStep,
  type ListingDraft,
} from '@/lib/drafts/draft';
import { useDraft, useDraftActions } from '@/lib/drafts/use-drafts';
import { usePrefsStore } from '@/lib/prefs-store';
import { colors } from '@/theme/tokens';

/**
 * Assistant de publication, utilisable hors ligne. Le brouillon est enregistré sur le téléphone à
 * chaque étape : on peut quitter et reprendre plus tard.
 */
export default function ListingDraftScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { t } = useTranslation();
  const draft = useDraft(id);

  if (draft.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (!draft.data) {
    return (
      <Screen>
        <EmptyState
          title={t('wizard.notFound')}
          action={{ label: t('common.back'), onPress: () => router.back() }}
        />
      </Screen>
    );
  }
  return <Wizard initial={draft.data} />;
}

function Wizard({ initial }: { initial: ListingDraft }) {
  const { t } = useTranslation();
  const language = usePrefsStore((s) => s.language);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const actions = useDraftActions();
  const [draft, setDraft] = useState(initial);
  const [step, setStep] = useState<DraftStep>(firstInvalidStep(initial) ?? 'review');
  const [publishing, setPublishing] = useState(false);
  const [saveError, setSaveError] = useState(false);
  const index = DRAFT_STEPS.indexOf(step);

  async function persist(next: ListingDraft) {
    setDraft(next);
    try {
      const saved = await actions.save(next);
      setDraft(saved);
      setSaveError(false);
      return saved;
    } catch {
      setSaveError(true);
      return null;
    }
  }

  async function next(changes: Partial<ListingDraft>) {
    const updated = { ...draft, ...changes };
    await persist(updated);
    // Après une correction, on revient au récapitulatif si tout le reste est valide.
    const invalid = firstInvalidStep(updated);
    const following = DRAFT_STEPS[index + 1] ?? 'review';
    setStep(invalid && DRAFT_STEPS.indexOf(invalid) <= index ? invalid : following);
  }

  async function finish(description: string, publish: boolean) {
    setPublishing(true);
    const saved = await persist({
      ...draft,
      description,
      status: publish ? 'queued' : draft.status === 'needsFix' ? 'needsFix' : 'draft',
      problemCode: publish ? null : draft.problemCode,
    });
    setPublishing(false);
    if (saved)
      router.dismissTo({ pathname: '/sell', params: { queued: publish ? saved.id : undefined } });
  }

  if (catalog.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }

  return (
    <Screen>
      <Stack.Screen options={{ title: t('wizard.title') }} />
      <Text variant="small" color={colors.textMuted} accessibilityLiveRegion="polite">
        {t('wizard.progress', { n: index + 1, total: DRAFT_STEPS.length })}
      </Text>
      {!catalog.data ? <Banner tone="offline" message={t('wizard.catalogUnavailable')} /> : null}
      {draft.status === 'needsFix' && draft.problemCode ? (
        <Banner tone="warning" message={t('wizard.needsFix')} />
      ) : null}
      {saveError ? <Banner tone="danger" message={t('wizard.saveError')} /> : null}
      {step === 'product' ? (
        <ProductStep value={draft} onNext={next} catalog={catalog.data} labels={labels} />
      ) : null}
      {step === 'quantity' ? (
        <QuantityStep value={draft} onNext={next} catalog={catalog.data} labels={labels} />
      ) : null}
      {step === 'availability' ? <AvailabilityStep value={draft} onNext={next} /> : null}
      {step === 'place' ? (
        <PlaceStep value={draft} onNext={next} catalog={catalog.data} labels={labels} />
      ) : null}
      {step === 'photos' ? <PhotosStep value={draft} onNext={next} draftId={draft.id} /> : null}
      {step === 'review' ? (
        <ReviewStep
          draft={draft}
          labels={labels}
          onEdit={setStep}
          publishing={publishing}
          onPublish={(description) => void finish(description, true)}
          onKeepDraft={(description) => void finish(description, false)}
        />
      ) : null}
      {index > 0 ? (
        <Button
          variant="text"
          label={t('wizard.previous')}
          onPress={() => setStep(DRAFT_STEPS[index - 1])}
        />
      ) : null}
    </Screen>
  );
}
