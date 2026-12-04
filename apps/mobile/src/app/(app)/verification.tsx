import { canRequestVerification, formatDateLome, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { Image } from 'expo-image';
import { addNetworkStateListener } from 'expo-network';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { CheckboxCard } from '@/components/checkbox-card';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { VerifiedBadge } from '@/components/verified-badge';
import { meQueryKey, problemOf, useMe } from '@/lib/account';
import {
  deleteIdentityPhoto,
  identityDeps,
  pickIdentityPhoto,
  purgeIdentityPhotos,
} from '@/lib/identity/identity-photos';
import { sendVerification, type IdentityPhoto } from '@/lib/identity/send-verification';
import { useMyVerification, verificationQueryKey } from '@/lib/moderation';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, radius, spacing } from '@/theme/tokens';

type Side = 'front' | 'back';

/**
 * Vérification d'identité (ADR 0012, lot 10c) : statut, puis consentement, recto, verso
 * facultatif et envoi. Connexion exigée à chaque étape : rien n'est mis en attente, et les photos
 * temporaires sont supprimées après l'envoi, en quittant l'écran et au démarrage.
 */
export default function VerificationScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const me = useMe();
  const verification = useMyVerification();
  const [consent, setConsent] = useState(false);
  const [photos, setPhotos] = useState<Record<Side, IdentityPhoto | null>>({
    front: null,
    back: null,
  });
  const [busy, setBusy] = useState<'pick' | 'send' | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const mounted = useRef(true);

  // Photos d'une session précédente interrompue : supprimées à l'ouverture et en quittant.
  useEffect(() => {
    mounted.current = true;
    purgeIdentityPhotos();
    return () => {
      mounted.current = false;
      purgeIdentityPhotos();
    };
  }, []);

  // Perte du réseau : rien n'est gardé en attente, les photos déjà prises sont supprimées.
  useEffect(() => {
    const subscription = addNetworkStateListener((state) => {
      if (state.isConnected !== false) return;
      purgeIdentityPhotos();
      setPhotos({ front: null, back: null });
    });
    return () => subscription.remove();
  }, []);

  if (verification.isPending && !me.data) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }

  const status = verification.data?.accountStatus ?? me.data?.verificationStatus;
  if (!status) {
    return (
      <Screen>
        <ErrorState
          title={t('verification.loadError')}
          message={message(offline ? { code: 'OFFLINE' } : problemOf(verification.error))}
          action={{ label: t('common.retry'), onPress: () => void verification.refetch() }}
        />
      </Screen>
    );
  }

  async function pick(side: Side, source: 'camera' | 'library') {
    setProblem(null);
    setNotice(null);
    setBusy('pick');
    try {
      const result = await pickIdentityPhoto(source);
      if (!mounted.current) return;
      if (!result.ok) {
        if (result.reason === 'denied') setNotice(t(`verification.permissionDenied.${source}`));
        return;
      }
      setPhotos((current) => {
        deleteIdentityPhoto(current[side]);
        return { ...current, [side]: result.photo };
      });
    } catch {
      setProblem({ code: 'UNKNOWN' });
    } finally {
      if (mounted.current) setBusy(null);
    }
  }

  function remove(side: Side) {
    setPhotos((current) => {
      deleteIdentityPhoto(current[side]);
      return { ...current, [side]: null };
    });
  }

  async function send() {
    if (!photos.front) return;
    setProblem(null);
    setBusy('send');
    const result = await sendVerification(
      { front: photos.front, back: photos.back, consent },
      identityDeps,
    );
    if (!mounted.current) return;
    setBusy(null);
    // Envoyées ou non, les photos ont été supprimées du téléphone.
    setPhotos({ front: null, back: null });
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    setSent(true);
    setConsent(false);
    await queryClient.invalidateQueries({ queryKey: verificationQueryKey });
    await queryClient.invalidateQueries({ queryKey: meQueryKey });
  }

  const data = verification.data;
  const canRequest = canRequestVerification(status) && !sent;
  const offlineHint = offline ? t('verification.offline') : undefined;

  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('verification.offline')} /> : null}
      {sent ? <Banner tone="success" message={t('verification.sent')} /> : null}
      <Card>
        <Text variant="small" color={colors.textMuted}>
          {t('verification.statusLabel')}
        </Text>
        <Text variant="heading">{t(`verification.statuses.${status}`)}</Text>
        {status === 'VERIFIED' ? <VerifiedBadge /> : null}
        <Text color={colors.textMuted}>{t(`verification.statusHints.${status}`)}</Text>
        {status === 'PENDING' && data?.submittedAt ? (
          <Text variant="small" color={colors.textMuted}>
            {t('verification.submittedAt', { date: formatDateLome(data.submittedAt) })}
          </Text>
        ) : null}
        {status === 'REJECTED' && data?.rejectionReason ? (
          <Text variant="bodyStrong">
            {t('verification.rejectionReason', { reason: data.rejectionReason })}
          </Text>
        ) : null}
      </Card>

      {canRequest ? (
        <>
          <Card>
            <Text variant="bodyStrong" accessibilityRole="header">
              {t('verification.step1')}
            </Text>
            <Text>{t('verification.consentText')}</Text>
            <CheckboxCard
              label={t('verification.consentAccept')}
              checked={consent}
              onToggle={() => setConsent((value) => !value)}
            />
            {data?.consentVersion ? (
              <Text variant="small" color={colors.textMuted}>
                {t('verification.consentVersion', { version: data.consentVersion })}
              </Text>
            ) : null}
          </Card>
          <PhotoStep
            side="front"
            photo={photos.front}
            disabled={offline || busy !== null || !consent}
            disabledHint={offlineHint ?? (!consent ? t('verification.consentFirst') : undefined)}
            onPick={(source) => void pick('front', source)}
            onRemove={() => remove('front')}
          />
          <PhotoStep
            side="back"
            photo={photos.back}
            disabled={offline || busy !== null || !consent}
            disabledHint={offlineHint ?? (!consent ? t('verification.consentFirst') : undefined)}
            onPick={(source) => void pick('back', source)}
            onRemove={() => remove('back')}
          />
          {notice ? <Banner tone="warning" message={notice} /> : null}
          <ProblemBanner problem={problem} />
          {problem ? (
            <Text variant="small" color={colors.textMuted}>
              {t('verification.retakeAfterError')}
            </Text>
          ) : null}
          <Button
            label={t('verification.send')}
            loading={busy === 'send'}
            disabled={offline || !consent || !photos.front || busy !== null}
            accessibilityHint={
              offlineHint ?? (!photos.front ? t('verification.frontRequired') : undefined)
            }
            onPress={() => void send()}
          />
          <Text variant="small" color={colors.textMuted}>
            {t('verification.privacy')}
          </Text>
        </>
      ) : null}
    </Screen>
  );
}

