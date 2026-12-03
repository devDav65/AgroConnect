import { Suspense } from 'react';
import { LoginForm } from './forms';

export default function Page() {
  return (
    <Suspense>
      <LoginForm />
    </Suspense>
  );
}
