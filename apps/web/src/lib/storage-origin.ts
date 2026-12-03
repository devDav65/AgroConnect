/**
 * Origine des photos (URL signées du stockage S3), autorisée dans `img-src` de la CSP. Même
 * variable que le backend : S3_PUBLIC_ENDPOINT, sinon S3_ENDPOINT.
 */
export function storageOrigin(
  env: Record<string, string | undefined> = process.env,
): string | null {
  const raw = env.S3_PUBLIC_ENDPOINT?.trim() || env.S3_ENDPOINT?.trim();
  if (!raw) return null;
  try {
    const url = new URL(raw);
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.origin : null;
  } catch {
    return null;
  }
}