function PhotoStep({
  side,
  photo,
  disabled,
  disabledHint,
  onPick,
  onRemove,
}: {
  side: Side;
  photo: IdentityPhoto | null;
  disabled: boolean;
  disabledHint?: string;
  onPick: (source: 'camera' | 'library') => void;
  onRemove: () => void;
}) {
  const { t } = useTranslation();
  return (
    <Card>
      <Text variant="bodyStrong" accessibilityRole="header">
        {t(`verification.${side === 'front' ? 'step2' : 'step3'}`)}
      </Text>
      <Text variant="small" color={colors.textMuted}>
        {t(`verification.${side}Hint`)}
      </Text>
      {photo ? (
        <>
          <Image
            source={{ uri: photo.uri }}
            // Aperçu sans cache : la pièce d'identité n'est jamais copiée par le cache d'images.
            cachePolicy="none"
            style={[styles.preview, { aspectRatio: photo.width / photo.height || 1.5 }]}
            contentFit="contain"
            accessibilityLabel={t(`verification.${side}Preview`)}
          />
          <View style={styles.row}>
            <Button variant="text" label={t('verification.remove')} onPress={onRemove} />
          </View>
        </>
      ) : (
        <View style={styles.row}>
          <Button
            variant="secondary"
            label={t('verification.takePhoto')}
            disabled={disabled}
            accessibilityHint={disabledHint}
            onPress={() => onPick('camera')}
          />
          <Button
            variant="text"
            label={t('verification.fromLibrary')}
            disabled={disabled}
            accessibilityHint={disabledHint}
            onPress={() => onPick('library')}
          />
        </View>
      )}
    </Card>
  );
}

const styles = StyleSheet.create({
  preview: { width: '100%', maxHeight: 240, borderRadius: radius.md },
  row: { gap: spacing.sm },
});
