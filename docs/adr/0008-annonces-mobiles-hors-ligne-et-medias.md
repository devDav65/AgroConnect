# ADR 0008 — Annonces sur mobile : stockage hors ligne, médias et navigation

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 6b (écrans des annonces, mobile et web)

## Contexte

Le backend des annonces (lot 6a, ADR 0007) est livré. Les producteurs publient depuis un Android modeste, souvent sur un réseau 2G/3G instable : il faut préparer une annonce hors ligne, l'envoyer au retour du réseau sans doublon, et garder consultables les données déjà chargées. CLAUDE.md §4.5 fixe le principe (brouillons et outbox dans `expo-sqlite`, `Idempotency-Key`, UUID côté client) mais pas les choix ci-dessous.

## Décisions (validées le 2026-12-03)

1. **Navigation** : trois onglets libellés avec icône : « Acheter » (recherche), « Vendre » (mes annonces et publication, **producteurs seulement**), « Compte ».
2. **Stockage local (option A)** : `expo-sqlite` pour les brouillons et la file d'envoi, et son module clé-valeur pour persister le cache TanStack Query (catalogue, dernières recherches, mes annonces). Pas d'AsyncStorage. Le cache persisté est effacé à la déconnexion.
3. **Position** : `expo-location`, toujours facultative ; permission demandée seulement au toucher de « Ajouter ma position » (vendeur) ou « Près de moi » (acheteur).
4. **Dates (option A)** : sélecteur natif `@react-native-community/datetimepicker`, avec les raccourcis « Maintenant » et « Sans date de fin ».
5. **File d'envoi** : seule la **création** d'annonce (photos comprises) passe par la file hors ligne. Modifier, mettre en pause, clôturer ou supprimer exige le réseau (pas de conflit de version différé). Une annonce n'est affichée comme publiée qu'après la réponse du serveur.
6. **Photos** : réduites sur le téléphone (1280 px, JPEG 0,7 ; le réencodage local ne conserve pas l'EXIF, le serveur réencode de nouveau), copiées dans le dossier de l'application jusqu'à l'envoi. Affichage par `expo-image` avec une clé de cache stable (identifiant du média), car l'URL signée change à chaque lecture.
7. **Web** : `<img>` simples ; la CSP `img-src` autorise l'origine du stockage (`S3_PUBLIC_ENDPOINT`, sinon `S3_ENDPOINT`). Pas de `next/image` (images déjà redimensionnées par le serveur, URL qui expirent).

Dépendances mobiles ajoutées (versions choisies par `npx expo install`, toutes disponibles dans Expo Go) : `expo-sqlite`, `expo-image-picker`, `expo-image-manipulator`, `expo-image`, `expo-file-system`, `expo-location`, `@react-native-community/datetimepicker`, `@shopify/flash-list`, `@tanstack/react-query-persist-client`, `@tanstack/query-async-storage-persister`.

## Conséquences

- Pas de _development build_ nécessaire pour ce lot.
- Les photos en attente occupent de la place sur le téléphone jusqu'à leur envoi ; elles sont supprimées après publication ou suppression du brouillon.
- Une annonce en file peut être refusée à l'envoi (ex. produit désactivé entre-temps) : elle passe « à corriger » avec le message du serveur.
