'use client';

import { MESSAGE_BODY_MAX_LENGTH, messageSchema, type Problem } from '@agriconnect/shared';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useEffect, useRef, useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';
import { cn } from '@/lib/utils';

/** Rafraîchissements (ADR 0011) : conversation 10 s, compteur de non-lus 60 s. */
export const CONVERSATION_POLL_MS = 10_000;
export const UNREAD_POLL_MS = 60_000;

/**
 * Recharge les données de la page (server components) à intervalle régulier, seulement quand
 * l'onglet est visible et en ligne. L'état des formulaires est conservé.
 */
export function Poller({ intervalMs }: { intervalMs: number }) {
  const router = useRouter();
  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible' && navigator.onLine) router.refresh();
    }, intervalMs);
    return () => window.clearInterval(timer);
  }, [intervalMs, router]);
  return null;
}

/** « Écrire à … » : ouvre (ou retrouve) la conversation de la demande, puis l'affiche. */
export function ContactButton({
  purchaseRequestId,
  sellerId,
  name,
}: {
  purchaseRequestId: string;
  sellerId?: string;
  name?: string;
}) {
  const t = useTranslations('Messaging');
  const tc = useTranslations('Common');
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function start() {
    setPending(true);
    setProblem(null);
    const result = await callBff<{ id?: string }>('/api/me/conversations', 'POST', {
      purchaseRequestId,
      ...(sellerId ? { sellerId } : {}),
    });
    setPending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    router.push(`/account/messages/${result.data.id ?? ''}`);
  }

  return (
    <div className="flex flex-col gap-2">
      <Button
        variant="outline"
        className="w-fit"
        disabled={pending || offline}
        title={offline ? tc('offlineDisabled') : undefined}
        onClick={() => void start()}
      >
        {name ? t('writeTo', { name }) : t('writeToOther')}
      </Button>
      <ProblemAlert problem={problem} />
    </div>
  );
}

/** Saisie et envoi d'un message ; hors ligne, le texte est gardé et l'envoi désactivé. */
export function MessageComposer({ conversationId }: { conversationId: string }) {
  const t = useTranslations('Messaging');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [text, setText] = useState('');
  const [error, setError] = useState<string | undefined>();
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  // Une clé par message : gardée pour les nouveaux essais, renouvelée après un envoi réussi.
  const key = useRef<string | null>(null);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    const parsed = messageSchema.safeParse({ body: text });
    if (!parsed.success) {
      setError(fieldError(parsed.error.issues[0]?.message));
      return;
    }
    setError(undefined);
    setProblem(null);
    setPending(true);
    key.current ??= crypto.randomUUID();
    const result = await callBff(
      `/api/me/conversations/${encodeURIComponent(conversationId)}/messages`,
      'POST',
      { idempotencyKey: key.current, body: parsed.data.body },
    );
    setPending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    key.current = null;
    setText('');
    router.refresh();
  }

  return (
    <form onSubmit={(event) => void submit(event)} className="flex flex-col gap-3" noValidate>
      <ProblemAlert problem={problem} />
      <FormField id="message-body" label={t('inputLabel')} hint={t('inputHint')} error={error}>
        {(props) => (
          <textarea
            {...props}
            value={text}
            onChange={(event) => setText(event.target.value)}
            maxLength={MESSAGE_BODY_MAX_LENGTH}
            rows={3}
            className="min-h-24 w-full rounded-lg border border-input bg-background px-3 py-2 text-base focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none"
          />
        )}
      </FormField>
      <div className="flex items-center justify-between gap-3">
        <span className="text-sm text-muted-foreground" aria-live="polite">
          {t('counter', { count: text.length, max: MESSAGE_BODY_MAX_LENGTH })}
        </span>
        <Button type="submit" disabled={pending || offline}>
          {pending ? t('sending') : t('send')}
        </Button>
      </div>
      {offline ? <p className="text-sm text-muted-foreground">{t('offlineSend')}</p> : null}
    </form>
  );
}

/** Suppression de son message, après confirmation. */
export function DeleteMessageButton({ id }: { id: string }) {
  const t = useTranslations('Messaging');
  const router = useRouter();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);

  async function remove() {
    if (!window.confirm(t('deleteConfirm'))) return;
    const result = await callBff(`/api/me/messages/${encodeURIComponent(id)}`, 'DELETE');
    setProblem(result.ok ? null : result.problem);
    router.refresh();
  }

  return (
    <>
      <button
        type="button"
        disabled={offline}
        onClick={() => void remove()}
        className="min-h-12 w-fit text-sm text-muted-foreground underline underline-offset-4 hover:text-foreground disabled:opacity-50"
      >
        {t('delete')}
      </button>
      <ProblemAlert problem={problem} />
    </>
  );
}

/** Marque la conversation lue à l'ouverture et à chaque nouveau message de l'autre partie. */
export function MarkRead({
  conversationId,
  latestId,
  unread,
}: {
  conversationId: string;
  latestId: string | undefined;
  unread: number;
}) {
  const router = useRouter();
  useEffect(() => {
    if (!latestId || unread === 0) return;
    void callBff(`/api/me/conversations/${encodeURIComponent(conversationId)}/read`, 'POST').then(
      (result) => {
        if (result.ok) router.refresh();
      },
    );
  }, [conversationId, latestId, unread, router]);
  return null;
}

/** Notification : lien vers la page concernée, marquée lue au clic. */
export function NotificationLink({
  id,
  href,
  unread,
  unreadLabel,
  text,
  date,
}: {
  id: string;
  href: string | null;
  unread: boolean;
  unreadLabel: string;
  text: string;
  date: string;
}) {
  const router = useRouter();
  const className = cn(
    'flex min-h-12 flex-col gap-1 rounded-2xl border p-4',
    unread ? 'border-primary bg-accent' : 'bg-card',
  );
  const content = (
    <>
      {unread ? <span className="text-sm font-medium text-primary">{unreadLabel}</span> : null}
      <span className={unread ? 'font-semibold' : undefined}>{text}</span>
      <span className="text-sm text-muted-foreground">{date}</span>
    </>
  );
  function markRead() {
    if (unread) {
      void callBff(`/api/me/notifications/${encodeURIComponent(id)}/read`, 'POST').then(() =>
        router.refresh(),
      );
    }
  }
  return href ? (
    <Link
      href={href}
      onClick={markRead}
      className={cn(
        className,
        'hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none',
      )}
    >
      {content}
    </Link>
  ) : (
    <div className={className}>{content}</div>
  );
}

export function ReadAllButton() {
  const t = useTranslations('Notifications');
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  return (
    <div className="flex flex-col gap-2">
      <Button
        variant="outline"
        className="w-fit"
        disabled={pending || offline}
        onClick={() => {
          setPending(true);
          void callBff('/api/me/notifications/read-all', 'POST').then((result) => {
            setPending(false);
            setProblem(result.ok ? null : result.problem);
            router.refresh();
          });
        }}
      >
        {t('readAll')}
      </Button>
      <ProblemAlert problem={problem} />
    </div>
  );
}
