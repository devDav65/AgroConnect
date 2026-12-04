'use client';

import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useEffect, useState, useTransition } from 'react';
import { Button } from '@/components/ui/button';
import { Alert } from '@/components/ui/card';
import { DOCUMENT_URL_TTL_MS } from '@/lib/moderation';

/**
 * Pièces d'identité affichées par leur URL signée de 5 minutes (jamais de lien permanent, jamais
 * d'optimiseur d'images qui garderait une copie). À l'expiration, les images sont retirées de la
 * page ; « Afficher de nouveau » recharge la fiche : nouvelle URL, nouvelle consultation journalisée.
 */
export function IdentityDocuments({
  frontUrl,
  backUrl,
}: {
  frontUrl: string | undefined;
  backUrl: string | undefined;
}) {
  const t = useTranslations('Verifications');
  const router = useRouter();
  // URL expirées : de nouvelles URL (fiche rechargée) relancent automatiquement le délai.
  const urls = `${frontUrl ?? ''} ${backUrl ?? ''}`;
  const [expiredUrls, setExpiredUrls] = useState<string | null>(null);
  const expired = expiredUrls === urls;
  const [pending, startTransition] = useTransition();

  useEffect(() => {
    const timer = setTimeout(() => setExpiredUrls(urls), DOCUMENT_URL_TTL_MS);
    return () => clearTimeout(timer);
  }, [urls]);

  if (expired) {
    return (
      <div className="flex flex-col items-start gap-3">
        <Alert tone="info">{t('documentsExpired')}</Alert>
        <Button
          variant="outline"
          className="h-11 md:h-9"
          disabled={pending}
          onClick={() => startTransition(() => router.refresh())}
        >
          {t('showAgain')}
        </Button>
      </div>
    );
  }

  const sides = [
    { key: 'front', url: frontUrl, label: t('front') },
    { key: 'back', url: backUrl, label: t('back') },
  ];
  return (
    <div className="flex flex-col gap-3">
      <p className="text-sm text-muted-foreground">{t('documentsNotice')}</p>
      <div className="grid gap-4 lg:grid-cols-2">
        {sides.map((side) => (
          <figure key={side.key} className="flex flex-col gap-2">
            <figcaption className="text-sm font-medium">{side.label}</figcaption>
            {side.url ? (
              // URL signée externe et éphémère : <img> direct, sans next/image (pas de copie en cache).
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={side.url}
                alt={t('documentAlt', { side: side.label })}
                referrerPolicy="no-referrer"
                className="max-h-[32rem] w-full rounded-lg border bg-muted object-contain"
              />
            ) : (
              <p className="rounded-lg border border-dashed p-6 text-sm text-muted-foreground">
                {t('noDocument')}
              </p>
            )}
          </figure>
        ))}
      </div>
    </div>
  );
}
