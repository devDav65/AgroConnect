'use client';

import { LogOut } from 'lucide-react';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { callBff } from '@/lib/client-api';

/** Déconnexion : les cookies sont effacés par le BFF même si le backend est injoignable. */
export function LogoutButton({ label }: { label: string }) {
  const router = useRouter();
  const [pending, setPending] = useState(false);
  return (
    <Button
      variant="outline"
      disabled={pending}
      aria-busy={pending}
      onClick={async () => {
        setPending(true);
        await callBff('/api/auth/logout', 'POST');
        router.replace('/login');
        router.refresh();
      }}
    >
      <LogOut aria-hidden />
      {label}
    </Button>
  );
}
