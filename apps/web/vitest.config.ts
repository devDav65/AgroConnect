import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  test: {
    include: ['src/**/*.test.{ts,tsx}'],
    environment: 'node',
    // `server-only` refuse d'être importé hors d'un serveur React : neutralisé en test.
    alias: { 'server-only': fileURLToPath(new URL('./src/test/empty.ts', import.meta.url)) },
  },
});
