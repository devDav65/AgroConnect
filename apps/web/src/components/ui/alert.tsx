import type { ComponentProps, ReactNode } from 'react';
import { AlertCircle, CheckCircle2, Info, TriangleAlert, WifiOff } from 'lucide-react';
import { cn } from 'cn';

const TONES = {
  danger: { box: 'border-destructive bg-danger-soft', icon: AlertCircle, fg: 'text-destructive' },
  warning: { box: 'border-warning bg-warning-soft', icon: TriangleAlert, fg: 'text-warning' },
  info: {
    box: 'border-secondary-foreground bg-secondary',
    icon: Info,
    fg: 'text-secondary-foreground',
  },
  success: { box: 'border-primary bg-success-soft', icon: CheckCircle2, fg: 'text-primary' },
  offline: { box: 'border-offline bg-offline-soft', icon: WifiOff, fg: 'text-offline' },
} as const;

/** Bandeau de message ; l'icône accompagne toujours un texte. */
function Alert({
  tone = 'danger',
  title,
  children,
  className,
  ...props
}: Omit<ComponentProps<'div'>, 'title'> & {
  tone?: keyof typeof TONES;
  title?: ReactNode;
}) {
  const { box, icon: Icon, fg } = TONES[tone];
  return (
    <div
      role={tone === 'danger' ? 'alert' : 'status'}
      className={cn('flex gap-3 rounded-lg border-l-4 px-4 py-3 text-sm', box, className)}
      {...props}
    >
      <Icon aria-hidden className={cn('mt-0.5 size-5 shrink-0', fg)} />
      <div className="flex flex-col gap-0.5">
        {title ? <p className={cn('font-semibold', fg)}>{title}</p> : null}
        <div className="text-foreground">{children}</div>
      </div>
    </div>
  );
}

export { Alert };
