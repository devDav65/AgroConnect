import { Suspense } from 'react';
import { PasswordForm } from '../forms';

export default function Page() {
  return (
    <Suspense>
      <PasswordForm />
    </Suspense>
  );
}
