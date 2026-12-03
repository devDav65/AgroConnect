import type { ComponentProps } from 'react';
import { cn } from 'cn';

function Card({ className, ...props }: ComponentProps<'section'>) {
  return (
    <section
      className={cn('rounded-2xl border bg-card p-5 text-card-foreground sm:p-6', className)}
      {...props}
    />
  );
}

function CardTitle({ className, ...props }: ComponentProps<'h2'>) {
  return <h2 className={cn('text-lg font-semibold', className)} {...props} />;
}

export { Card, CardTitle };
