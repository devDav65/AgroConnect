'use client';

import { RATING_COMMENT_MAX_LENGTH, ratingSchema, type Problem } from '@agriconnect/shared';
import { Star } from 'lucide-react';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';
import { cn } from '@/lib/utils';

/** Note de 1 à 5 étoiles et commentaire facultatif ; non modifiable une fois envoyée. */
export function RatingForm({ orderId, rateUntil }: { orderId: string; rateUntil: string }) {
  const t = useTranslations('Rating');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [stars, setStars] = useState<number | undefined>();
  const [comment, setComment] = useState('');
  const [errors, setErrors] = useState<{ stars?: string; comment?: string }>({});
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    const parsed = ratingSchema.safeParse({ stars, comment });
    if (!parsed.success) {
      const next: { stars?: string; comment?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'stars' ? 'stars' : 'comment';
        next[field] ??= fieldError(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setProblem(null);
    setPending(true);
    const result = await callBff(
      `/api/me/orders/${encodeURIComponent(orderId)}/rating`,
      'POST',
      parsed.data,
    );
    setPending(false);
    if (!result.ok) setProblem(result.problem);
    else router.refresh();
  }

  return (
    <form className="flex flex-col gap-3" noValidate onSubmit={(event) => void submit(event)}>
      <p className="text-muted-foreground">{t('blind', { date: rateUntil })}</p>
      <fieldset aria-describedby={errors.stars ? 'stars-error' : 'stars-value'}>
        <legend className="mb-1 font-semibold">{t('yourRating')}</legend>
        <div className="flex gap-1">
          {[1, 2, 3, 4, 5].map((value) => (
            <label
              key={value}
              className="flex size-12 cursor-pointer items-center justify-center rounded-lg has-focus-visible:ring-3 has-focus-visible:ring-ring/30"
            >
              <input
                type="radio"
                name="stars"
                value={value}
                checked={stars === value}
                onChange={() => setStars(value)}
                className="sr-only"
                aria-label={t('starsOutOf5', { count: value })}
              />
              <Star
                aria-hidden
                className={cn(
                  'size-8 text-warning',
                  stars !== undefined && value <= stars && 'fill-current',
                )}
              />
            </label>
          ))}
        </div>
        {errors.stars ? (
          <p id="stars-error" role="alert" className="text-sm font-medium text-destructive">
            {errors.stars}
          </p>
        ) : (
          <p id="stars-value" className="text-sm text-muted-foreground">
            {stars ? t('starsOutOf5', { count: stars }) : t('chooseStars')}
          </p>
        )}
      </fieldset>
      <FormField
        id="ratingComment"
        label={t('comment')}
        hint={t('commentHint')}
        error={errors.comment}
      >
        {(aria) => (
          <textarea
            {...aria}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            rows={2}
            maxLength={RATING_COMMENT_MAX_LENGTH}
            className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
          />
        )}
      </FormField>
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={offline || pending}
        aria-busy={pending}
      >
        {t('send')}
      </Button>
    </form>
  );
}
