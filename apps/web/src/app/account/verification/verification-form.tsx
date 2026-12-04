'use client';

import { sendVerification, type Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useEffect, useRef, useState } from 'react';
import { CheckboxCard } from '@/components/checkbox-card';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert } from '@/components/problem-alert';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import {
  browserIdentityDeps,
  IdentityPhotoError,
  reencodeIdentityPhoto,
  type IdentityBlob,
} from '@/lib/identity-photo';

type Side = 'front' | 'back';
type Picked = IdentityBlob & { previewUrl: string };

/**
 * Demande de vérification : consentement, recto, verso facultatif, envoi direct au bucket privé.
 * Les photos ne vivent qu'en mémoire ; connexion exigée, rien n'est mis en attente.
 */
export function VerificationForm({ consentVersion }: { consentVersion: string }) {
  const t = useTranslations('Verification');
  const router = useRouter();
  const offline = useIsOffline();
  const [consent, setConsent] = useState(false);
  const [photos, setPhotos] = useState<Record<Side, Picked | null>>({ front: null, back: null });
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [sent, setSent] = useState(false);

  // Aperçus : URL locales libérées dès qu'elles ne servent plus (et en quittant la page).
  const previews = useRef(new Set<string>());
  useEffect(() => {
    const urls = previews.current;
    return () => {
      for (const url of urls) URL.revokeObjectURL(url);
      urls.clear();
    };
  }, []);

  function replace(next: Partial<Record<Side, Picked | null>>) {
    setPhotos((current) => {
      for (const side of Object.keys(next) as Side[]) {
        const old = current[side];
        if (old && old !== next[side]) {
          URL.revokeObjectURL(old.previewUrl);
          previews.current.delete(old.previewUrl);
        }
      }
      return { ...current, ...next };
    });
  }

  async function choose(side: Side, file: File | undefined) {
    setProblem(null);
    if (!file) return;
    try {
      const encoded = await reencodeIdentityPhoto(file);
      const previewUrl = URL.createObjectURL(encoded.blob);
      previews.current.add(previewUrl);
      replace({ [side]: { ...encoded, previewUrl } });
    } catch (error) {
      setProblem({
        code: error instanceof IdentityPhotoError ? error.code : 'MEDIA_INVALID_IMAGE',
      });
    }
  }

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (!photos.front) {
      setProblem(null);
      return;
    }
    setProblem(null);
    setBusy(true);
    const result = await sendVerification(
      { front: photos.front, back: photos.back, consent },
      browserIdentityDeps,
    );
    setBusy(false);
    // Envoyées ou non, les photos sont oubliées : il faudra les choisir de nouveau.
    replace({ front: null, back: null });
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    setSent(true);
    router.refresh();
  }

  if (sent) return <Alert tone="success">{t('sent')}</Alert>;

  const disabled = offline || busy || !consent;
  return (
    <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void submit(event)}>
      {offline ? <Alert tone="offline">{t('offline')}</Alert> : null}
      <Card className="flex flex-col gap-3">
        <h2 className="font-semibold">{t('step1')}</h2>
        <p>{t('consentText')}</p>
        <CheckboxCard checked={consent} onChange={setConsent} label={t('consentAccept')} />
        {consentVersion ? (
          <p className="text-sm text-muted-foreground">
            {t('consentVersion', { version: consentVersion })}
          </p>
        ) : null}
      </Card>
      {(['front', 'back'] as const).map((side) => {
        const photo = photos[side];
        return (
          <Card key={side} className="flex flex-col gap-3">
            <h2 className="font-semibold">{t(side === 'front' ? 'step2' : 'step3')}</h2>
            <p className="text-sm text-muted-foreground">{t(`${side}Hint`)}</p>
            {photo ? (
              <>
                {/* Aperçu local (blob:), jamais envoyé ailleurs qu'au bucket privé. */}
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={photo.previewUrl}
                  alt={t(`${side}Preview`)}
                  width={photo.width}
                  height={photo.height}
                  className="max-h-60 w-auto self-start rounded-xl border object-contain"
                />
                <Button
                  type="button"
                  variant="ghost"
                  className="self-start"
                  onClick={() => replace({ [side]: null })}
                >
                  {t('remove')}
                </Button>
              </>
            ) : (
              <label className="flex flex-col gap-2">
                <span className="font-semibold">{t('choosePhoto')}</span>
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp,image/heic"
                  capture="environment"
                  disabled={disabled}
                  aria-describedby={!consent ? 'consent-first' : undefined}
                  onChange={(event) => {
                    void choose(side, event.target.files?.[0]);
                    event.target.value = '';
                  }}
                  className="min-h-12 text-base file:mr-3 file:min-h-12 file:rounded-lg file:border-0 file:bg-secondary file:px-4 file:font-semibold disabled:opacity-60"
                />
              </label>
            )}
          </Card>
        );
      })}
      {!consent ? (
        <p id="consent-first" className="text-sm text-muted-foreground">
          {t('consentFirst')}
        </p>
      ) : null}
      <ProblemAlert problem={problem} />
      {problem ? <p className="text-sm text-muted-foreground">{t('retakeAfterError')}</p> : null}
      <Button
        type="submit"
        className="self-start"
        disabled={disabled || !photos.front}
        aria-busy={busy}
      >
        {t('send')}
      </Button>
      <p className="text-sm text-muted-foreground">{t('privacy')}</p>
    </form>
  );
}
