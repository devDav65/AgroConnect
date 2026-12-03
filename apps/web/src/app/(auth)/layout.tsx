/** Pages de connexion et d'inscription : formulaire centré, lisible sur téléphone. */
export default function AuthLayout({ children }: LayoutProps<'/'>) {
  return (
    <main className="mx-auto flex w-full max-w-lg flex-1 flex-col px-4 py-8 sm:py-12">
      <div className="rounded-2xl border bg-card p-5 shadow-sm sm:p-8">{children}</div>
    </main>
  );
}
