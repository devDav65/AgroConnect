import { Suspense } from 'react';
import { VerifyForm } from '../forms';

export default function Page() {
  return (
    <Suspense>
      <VerifyForm />
    </Suspense>
  );
}
