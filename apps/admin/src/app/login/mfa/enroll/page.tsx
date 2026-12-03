import { Suspense } from 'react';
import { EnrollForm } from '../../forms';

export default function Page() {
  return (
    <Suspense>
      <EnrollForm />
    </Suspense>
  );
}
