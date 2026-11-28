# ADR 0002 — Monorepo pnpm workspaces + Turborepo

- **Statut** : accepté
- **Date** : 2026-11-27
- **Contexte du lot** : phase 2, lot 1

## Contexte

Le projet comporte trois interfaces en TypeScript (mobile Expo, web Next.js, back-office Next.js), deux packages partagés (formatage et schémas, client API généré) et un backend Java. Le développeur est seul : changer le contrat d'API et ses clients dans un même commit, avec une seule CI, réduit les erreurs.

## Options

1. **Plusieurs dépôts** : un par application. Isolation, mais le client API et les utilitaires partagés doivent être publiés et versionnés, et les changements transverses s'étalent sur plusieurs dépôts et PR.
2. **Monorepo npm/Yarn workspaces sans orchestrateur** : simple, mais sans cache de tâches ni ordre de build entre packages.
3. **Monorepo pnpm workspaces + Turborepo** : installations rapides et économes en disque, dépendances strictes (pas de dépendance fantôme), lancement des tâches (`lint`, `typecheck`, `test`, `build`) dans l'ordre des dépendances, avec cache.
4. **Nx** : très complet, mais plus lourd à configurer et à apprendre que nécessaire ici.

## Décision

Option 3.

- `pnpm-workspace.yaml` : `apps/*`, `packages/*`. Le backend Java reste dans `backend/` (Maven wrapper) et est piloté par le `Makefile`.
- Version de pnpm fixée par `packageManager` dans `package.json`, Node 26 LTS (`.nvmrc`).
- Tâches Turborepo : `build`, `lint`, `typecheck`, `test`, `dev`.
- Les packages internes (`@agriconnect/shared`, `@agriconnect/api-client`) exportent leurs sources TypeScript directement, sans étape de build : Next.js et Metro les transpilent.
- Scripts d'installation des dépendances : refusés par défaut par pnpm, autorisés au cas par cas (`allowBuilds`).
- **Expo avec pnpm** : le mode isolé par défaut fonctionne avec Expo SDK 58 (bundle Android exporté et `expo-doctor` 20/20 vérifiés le 2026-11-28). Le repli `node-linker=hoisted` n'est donc **pas** nécessaire. S'il le devenait, il serait documenté dans un nouvel ADR.

## Conséquences

- ✅ Un seul `pnpm install`, une seule CI, un changement d'API et de ses clients dans le même commit.
- ✅ Le cache Turborepo accélère lint, typecheck et tests.
- ⚠️ Deux chaînes d'outils coexistent (Maven et pnpm) : le `Makefile` les unifie (`make test`, `make lint`).
- ⚠️ Chaque application garde sa propre version de TypeScript quand l'outil l'impose (Expo SDK 58 : TypeScript 6). Les packages partagés restent compatibles avec les deux.
