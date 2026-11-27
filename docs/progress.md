# Journal d'avancement — AgriConnect Togo

## État actuel

- **Phase** : 2 — Fondations
- **Lot en cours** : 1 — Monorepo, infrastructure, squelettes
- **Branche** : `phase2/lot1-foundations`

## Lot 1 — avancement

| Étape | Contenu                                             | État |
| ----- | --------------------------------------------------- | ---- |
| 0     | Inventaire des skills (CLAUDE.md §11), journal      | ✅   |
| 1     | Racine du monorepo (pnpm, Turborepo, outillage)     | ⏳   |
| 2     | Infrastructure Docker (PostGIS, Redis, S3, Mailpit) | ⏳   |
| 3     | Backend Spring Boot (squelette, sécurité, Modulith) | ⏳   |
| 4     | apps/web et apps/admin (Next.js)                    | ⏳   |
| 5     | apps/mobile (Expo)                                  | ⏳   |
| 6     | packages/shared et packages/api-client              | ⏳   |
| 7     | Makefile                                            | ⏳   |
| 8     | CI GitHub Actions                                   | ⏳   |
| 9     | Documentation et ADR                                | ⏳   |

## Décisions du lot

- JDK 25 (LTS) pour le backend.
- Spring Boot : dernière version stable vérifiée sur start.spring.io à l'initialisation.
- Stockage S3 de développement : MinIO communautaire archivé (avril 2026) → SeaweedFS 4.55 (`weed mini`, image maintenue, bucket créé au démarrage, accès anonyme refusé).

## Problèmes connus

- Skill `cybersecurity` : dossier réel dans `.claude/skills/` au lieu d'un lien vers `.agents/skills/` (non corrigé, décision du propriétaire).

## Prochaine étape

Étape 1 : racine du monorepo.
