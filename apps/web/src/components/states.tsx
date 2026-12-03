import type { ReactNode } from 'react';
import { AlertCircle, Sprout } from 'lucide-react';

function State({
  icon,
  title,
  children,
  action,
  role,
}: {
  icon: ReactNode;
  title: string;
  children?: ReactNode;
  action?: ReactNode;
  role: 'status' | 'alert';
}) {
  return (
    <div
      role={role}
      className="flex flex-col items-center gap-3 rounded-2xl border border-dashed bg-card p-8 text-center"
    >
      {icon}
      <p className="text-lg font-semibold">{title}</p>
      {children ? <div className="text-muted-foreground">{children}</div> : null}
      {action}
    </div>
  );
}

export function EmptyState(props: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <State
      role="status"
      icon={<Sprout aria-hidden className="size-10 text-secondary-foreground" />}
      {...props}
    />
  );
}

export function ErrorState(props: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <State
      role="alert"
      icon={<AlertCircle aria-hidden className="size-10 text-destructive" />}
      {...props}
    />
  );
}
