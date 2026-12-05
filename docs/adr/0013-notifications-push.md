# ADR 0013 — Notifications push (Firebase Cloud Messaging)

- **Statut** : accepté
- **Date** : 2026-12-05
- **Contexte du lot** : phase 3, lot 9c (suite de l'[ADR 0011](0011-messagerie-et-notifications.md))

## Contexte

Les notifications in-app existent depuis le lot 9a : le module `notification` enregistre une notification pour chaque événement métier, et les clients la lisent. Un producteur qui ne garde pas l'application ouverte ne voit donc ni un message, ni une offre, ni un changement de commande. La synthèse prévoit Firebase Cloud Messaging et des « informations utiles sans notifications excessives ». Les utilisateurs sont d'abord sur Android modeste. Le projet Firebase n'existe pas encore ; aucune clé ne doit être inventée.

## Décisions (validées le 2026-12-05)

1. **Fournisseur (D1-A)** : FCM directement, par le Firebase Admin SDK, derrière un port `PushSender`. Implémentations : `console` (dev, écrit dans les logs un résumé sans jeton complet), `fcm` (compte de service fourni par variable d'environnement, jamais dans Git). Sans fournisseur configuré, aucun push n'est envoyé ; l'in-app fonctionne normalement. Option écartée : service Expo Push (intermédiaire de plus, mêmes identifiants FCM nécessaires).
2. **Build mobile (D2-A)** : le push exige un _development build_ (`expo-dev-client`) ; il sera produit par EAS Build. `google-services.json` n'est pas versionné : `app.config.ts` le lit depuis la variable `GOOGLE_SERVICES_JSON` (chemin du fichier). Dans Expo Go, l'application fonctionne sans push.
3. **Types envoyés en push (D3-A)** : `MESSAGE_RECEIVED`, `OFFER_RECEIVED`, statut de commande (`ORDER_DELIVERED`, `ORDER_RECEIVED`, `PAYMENT_DECLARED`, `PAYMENT_CONFIRMED`, `ORDER_CANCELLED`), décision de vérification (`VERIFICATION_APPROVED`, `VERIFICATION_REJECTED`), litige (`DISPUTE_OPENED`, `DISPUTE_CLOSED`). Les autres types restent seulement in-app. Les messages d'une même conversation se remplacent sur le téléphone (même étiquette Android).
4. **Contenu (D4-A)** : titre et texte génériques, composés par le serveur en français (« Nouveau message de Kossi », « Nouvelle offre pour : maïs ») : jamais le contenu d'un message, un montant, une quantité ni un numéro de téléphone. Les données jointes se limitent au type et au sujet (`subjectType`, `subjectId`) pour ouvrir le bon écran, après connexion. Traduction en ewe et kabyè : plus tard, avec la langue enregistrée côté serveur.
5. **Plateformes (D5-A)** : Android seulement. iOS demandera un compte Apple Developer (clé APNs) : lot ultérieur.
6. **Appareils** : un appareil enregistré par session de l'application (`push_devices`, unique par session et par jeton ; enregistrer le même jeton depuis une autre session le déplace). Le jeton FCM est gardé en clair, car il faut le transmettre à FCM ; il n'est jamais renvoyé par l'API ni écrit en entier dans les logs. L'application l'enregistre après la connexion et à chaque démarrage (date de dernière vue), le retire à la déconnexion ou quand l'utilisateur coupe le push.
7. **Sessions** : un push n'est envoyé qu'aux appareils dont la session est active. Le module `notification` le demande à `identity` par une interface qu'il définit (`PushSessions`), implémentée par `identity` (même sens de dépendance que `SmsSender`, pas de cycle). Les appareils d'une session révoquée sont supprimés au premier envoi ; ceux qui ne se sont pas manifestés depuis 60 jours sont purgés chaque jour. Les jetons refusés par FCM (désinscrits ou invalides) sont supprimés.
8. **Fiabilité** : le push part après l'enregistrement de la notification in-app, hors transaction. Un échec d'envoi est journalisé mais ne fait pas rejouer l'événement (pas de doublon in-app) : le push est un rappel, la notification in-app fait foi.

## Conséquences

- Migration `push_devices`, endpoints `PUT` et `DELETE /api/v1/me/push-devices/current`.
- Nouvelles dépendances : Firebase Admin SDK (backend), `expo-notifications` et `expo-dev-client` (mobile).
- Nouvelles variables : `PUSH_PROVIDER` (`console` ou `fcm`), `FIREBASE_CREDENTIALS` (chemin du JSON du compte de service), `GOOGLE_SERVICES_JSON` (build mobile). `TODO(verify)` tant que le projet Firebase n'existe pas.
- Le web n'envoie pas de push (hors lot).
