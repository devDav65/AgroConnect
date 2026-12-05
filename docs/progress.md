# Journal d'avancement — AgriConnect Togo

## État actuel

- **Phase** : 3 — MVP commercial
- **Lot en cours** : 9c — Notifications push (FCM, Android) → **terminé, fusion après CI verte** (PR #17 ; envoi réel FCM à tester quand le projet Firebase existera)
- **Branche** : `phase3/lot9c-push-notifications`, créée depuis `main` à jour (après fusion de la PR #16)
- **Lot précédent** : 10c — Écrans de confiance, mobile et web → **fusionné via la PR #16** le 2026-12-05 (commit de fusion `ac4def3`), CI verte
- **Lots antérieurs** : 10b (PR #15), 10a (PR #14), 9b (PR #13), 9a (PR #12), 8b (PR #11), 8a (PR #10), 7 (PR #9), 6b (PR #8), 6a (PR #7), 1 (PR #1 et #2), 2 (PR #3), 3 (PR #4), 4 (PR #5) et 5 (PR #6) fusionnés ; branches supprimées
- **Convention de branches** : `phase2/lot3-…`, `phase2/lot4-…`, puis `phase3/lot5-…` à `phase3/lot11-…`

## Lot 9c — terminé, fusion après CI verte (PR #17), sauf l'envoi réel (notifications push, FCM, Android)

Commits sur `phase3/lot9c-push-notifications` : `1ae8397` (docs : lot 10c fusionné, plan, ADR 0013), `208cf04` (`feat(notification)`), `1d7d874` (client TS régénéré), `5d22218` (`feat(mobile)`), puis ce journal.

- **Backend** (V21) : table `push_devices`, un appareil par session de l'application ; un jeton enregistré par une autre session lui est retiré. `PUT` et `DELETE /api/v1/me/push-devices/current` (session lue dans le jeton d'accès). Port `PushSender` : `console` en dev (titre, texte et nombre d'appareils, jamais les jetons ; refusé en `prod`) et `fcm` (Firebase Admin SDK 9.12.0, compte de service lu depuis `FIREBASE_CREDENTIALS`). Le push part après le commit de la notification in-app, seulement pour les types retenus, avec un texte générique en français, et seulement vers les sessions actives (`PushSessions`, implémentée par `identity`). Les appareils des sessions révoquées et les jetons refusés par FCM sont supprimés ; ceux qui sont muets depuis 60 jours sont purgés chaque jour. Un push manqué est journalisé sans rejouer l'événement.
- **Mobile** : `expo-notifications` et `expo-dev-client` (`expo install`). `app.config.ts` lit `google-services.json` depuis `GOOGLE_SERVICES_JSON` (fichier ignoré par Git). Carte « Notifications push » dans « Compte » : explication avant toute demande d'autorisation, activation, désactivation, renvoi aux réglages si bloquées, « non disponibles » dans Expo Go. Dans l'espace connecté : réenregistrement à chaque démarrage, rotation du jeton suivie, appui sur un push → bon écran (données vérifiées), notifications in-app rafraîchies à réception. Déconnexion : appareil retiré avant la révocation de la session.

### Décisions du lot 9c

- D1-A à D5-A (voir le plan et l'ADR 0013).
- Envoi après le commit de l'écouteur, avec ses propres transactions : l'appel à FCM ne retient pas la transaction de la notification.
- Texte du push sans produit : le module `notification` ne lit pas le catalogue (le nom de l'autre partie est le seul détail).
- Guava épinglée en 33.8.0-jre (`dependencyManagement`) : la 33.6.0-jre apportée par `firebase-admin` 9.12.0 est touchée par CVE-2026-102554 (HIGH, déni de service à la désérialisation), relevée par Trivy en CI. À retirer quand `firebase-admin` apportera une version corrigée.
- `push-device.ts` (appels au serveur) séparé de `push.ts` (module natif) : la déconnexion ne charge pas `expo-notifications`.

### Tester le lot 9c

```bash
make up && make backend      # PUSH_PROVIDER=console par défaut en dev
```

1. Backend seul : se connecter, enregistrer un appareil (`PUT /api/v1/me/push-devices/current` avec `{"platform":"ANDROID","token":"test"}` dans Swagger), puis recevoir une offre ou un message : la ligne `[Push console]` apparaît dans les logs du backend.
2. Mobile dans Expo Go : « Compte » → carte « Notifications push » → « Non disponibles dans cette version » ; le reste de l'application fonctionne normalement.
3. **Quand le projet Firebase existera** : `google-services.json` dans `apps/mobile` (ou `GOOGLE_SERVICES_JSON`), build EAS de développement, backend avec `PUSH_PROVIDER=fcm` et `FIREBASE_CREDENTIALS=/chemin/compte-de-service.json` ; « Activer les notifications push » → autorisation → recevoir un message, téléphone verrouillé : texte générique, appui → conversation.

### Vérifications faites

- `./mvnw verify` : 332 tests verts (dont 10 nouveaux : 7 d'intégration sur le push, 3 unitaires sur la réponse FCM) ; Modulith vérifié ; JS : lint, typecheck et tests verts (14 tâches turbo, mobile 96 tests dont 13 nouveaux) ; Prettier ; `make gen-api` committé ; bundle Android exporté (`expo export`).
- `dev` réel : deux comptes, appareil enregistré (`204`, sans jeton `401`) ; demande d'achat puis offre : **un seul** push, pour l'offre (« Nouvelle offre — Test 9c Acheteur vous a fait une offre. »), la demande et son acceptation restent in-app ; jeton absent des logs ; retrait `204`.
- **Non fait** : envoi réel par FCM et réception sur téléphone (projet Firebase et compte Expo pour EAS Build à créer). `FcmPushSender` est vérifié par des tests unitaires (construction du message, jetons à oublier, refus de démarrer sans identifiants), pas contre FCM.

## Lot 9c — plan (notifications push, FCM)

Plan validé le 2026-12-05 ([ADR 0013](adr/0013-notifications-push.md)) : **D1-A** FCM par le Firebase Admin SDK ; **D2-A** _development build_ par EAS Build ; **D3-A** push seulement pour les messages, les offres, le statut des commandes, la décision de vérification et les litiges ; **D4-A** texte générique, sans contenu de message, montant ni numéro ; **D5-A** Android seulement. Le projet Firebase n'existe pas encore : tout est fait avec le fournisseur `console`, l'envoi réel attend les identifiants (`TODO(verify)`).

1. Docs : lot 10c fusionné, plan, ADR 0013. 2. `feat(notification)` : `push_devices`, endpoints de l'appareil courant, port `PushSender` (`console`, `fcm`), envoi après l'in-app pour les types retenus, sessions actives seulement, jetons invalides et appareils inactifs supprimés, tests. 3. Client TS régénéré. 4. `feat(mobile)` : `expo-notifications`, `expo-dev-client`, `app.config.ts`, permission expliquée depuis « Compte », enregistrement après connexion et à chaque démarrage, retrait à la déconnexion, appui → bon écran, textes. 5. Vérification, docs, PR.

## Lot 10c — fait, fusionné (PR #16) (écrans de confiance, mobile et web)

Commits sur `phase3/lot10c-trust-screens` : `7b22812` (docs : lot 10b fusionné, règle 13 de CLAUDE.md), `a3f41e5` (plan), `9a424fe` (`feat(shared)`), `206b649`, `4d6ffc7`, `8d945aa` (`feat(mobile)`), `71aed00` (`feat(web)` badge et signalement), `0f3ca92` (`feat(storage)` CORS du bucket privé en dev), `92b9f83` (`refactor(shared)` flux d'envoi des justificatifs), `ec663ef` (`feat(web)` vérification, évaluation, litiges), puis ce journal. Aucun changement d'API (`make gen-api` sans écart).

- **Partagé** : schémas zod du signalement, de l'évaluation et du litige, `canOfferDispute`, `canRequestVerification`, constantes des justificatifs (JPEG, 8 Mo, 1280 px, qualité 0,7), 16 codes d'erreur de modération, 7 types de notification (sujets `ACCOUNT`, `LISTING`, `DISPUTE`), et `sendVerification` (flux commun au mobile et au web : consentement, connexion vérifiée, URL pré-signée puis PUT direct vers le bucket privé, dépôt de la demande, purge des photos dans tous les cas).
- **Badge « Vérifié »** sur les cartes d'annonce et sur le bloc vendeur ou partie (annonce, demande, négociation, commande) avec la note moyenne publique et « Signaler ce compte » (absent pour soi-même sur mobile).
- **Contenus modérés** : annonce `REMOVED` (bandeau public, statut et motif pour le propriétaire sur mobile), message masqué (« Message masqué par la modération »), notifications de vérification, de retrait et de litige.
- **Signalement** : écran ou page avec motifs (radios), commentaire facultatif, désactivé hors ligne. Mobile : bouton sur l'annonce et la partie, appui long sur le message d'un autre. Web : liens sur l'annonce, la partie et le message.
- **Vérification d'identité** : statut (motif du refus), consentement, recto et verso facultatif, envoi direct au bucket privé.
  - Mobile : photo de l'appareil ou de la galerie (`exif: false`, pas de `saveToPhotos`), réduite et réencodée par `expo-image-manipulator`, gardée seulement dans `cache/identity-tmp/` ; copie du sélecteur supprimée ; dossier vidé après chaque envoi (réussi ou non), à l'ouverture et à la fermeture de l'écran, à la perte du réseau et au démarrage ; aperçu `expo-image` sans cache ; requête `moderation` jamais persistée.
  - Web : fichier redessiné dans un canvas (orientation appliquée, 1280 px, JPEG 0,7, sans métadonnées) et gardé en mémoire uniquement ; PUT `fetch` sans cookies ni referrer ; aperçu par URL `blob:` révoquée ; CSP `connect-src` et `img-src` avec l'origine du stockage.
  - Connexion exigée partout, aucune file d'attente : message « Connexion nécessaire… », bouton désactivé.
- **Évaluation** (commande `COMPLETED`) : 5 étoiles (zones de 48 dp), commentaire facultatif, règle de l'aveugle expliquée avec la date limite, notes publiées affichées.
- **Litiges** : carte sur la commande non annulée, création (10 à 1000 caractères), « Mes litiges », détail (statut, description, conclusion du support, rappel « médiation seulement »).
- **Backend** : `app.storage.private-bucket-upload-origins` (dev : `WEB_ALLOWED_ORIGINS`) pose au démarrage une règle CORS sur le bucket privé (PUT, en-tête `content-type`, origines listées) ; `PrivateBucketCorsIntegrationTest`.

- **Correctif après test sur téléphone** (`fix(mobile)`, avant la fusion) : après la connexion, l'application ouvrait « Signaler » sans cible (« Ce contenu ne peut pas être signalé »). Sans ancre, Expo Router prend comme écran de repli la première route disponible dans l'ordre des fichiers, et c'était `/report` depuis le lot 10c. Le `_layout` racine déclare maintenant `unstable_settings.anchor = '(app)/(tabs)'` ; test `login-redirect.test.tsx` sur le vrai `_layout` et toutes les routes réelles (connexion → accueil, déconnexion → écran de connexion).

- **Correctif annexe** (`fix(mobile)`) : les écrans `my-listings/[id]` et `my-listings/edit` (lot 6b) n'étaient pas déclarés dans le `_layout` racine, donc hors de la garde de connexion : un lien direct les ouvrait sans session (l'API refusait les données). Ils sont maintenant dans le groupe « connecté », avec leur titre ; test sur les liens directs sans session.

### Décisions du lot 10c

- D1-A, D2-A et D3 : voir le plan ci-dessous.
- `sendVerification` déplacé dans `packages/shared` (dépendances injectées) pour que le web et le mobile suivent exactement les mêmes règles.
- Après un échec d'envoi, les photos sont oubliées et doivent être reprises (rien n'est gardé, même en mémoire).
- Notification de retrait d'annonce sur le web : sans lien (le web n'a pas d'écran « mes annonces ») ; sur mobile, elle ouvre l'annonce du propriétaire.
- Web : se signaler soi-même n'est pas masqué sur les pages publiques ; le serveur refuse avec `REPORT_TARGET_INVALID`, message clair.

### Tester le lot 10c

```bash
make up && make backend && make web    # http://localhost:3000
make mobile                            # Expo Go (même Wi-Fi)
```

1. Web, compte acheteur : « Mon compte » → « Vérification d'identité » → cocher l'accord → choisir une photo (recto) → « Envoyer » : statut « En cours d'examen ». Dans l'admin (lot 10b), la pièce s'affiche ; « Valider » → badge « Vérifié » sur l'annonce et le bloc vendeur.
2. Mobile : même parcours depuis « Compte » (appareil photo puis galerie). Après l'envoi, la photo n'apparaît pas dans la galerie du téléphone. Mode avion : bandeau, boutons désactivés, photos déjà prises supprimées.
3. Annonce d'un autre → « Signaler cette annonce » → motif → envoyé ; un 2e signalement → « Vous avez déjà signalé ce contenu ».
4. Commande menée jusqu'à « Terminée » : « Votre évaluation » (étoiles) → la note de l'autre reste cachée jusqu'à sa propre évaluation.
5. Commande non annulée → « Ouvrir un litige » → description → page du litige « En cours de médiation » ; l'autre partie le voit dans « Mes litiges ».
6. Retirer l'annonce ou masquer un message depuis l'admin : bandeau « retirée », « Message masqué par la modération », notification.

### Vérifications faites

- `make test` : backend 322 tests verts (dont 2 nouveaux), JS vert (mobile 78 tests Jest, web 64 Vitest, shared avec les tests de `sendVerification`) ; `make lint` vert ; Prettier ; build de production du web ; `make gen-api` sans écart.
- `dev` réel (scénario scripté) : annonce avec photo → besoin → négociation → commande menée à `COMPLETED` ; évaluations (2e note refusée `RATING_ALREADY_EXISTS`, note de l'autre cachée puis publiée, moyenne publique 4,0) ; litige (2e refusé `DISPUTE_ALREADY_OPEN`, visible par l'autre partie) ; signalements de message, compte et annonce (doublon `REPORT_ALREADY_EXISTS`, soi-même et sa propre annonce `REPORT_TARGET_INVALID`).
- Web en production (`next start`) avec une vraie session : page de vérification avec CSP `connect-src 'self' http://localhost:8333` ; ticket d'envoi `201` + `Cache-Control: no-store` ; PUT depuis l'origine du web `200` avec `Access-Control-Allow-Origin: http://localhost:3000` ; préflight depuis une autre origine `403` ; même objet sans signature `403` ; demande `PENDING` affichée ; commande (évaluation, litige, « Signaler ce compte », note), litiges, signalement (type invalide `404`), annonce, conversation ; BFF : doublons `409` avec code, origine étrangère `403`.
- **Non fait** :
  - **Android (émulateur modeste)** : l'émulateur `AgriConnect_Modest` (2 Go, Android 16) démarre et accepte adb, mais le premier build natif exige le NDK 27.1 (≈ 1,1 Go), et son téléchargement s'est bloqué à 231 Mo (même lenteur réseau qu'au lot 4). À refaire quand le NDK sera installé (`sdkmanager "ndk;27.1.12297006"`), ou directement sur téléphone.
  - iPhone et téléphone Android réel : par le propriétaire (parcours ci-dessus).
  - Sélection réelle d'un fichier dans un navigateur : le réencodage canvas est couvert par le code et `scaledSize` par un test, mais pas par un clic dans un vrai navigateur.

## Lot 10c — plan (écrans de confiance, mobile et web)

Plan validé le 2026-12-04, s'appuie sur les endpoints du lot 10a ([ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md)), sans changement d'API.

- **D1-A** : sur le web, la pièce d'identité est réduite (1280 px) et réencodée en JPEG dans un canvas (EXIF retirées), puis envoyée par le navigateur directement au bucket privé par l'URL pré-signée : origine du stockage dans `connect-src`, règle CORS sur le bucket en dev (`TODO(verify)` en prod).
- **D2-A** : pas d'écran de profil public ; le « profil » est le bloc du vendeur ou de la partie (nom, badge « Vérifié », note moyenne, « Signaler ce compte »).
- **D3** : test Android sur l'émulateur `AgriConnect_Modest` avec un build de debug (`expo run:android`, dossier `android/` non versionné) ; iPhone et téléphone Android réel par le propriétaire.
- **Justificatifs (mobile)** : photo réencodée (1280 px, JPEG 0,7, sans EXIF) dans `cache/identity-tmp/`, jamais dans la galerie, le cache persisté, l'outbox ni SQLite ; dossier vidé après l'envoi (réussi, échoué ou annulé), à l'ouverture de l'écran et au démarrage ; connexion exigée, pas de file d'attente.

1. Docs : plan. 2. `feat(shared)` codes d'erreur, types de notification, schémas, textes. 3. `feat(mobile)` badge, `REMOVED`, messages masqués, notifications, signalement. 4. `feat(mobile)` vérification d'identité. 5. `feat(mobile)` évaluation et litiges. 6. `feat(web)` badge, `REMOVED`, messages masqués, notifications, signalement. 7. `feat(web)` vérification d'identité, évaluation et litiges. 8. Vérification, test Android, docs, PR.

## Lot 10b — fait, fusionné (PR #15) (back-office de modération)

Commits sur `phase3/lot10b-admin-moderation` : `4347812` (docs : état du lot 10a), `6d173d0` (docs : plan), `82fa237` (`test(admin)` : accès refusés, audit, `no-store`), `76b527e` (`feat(admin)` : écrans), puis ce journal.

- **Backend** (aucun changement d'API) : `ModerationAccessIntegrationTest`, soit 14 endpoints × 4 rôles internes, plus un jeton utilisateur et l'absence de jeton. Contenu des entrées d'audit vérifié (acteur, IP, avant/après, motif) pour un refus de vérification, un retrait d'annonce et une clôture de litige. La conclusion d'un litige est désormais journalisée. Les URL des pièces d'identité demandent `Cache-Control: no-store` (`ObjectStorage.presignGetNoStore`).
- **Vérifications d'identité** (`/verifications`, `verification:review`) : file filtrable (par défaut les demandes en attente, les plus anciennes d'abord) ; fiche avec consentement, décision et pièces par URL signée de 5 minutes, retirées de la page à l'expiration ; « Valider », ou « Refuser » avec un motif obligatoire de 3 à 300 caractères, montré à l'utilisateur.
- **Signalements** (`/reports`, `report:review`) : file filtrable par statut (par défaut ouverts) et par type de contenu ; fiche avec le contenu signalé, le message et ses 5 précédents (consultation journalisée par le backend) et le nombre de signalements ouverts sur le même contenu. Mesures selon le type de contenu : classer sans suite (note facultative), retirer l'annonce, masquer le message, suspendre le compte (avec `user:suspend` en plus), avec un motif obligatoire pour toute mesure.
- **Litiges** (`/disputes`, `dispute:manage`) : file filtrable (par défaut ouverts) ; fiche avec la commande (statut, montant en FCFA, date de fin) ; « Clore : accord trouvé » ou « Clore : non fondé », avec une conclusion obligatoire de 3 à 1000 caractères, montrée aux deux parties. Rappel affiché : médiation seulement.
- **Tableau de bord** : carte « À traiter » (vérifications en attente, signalements et litiges ouverts), avec un compteur par permission.
- **Menu** : « Vérifications d'identité », « Signalements », « Litiges », chacun selon sa permission (MODERATOR : vérifications et signalements ; SUPPORT : litiges). Pages protégées (`Accès refusé`), identifiant invalide → 404.

### Décisions du lot 10b

- Un seul commit `feat(admin)` pour les trois écrans au lieu de trois : ils partagent les mêmes fichiers (menu, schémas, textes, composants de file et de décision).
- Les files s'ouvrent sur les éléments à traiter ; « Tous » se transmet par `status=ALL`, pour que la pagination garde le filtre.
- La fiche d'une vérification redemande des URL à chaque affichage (après une décision aussi) : chaque affichage est donc une consultation journalisée, ce qui est exact.
- Codes produit et identifiants (commande, décideur) affichés bruts : pas de libellé catalogue dans ces fiches pour l'instant.

### Tester le lot 10b

```bash
make up && make backend && make admin   # http://localhost:3001
```

1. Avec un compte `MODERATOR` (MFA) : le menu montre « Vérifications d'identité » et « Signalements », pas « Litiges » ; `/disputes` affiche « Accès refusé ».
2. `/verifications` → ouvrir une demande en attente : la pièce s'affiche, et « Journal d'audit » montre `VERIFICATION_DOCUMENTS_VIEWED`. Après 5 minutes, l'image disparaît, puis « Afficher de nouveau » la recharge. « Refuser » sans motif est bloqué ; avec un motif, l'action `VERIFICATION_REJECTED` (motif dans « Après ») apparaît dans le journal.
3. `/reports` → signalement d'annonce : « Retirer l'annonce » exige un motif ; le signalement passe à « Mesure prise », et le journal montre `LISTING_REMOVED`.
4. Avec un compte `SUPPORT` : seulement « Litiges » ; clôture avec conclusion → `DISPUTE_RESOLVED` (conclusion dans « Après »).
5. Tableau de bord : carte « À traiter » adaptée au rôle.

### Vérifications faites

- `./mvnw verify` : 320 tests verts (dont 14 nouveaux) ; JS : lint, typecheck et tests verts (14 tâches turbo, admin 28 tests Vitest) ; Prettier ; build de production de l'admin ; `make gen-api` sans écart.
- `dev` réel, avec des jetons admin signés comme dans les tests (sans repasser par la MFA) pour deux comptes créés par `POST /api/v1/admin/admins` : menus et accès refusés corrects pour MODERATOR et SUPPORT ; carte « À traiter » ; fiche de vérification : `<img>` vers `http://localhost:8333/agriconnect-dev-identity/…?response-cache-control=no-store&…X-Amz-Expires=300…`, page `Cache-Control: no-store`, image `Cache-Control: no-store`, même URL sans signature refusée (403), une entrée `VERIFICATION_DOCUMENTS_VIEWED` par affichage ; fiches de signalement et de litige complètes ; UUID invalide 404 ; sans session, redirection vers `/login`.
- **Non fait** : clics dans un vrai navigateur (boîtes de dialogue et actions serveur). Les actions serveur sont couvertes par des tests Vitest (validation, corps envoyés, refus du backend) et les endpoints par les tests d'intégration ; parcours manuel ci-dessus.

## Lot 10b — plan (back-office de modération)

Plan validé le 2026-12-04, s'appuie sur les endpoints du lot 10a ([ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md)).

- **D1-A** : les pièces d'identité s'affichent par l'URL signée de 5 minutes (`<img>`, `no-referrer`, page dynamique) ; la CSP de l'admin autorise l'origine du stockage (`S3_PUBLIC_ENDPOINT`, sinon `S3_ENDPOINT`) dans `img-src` ; l'URL signée demande `Cache-Control: no-store`.
- **D2-A** : carte « À traiter » du tableau de bord (vérifications en attente, signalements et litiges ouverts), chaque compteur selon sa permission, à partir du `totalElements` des listes existantes.
- **D3** : motif obligatoire pour refuser, retirer, masquer et suspendre ; conclusion obligatoire pour clore un litige ; note facultative pour classer sans suite ; pas de motif pour valider.

1. Docs : plan. 2. `test(admin)` accès refusé sur chaque endpoint de modération pour chaque rôle interne sans la permission, entrées d'audit vérifiées. 3. `feat(admin)` revue des vérifications d'identité. 4. `feat(admin)` traitement des signalements. 5. `feat(admin)` médiation des litiges, carte « À traiter ». 6. Vérification, docs, PR.

## Lot 10a — fait, fusionné (PR #14) (confiance : backend)

Commits sur `phase3/lot10a-moderation-backend` : `e0c67e2` (docs : plan, ADR 0012), `7df7394` (vérification d'identité), `f202f2d` (signalements et modération), `356fdc8` (évaluations et litiges), puis docs et client TS régénéré.

- **Vérification d'identité** (V18) : bucket privé séparé `S3_PRIVATE_BUCKET` (deux instances de `ObjectStorage`, la privée qualifiée), table `private_documents` distincte de `media`, réencodage sans métadonnées, consentement versionné, une demande en attente par compte, décision de l'équipe (`verification:review`) avec notification, consultation des pièces par URL de 5 min journalisée, purge 30 jours après la décision. API publique `identity.AccountVerification` pour le statut du compte.
- **Signalements et modération** (V19) : annonce, besoin ouvert, message ou compte visible de l'appelant ; un signalement ouvert par contenu, 10 par heure. Back-office : file, fiche (message + 5 précédents, consultation journalisée), classement, retrait d'annonce (`REMOVED`, définitif, motif au vendeur, notification `LISTING_REMOVED`), masquage de message (`hidden`), suspension. Une mesure clôt tous les signalements ouverts du même contenu. API publiques `marketplace.MarketplaceModeration`, `messaging.MessageModeration`, `PublicProfiles.requireUserAccount`.
- **Évaluations à l'aveugle** (V20) : commande `COMPLETED`, 1 à 5 étoiles, une fois, dans les 14 jours ; publiées quand les deux ont évalué ou après 14 jours (tâche horaire) ; résumé public par utilisateur (`GET /api/v1/users/{id}/ratings`, sans compte).
- **Litiges** (V20) : commande non annulée, jusqu'à 30 jours après sa fin, un ouvert à la fois ; médiation par le support (`dispute:manage`), clôture `RESOLVED` / `REJECTED` avec conclusion, notifiée et journalisée. API publique `trade.TradeLookup.orderFor` / `order` (date de fin lue dans l'historique des statuts).

### Décisions du lot 10a

- Énumérations des signalements et des litiges exposées par une interface nommée `codes` du module `moderation` (comme `identity`), vue d'un litige (`DisputeView`) dans le package racine : le module `admin` ne dépend que d'API publiques (`ModularityTest` vert).
- Une évaluation ne peut plus être déposée après 14 jours : sinon la seconde partie pourrait évaluer en connaissant la première, publiée entre-temps.
- La pièce d'identité est confirmée au moment du dépôt de la demande (pas d'endpoint de confirmation séparé) ; l'utilisateur ne peut jamais relire ses pièces.
- Le texte du message signalé reste lisible par l'équipe même après suppression par l'auteur ou masquage (preuve), uniquement par la fiche journalisée.

### Problèmes connus / reste à faire

- **Écrans** (lot 10c) : libellés du statut d'annonce `REMOVED` et de `removalReason`, messages masqués, nouveaux types de notification, nouveaux codes d'erreur à ajouter à `KNOWN_ERROR_CODES` et à traduire. Sans eux, une annonce retirée afficherait une clé brute ; aucune action de modération n'est possible avant le back-office (lot 10b).
- TODO(verify) : texte du consentement (`identity-2026-12`) et liste des pièces d'identité acceptées.
- Prod : provisionner le bucket privé `S3_PRIVATE_BUCKET` avec un accès restreint (lot déploiement).

### Tester le lot 10a

1. `make up`, puis `make backend` (le bucket `agriconnect-dev-identity` est créé au démarrage) ; Swagger : http://localhost:8080/swagger-ui.html, tags « Vérification d'identité », « Signalements », « Évaluations », « Litiges », « Back-office — … ».
2. Acheteur : `POST /api/v1/me/verification/documents` → `PUT` de la photo sur `uploadUrl` → `POST /api/v1/me/verification {frontDocumentId, consent: true}` → `PENDING`. L'URL sans signature est refusée (403).
3. `POST /api/v1/reports {targetType: "LISTING", targetId, reason: "WRONG_INFO"}` → `201`, puis `409 REPORT_ALREADY_EXISTS` ; sur sa propre annonce → `422 REPORT_TARGET_INVALID`.
4. Commande menée jusqu'à `COMPLETED`, puis `POST /api/v1/orders/{id}/rating` par l'acheteur : le vendeur ne voit rien (`theirs: null`) tant qu'il n'a pas évalué ; ensuite `GET /api/v1/users/{vendeur}/ratings` (sans jeton).
5. `POST /api/v1/orders/{id}/disputes {description}` → l'autre partie le voit dans `/api/v1/me/disputes` et reçoit `DISPUTE_OPENED`.
6. Endpoints `/api/v1/admin/verifications|reports|disputes` : couverts par les tests d'intégration (jetons admin signés) ; en dev, il faut un compte admin (`BOOTSTRAP_ADMIN_*`) et la MFA.

### Vérifications faites

- `./mvnw verify` : 306 tests verts (Testcontainers), dont `IdentityVerificationApiIntegrationTest` (2), `ReportApiIntegrationTest` (4), `RatingAndDisputeApiIntegrationTest` (3), matrices de permissions mises à jour, `ModularityTest`.
- JS : typecheck, lint et tests verts (14 tâches turbo) après régénération du client TS.
- HTTP réel sur le backend `dev` (V18 à V20 appliquées) : bucket privé créé, URL d'envoi signée vers `agriconnect-dev-identity`, consentement exigé, lecture non signée 403, pièce invisible via `/media` (404), signalement (201, doublon 409, sien 422), commande complète, litige ouvert (notification à l'autre partie), évaluations cachées puis publiées, résumé public (1 évaluation, moyenne 5.0).

## Lot 10a — plan (confiance : backend)

Découpage validé : 10a backend, 10b back-office, 10c écrans mobile et web. Décisions D1-A, D2-B, D3-A, D4-A ([ADR 0012](adr/0012-confiance-verification-signalements-evaluations-litiges.md)).

1. Docs : ADR 0012, plan. 2. `feat(moderation)` vérification d'identité (bucket privé, consentement, revue, purge à 30 jours). 3. `feat(moderation)` signalements et actions de modération (retrait d'annonce `REMOVED`, masquage de message, contexte de 5 messages, audit). 4. `feat(moderation)` évaluations à l'aveugle et litiges. 5. Vérification, client TS régénéré, docs, PR.

## Lot 9b — fait (écrans de messagerie et de notifications)

Commits sur `phase3/lot9b-messaging-screens` : `114bcec` (docs : plan), `3355930` (`feat(shared)`), `533be7d` (`feat(mobile)`), `8a4ead0` (`feat(web)`), puis ce journal.

- **Shared** : schéma du texte d'un message, liste des types de notification, message « Lu » (`readReceiptMessageId`), 4 codes `CONVERSATION_*`/`MESSAGE_*` traduits (mobile et web).
- **Mobile** : écrans « Messages » (liste, conversation en FlashList inversée), « Notifications » (texte composé selon le type, « Tout marquer comme lu », appui → écran concerné) ; entrée « Notifications (n nouvelles) » dans les onglets Acheter, Vendre et Compte ; « Messages » dans Acheter (acheteurs), Vendre et Compte ; « Écrire à … » sur la fiche d'une demande ciblée et d'une négociation. Rafraîchissement seulement quand l'écran est affiché et l'application au premier plan (10 s conversation, 60 s compteur). Messagerie et notifications **jamais persistées** sur le téléphone.
- **Web** : `/account/messages`, `/account/messages/[id]` (pages plus anciennes par `?page=`), `/account/notifications`, compteur dans la navigation du compte ; rechargement par `router.refresh()` quand l'onglet est visible et en ligne. Route handlers : `POST /api/me/conversations`, `POST /api/me/conversations/[id]/messages` (clé d'idempotence générée par le navigateur, une par message), `POST /api/me/conversations/[id]/read`, `DELETE /api/me/messages/[id]`, `POST /api/me/notifications/[id]/read`, `POST /api/me/notifications/read-all`.

### Décisions du lot 9b

- D1-A : envoi désactivé hors ligne, texte conservé. D2-A : pas de nouvel onglet. D3 : depuis une commande, passer par la négociation liée.
- Web : pas de route de lecture supplémentaire dans le BFF ; les pages sont des server components rechargées à intervalle régulier.
- Une conversation lue ne marque pas sa notification comme lue (les deux restent indépendantes ; « Tout marquer comme lu » existe).

### Tester le lot 9b

1. `make up`, `make backend`, `make web` (ou build de production) et `make mobile`.
2. Web : acheteur → fiche d'une demande ciblée → « Écrire à … » → envoyer un message ; vendeur (autre navigateur) → « Notifications (2 nouvelles) » dans le menu, « Messages » → conversation (message reçu en 10 s au plus) → répondre ; l'acheteur voit « Lu » sous son message ; supprimer son message.
3. Mobile (Expo Go) : mêmes étapes depuis l'onglet Acheter ou Vendre ; mode avion → bouton « Envoyer » désactivé, texte gardé.

### Vérifications faites

- Shared 87, mobile 54, web 50, admin 18 tests verts ; `make lint` vert ; bundle Android exporté.
- Parcours réel sur le build de production web + backend `dev` : bouton « Écrire à … », ouverture par le BFF, Origin étrangère 403, rejeu idempotent, pastille « Notifications (2 nouvelles) », liste et non-lus, texte des notifications, « Lu », suppression (403 puis 200, « Message supprimé »), « Tout marquer comme lu », tiers 404. Aucune erreur dans les logs.
- **Pas testé sur téléphone** (comme les lots précédents) : parcours mobile ci-dessus à faire par toi.

## Lot 9b — plan (écrans de messagerie et de notifications)

1. Docs. 2. `feat(shared)` : codes `CONVERSATION_*`/`MESSAGE_*` traduits, schéma du texte d'un message, cible d'une notification. 3. `feat(mobile)` : liste des conversations, conversation (rafraîchie toutes les 10 s à l'écran, lue à l'ouverture, suppression de ses messages), notifications (texte composé selon le type, tout marquer comme lu), « Écrire à … » sur les fiches de demande et de négociation, entrée « Notifications » avec pastille (60 s). 4. `feat(web)` : `/account/messages`, `/account/messages/[id]`, `/account/notifications`, BFF, pastille dans la navigation. 5. Vérification, docs, PR.

Décisions validées : **D1-A** envoi désactivé hors ligne (texte conservé) ; **D2-A** entrée « Notifications » avec pastille dans les onglets Acheter et Vendre et le profil, pas de nouvel onglet ; **D3** depuis une commande, on passe par la négociation liée (pas de changement backend).

## Lot 9a — plan (messagerie et notifications in-app, backend)

1. Docs : ADR 0011, plan. 2. `feat(messaging)` : V16, conversations liées à une demande d'achat (acheteur et vendeur), messages texte (1 000 caractères, suppression logique par l'auteur), accusés de lecture, `Idempotency-Key`, 30 messages par minute, permission `message:write`. 3. `feat(notification)` : registre d'événements Spring Modulith, événements de `marketplace`, `trade` et `messaging`, notifications in-app (liste, compteur de non-lus, lecture), une seule non lue par conversation, purge à 90 jours. 4. Vérification, client TS régénéré, docs, PR.

Hors lot : écrans (9b) ; push FCM (9c, projet Firebase requis) ; SMS et e-mail de notification ; photos dans les messages ; signalements (lot 10).

## Lot 9a — fait (messagerie et notifications in-app, backend)

Commits sur `phase3/lot9a-messaging-backend` : `978d571` (docs : plan, ADR 0011), `89f8c2b` (`feat(messaging)`), `59e9db8` (`feat(notification)`), puis docs et client TS régénéré.

- **Messagerie** (V16) : une conversation par demande d'achat et vendeur (demande ciblée : vendeur de l'annonce ; besoin ouvert : producteur qui a fait une proposition, via `trade.TradeLookup`). Messages texte de 1 000 caractères au plus, suppression logique par l'auteur, accusés de lecture, nombre de non-lus, `Idempotency-Key`, 30 messages par minute, permission `message:write`.
- **Notifications in-app** (V17) : événement public `NotificationRequested` publié par `marketplace`, `trade` et `messaging`, traité après le commit par `notification` (`@ApplicationModuleListener`, registre d'événements JPA de Spring Modulith, nouvelle dépendance `spring-modulith-starter-jpa`). Une seule notification non lue par conversation, purge à 90 jours. Endpoints `/api/v1/me/notifications`.

### Décisions du lot 9a

- **Sens de l'événement inversé** par rapport à la formulation initiale de l'ADR (cycle `identity` → `notification` sinon) : détaillé dans les Conséquences de l'ADR 0011.
- Schéma du registre copié du fichier officiel `schemas/v2/schema-postgresql.sql` de `spring-modulith-events-jdbc` 2.2.0 (la variante JPA n'en fournit pas) ; publications supprimées une fois traitées, rejouées au redémarrage.
- Les nouveaux codes d'erreur (`CONVERSATION_*`, `MESSAGE_*`) seront ajoutés à `KNOWN_ERROR_CODES` et traduits au lot 9b, avec les écrans.

### Tester le lot 9a

1. `make up`, puis `make backend` ; Swagger : http://localhost:8080/swagger-ui.html, tags « Messagerie » et « Notifications ».
2. Deux comptes (producteur avec une annonce, acheteur) ; l'acheteur envoie une demande : `GET /api/v1/me/notifications` du producteur → `PURCHASE_REQUEST_RECEIVED`.
3. `POST /api/v1/conversations {"purchaseRequestId": …}` (201, puis 200 côté vendeur), deux messages de l'acheteur : le vendeur voit `unreadCount: 2` et **une** notification `MESSAGE_RECEIVED` avec `occurrences: 2`.
4. `POST /conversations/{id}/read` (vendeur) → `otherLastReadAt` côté acheteur ; `DELETE /messages/{id}` par le vendeur → `403`, par l'auteur → `deleted: true` ; un tiers → `404`.

### Vérifications faites

- `./mvnw verify` : 297 tests verts (Testcontainers), dont `MessagingApiIntegrationTest`, `NotificationApiIntegrationTest`, `ModularityTest` (pas de cycle).
- JS : typecheck, lint et tests verts (14 tâches turbo) ; client TS régénéré.
- HTTP réel sur le backend `dev` (V16 et V17 appliquées) : notification de demande, ouverture puis réouverture (201/200), rejeu idempotent, non-lus, regroupement (`occurrences: 2`), accusé de lecture, suppression (403 puis 200), tiers 404, `read-all`. Registre vide après traitement, aucun texte de message dans les logs.

## Lot 8b — fait (écrans de négociation et de commandes)

Plan validé le 2026-12-03. Commits sur `phase3/lot8b-trade-screens` :

1. `docs` : plan.
2. `feat(shared)` : `offerSchema(today)`, `cancelOrderSchema`, `offerTotalXof` (arrondi comme le serveur), `orderActions` (mêmes règles que le serveur), 12 codes d'erreur du module trade traduits sur mobile et web. `fix(shared)` : pas de littéraux BigInt (l'admin cible une version antérieure à ES2020).
3. `feat(mobile)` :
   - fiche d'une demande : « Faire une offre » (demande acceptée), « Proposer mon produit » (besoin, producteur, choix d'une annonce publiée du même produit), « Voir les propositions reçues » (besoin, acheteur), ou « Voir la négociation » ;
   - écran de négociation : fil des offres, « À vous de répondre », accepter (confirmation avec le total), contre-proposer (prérempli avec la dernière offre), rompre ;
   - « Mes négociations » (filtre par statut), « Mes achats » / « Mes ventes » ;
   - fiche d'une commande : prix convenu, paiement « déclaré hors plateforme », historique, actions possibles seulement, annulation avec motif ;
   - en ligne seulement, même `id` et même `Idempotency-Key` par écran (une clé par contre-offre) ; listes consultables hors ligne depuis le cache.
4. `feat(web)` : mêmes parcours sous `/account/negotiations`, `/account/negotiations/new`, `/account/negotiations/[id]`, `/account/orders` (achats, ventes), `/account/orders/[id]` ; BFF `/api/me/negotiations` (+ `[id]/offers`, `[id]/break`, `[id]/accept`) et `/api/me/orders/[id]/[action]` (Origin, validation zod) ; menu « Mes négociations » et « Mes commandes » pour les acheteurs et producteurs.

### Décisions du lot 8b

- Une négociation déjà ouverte pour la même demande et la même annonce (`NEGOTIATION_ALREADY_EXISTS`) : le mobile ouvre cette négociation ; le web affiche les négociations de la demande.
- Les déclarations (livraison, réception, paiement) demandent une confirmation explicite ; l'annulation demande un motif.
- Le prix de la commande est présenté comme « prix convenu », distinct du prix demandé (annonce) et du prix proposé (offres).

### Tester le lot 8b

- `make up`, `make backend`, `make web`, `make mobile`. Deux comptes : un producteur avec une annonce publiée, un acheteur.
- Acheteur : demande ciblée ; producteur : l'accepte. Acheteur : fiche de la demande → « Faire une offre ». Producteur : « Mes négociations » → contre-proposer. Acheteur : « Accepter cette offre » → fiche de la commande.
- Puis « J'ai payé » (acheteur), « J'ai livré » (vendeur), « J'ai reçu la marchandise » (acheteur), « J'ai reçu le paiement » (vendeur) → « Terminée ». Ou « Annuler la commande » avec un motif → quantité rendue à l'annonce.
- Besoin : acheteur publie un besoin ; producteur : « Besoins des acheteurs » → fiche → « Proposer mon produit ».
- Mode avion (mobile) : listes visibles depuis le cache, actions désactivées.

### Vérifications faites

- `make test` : backend 292 tests ; JS (shared 81, mobile 51, web 45, admin 18) verts. `make lint` vert ; `make gen-api` sans écart ; bundle Android (`expo export`) construit ; build de production web.
- Parcours réel par le BFF du build de production web (cookies, Origin) : pages de demande, d'offre, de négociation et de commande ; ouverture, rejeu idempotent, Origin étrangère refusée (`403`), contre-offre, acceptation d'une version périmée refusée (`409`), commande menée jusqu'à « Terminée », `404` pour un tiers, proposition d'un producteur sur un besoin et lien « Voir la proposition reçue » côté acheteur.
- **À faire de ton côté** : parcours sur téléphone (mobile), comme pour les lots précédents.

## Lot 8a — fait (négociation et commandes, backend)

Plan validé le 2026-12-03. Commits sur `phase3/lot8a-trade-backend` :

1. `docs` : ADR 0010 et plan.
2. `feat(trade)` : V15 (`negotiations`, `offers`, `orders`, `order_status_history`, `listings.sold_out`, permissions `negotiation:write` et `order:write` pour PRODUCER et BUYER). Négociation ouverte avec une première offre sur une demande ciblée acceptée (acheteur ou vendeur) ou sur un besoin ouvert (producteur avec son annonce du même produit) ; offres alternées ; rupture ; expiration après 14 jours sans offre. `TradeSupport` (racine de marketplace) expose au module trade les faits d'une demande et d'une annonce, et la réservation du stock. 6 tests d'intégration.
3. `feat(trade)` : acceptation de la dernière offre de l'autre partie → commande `CONFIRMED` et quantité réservée sous verrou de ligne (annonce clôturée et `sold_out` à zéro) ; livraison (vendeur), réception (acheteur), paiement hors plateforme déclaré (acheteur) puis confirmé (vendeur), `COMPLETED` quand la commande est reçue et payée ; annulation avant livraison qui rend le stock et republie l'annonce. 4 tests d'intégration, dont deux acceptations simultanées (une seule commande, jamais de survente).
4. `docs` : client TS régénéré, `data-model.md`, `api-conventions.md`, `security.md` (matrice des permissions complétée avec celles du lot 7).

### Décisions du lot 8a

- Une seule négociation par couple (demande, annonce) ; un besoin ouvert peut donc recevoir des négociations de plusieurs producteurs.
- Annonce en pause, clôturée ou expirée : `409 LISTING_UNAVAILABLE` à l'ouverture et à l'acceptation (au lot 7, une demande sur une annonce indisponible renvoyait `404 LISTING_NOT_FOUND`, inchangé).
- Stock insuffisant à l'acceptation : `409 STOCK_INSUFFICIENT`, rien n'est conclu, la négociation reste ouverte pour une contre-offre.
- Codes d'erreur du module trade pas encore ajoutés à `KNOWN_ERROR_CODES` ni traduits : ce sera fait avec les écrans (lot 8b).

### Tester le lot 8a

- `make up`, `make backend` (applique V15), Swagger http://localhost:8080/swagger-ui.html, sections « Négociations » et « Commandes ».
- Producteur : annonce publiée ; acheteur : demande ciblée ; producteur : l'accepte.
- Acheteur : `POST /api/v1/negotiations` `{ purchaseRequestId, offer: { quantity, unitPriceXof } }` ; producteur : `POST /negotiations/{id}/offers` `{ offer, version }` ; acheteur : `POST /negotiations/{id}/accept` `{ offerId, version }` → commande, quantité de l'annonce diminuée.
- Puis `/orders/{id}/declare-payment`, `/deliver`, `/receive`, `/confirm-payment` → `COMPLETED` ; ou `/cancel` `{ reason, version }` → quantité rendue.

### Vérifications faites

- `./mvnw verify` : 292 tests verts (dont `ModularityTest`). `make lint` et typecheck JS verts ; `make gen-api` régénère le client (négociations et commandes).
- Parcours HTTP réel sur le backend `dev` : ouverture et rejeu idempotent (même négociation), contre-offre, acceptation (annonce épuisée → clôturée et absente de la recherche publique), livraison déclarée par l'acheteur refusée (`403 ORDER_NOT_ALLOWED`), annulation par le vendeur (quantité rendue, annonce republiée), `404` pour un tiers.

## Lot 7 — fait (demandes d'achat)

Plan validé le 2026-12-03. Commits sur `phase3/lot7-purchase-requests` :

1. `docs` : ADR 0009 et plan.
2. `feat(marketplace)` : V14 `purchase_requests` + historique, demandes ciblées (`PENDING` → `ACCEPTED`/`DECLINED`/`CANCELLED`/`EXPIRED`) et besoins ouverts (`OPEN` → `CLOSED`/`EXPIRED`), droits `purchase-request:create` (BUYER) et `:respond` (PRODUCER), une seule demande en attente par acheteur et annonce, `Idempotency-Key`, 30 créations par heure, expiration planifiée, 11 tests d'intégration (refus à un tiers, à un rôle non autorisé, à l'autre partie). Client TS régénéré.
3. `feat(shared)` : schémas zod (demande ciblée, besoin), codes d'erreur traduits sur mobile et web.
4. `feat(mobile)` : « Demander ce produit » sur la fiche d'une annonce, « Publier un besoin », « Mes demandes d'achat » (onglet Acheter), « Demandes reçues » (accepter, refuser) et « Besoins des acheteurs » (onglet Vendre), fiche d'une demande. En ligne seulement, même `id` et même `Idempotency-Key` pour tous les essais d'un écran.
5. `feat(web)` : bouton « Demander ce produit » sur `/annonces/[id]`, pages `/account/requests` (mes demandes, nouvelle demande ou besoin, fiche), `/account/requests/received` et `/account/needs` (liens du menu selon les rôles), écritures par `/api/me/purchase-requests/**` (Origin, cookies).

### Décisions du lot 7

- Pages web dans l'espace compte (`/account/requests`, `/account/needs`) plutôt que `/demandes` et `/besoins` : protection, rafraîchissement des jetons et menu déjà en place.
- Accepter une demande n'a pas d'autre effet (ni réservation de stock, ni commande) : la suite est au lot 8 (offres, négociation, commandes).
- Un compte producteur et acheteur voit aussi ses propres besoins dans « Besoins des acheteurs » (avec l'action « Fermer ce besoin »).
- Annonce indisponible : `404 LISTING_NOT_FOUND` (comme sa fiche), pas de code dédié.

### Tester le lot 7

- `make up`, `make backend` (applique V14), puis `make web` et `make mobile`.
- Deux comptes : un producteur avec une annonce publiée, un acheteur (OTP dans les logs du backend).
- Acheteur, mobile : fiche de l'annonce → « Demander ce produit » → quantité, prix proposé (facultatif), date, message → « Envoyer ». Renvoyer la même demande → message « déjà une demande en attente ». Onglet Acheter → « Mes demandes d'achat » → « Publier un besoin ».
- Producteur, mobile : onglet Vendre → « Demandes reçues » → accepter ou refuser ; « Besoins des acheteurs » → filtre par région.
- Web : `/annonces/<id>` → « Demander ce produit » (connexion demandée si besoin), puis `/account/requests`, `/account/requests/received`, `/account/needs`.
- Mode avion (mobile) : listes consultables depuis le cache, envoi et actions désactivés avec explication.

### Vérifications faites

- `make test` : backend 282 tests ; JS (shared 75, mobile 49, web 40, admin 18) verts. `make lint` vert ; `make gen-api` sans écart ; bundle Android (`expo export`) construit.
- Parcours HTTP réel sur le backend `dev` et le build de production web : création, rejeu idempotent, doublon refusé, acceptation par le vendeur et refus à l'acheteur (`403`), besoin vu d'un producteur (et `403` pour un acheteur), fermeture, `404` pour un tiers, `401` anonyme ; BFF : Origin étrangère refusée, pages compte d'un acheteur et d'un producteur, menu selon les rôles.

## Lot 6b — fait (clients)

Plan validé le 2026-12-03. Commits sur `phase3/lot6b-listing-screens` :

1. `docs` : ADR 0008 et plan.
2. `feat(shared)` : schémas zod des étapes d'une annonce (quantité « 12,5 », prix « 25 000 », disponibilité, lieu, photos), formatage, codes d'erreur `MEDIA_*`, `LISTING_*`, `IDEMPOTENCY_*` traduits sur mobile et web.
3. `feat(mobile)` : dépendances du SDK 58 (`expo install`), cache TanStack persisté dans SQLite (vidé à la déconnexion), catalogue en cache, onglets **Acheter / Vendre (producteurs) / Compte**.
4. `feat(mobile)` : **Acheter** — recherche (FlashList, défilement infini, miniatures `expo-image` mises en cache par identifiant de média), filtres (catégorie, produit, région, prix, « Près de moi » à la demande, tri), fiche. Recherche avec position jamais écrite sur le disque.
5. `fix(mobile)` : retour à l'onglet Compte après modification du nom ou du mot de passe (le profil a quitté `/`).
6. `feat(mobile)` : **assistant de publication** en 6 étapes (produit, quantité et prix, disponibilité avec le sélecteur de date natif, lieu avec position facultative, 1 à 5 photos, récapitulatif). Brouillon enregistré dans SQLite à chaque étape ; photos réduites à 1280 px, JPEG 0,7, sans EXIF.
7. `feat(mobile)` : **outbox** (envoi des photos puis de l'annonce, reprise après coupure, `Idempotency-Key` stable, « à corriger » sur refus métier) et **Mes annonces** (pause, reprise, clôture, suppression, modification quantité/prix avec `version`, en ligne seulement).
8. `feat(web)` : `/annonces` (filtres dans l'URL, sans JavaScript, pagination) et `/annonces/[id]`, rendues côté serveur ; lien « Annonces » dans l'en-tête ; CSP `img-src` étendue à l'origine du stockage. `catalogLabels` déplacé dans `@agriconnect/shared`.
9. `docs` : architecture, sécurité, journal.

Vérifications : `make test` (271 tests backend, shared 70, mobile 46, web 36, admin 18), `make lint`, `make gen-api` sans écart. Web testé en HTTP réel sur le build de production : recherche, filtres, paramètres invalides ignorés, fiche, image signée servie (CSP), `404` pour un identifiant inconnu ou invalide. **Mobile non testé sur appareil** (voir ci-dessous).

### Décisions du lot 6b

- Modification d'une annonce publiée limitée à la quantité, l'unité, le prix et « négociable » : pour changer le produit, le lieu ou les photos, on clôture puis on republie (évite la gestion de photos serveur dans l'assistant).
- Une annonce **expirée** ne peut pas être prolongée depuis le mobile (il faudrait modifier la disponibilité) : seule la suppression est proposée. À reprendre au lot 4 terrain si besoin.
- Pas de « Près de moi » sur le web (`Permissions-Policy: geolocation=()`).

### Tester le lot 6b

```bash
make up && make backend
make web            # http://localhost:3000/annonces
make mobile         # Expo Go (SDK 58) sur le téléphone
```

Pour envoyer des photos depuis un téléphone : dans `.env`, `S3_BIND=0.0.0.0` et `S3_PUBLIC_ENDPOINT=http://<IP-de-la-machine>:8333`, puis `make down && make up` et redémarrer le backend.

Parcours à vérifier sur Android (compte producteur) :

1. Onglet **Acheter** : liste, recherche « mais », filtres (région, prix), « Près de moi » (autorisation demandée à ce moment-là), fiche avec photos.
2. Onglet **Vendre** → « Nouvelle annonce » : les 6 étapes, photo prise avec l'appareil et photo de la galerie (orientation correcte ? `TODO(verify)` sur appareil réel), « Garder en brouillon », quitter puis « Continuer ».
3. **Mode avion** : publier une annonce → « En attente d'envoi ». Réactiver le réseau → l'annonce part seule et apparaît dans « Mes annonces en ligne » et dans la recherche web.
4. Couper le réseau **pendant** l'envoi des photos, le rétablir : pas de doublon.
5. Mes annonces : pause, remise en ligne, modification du prix, clôture, suppression.
6. Compte acheteur seul : pas d'onglet « Vendre ».

## Lot 6a — fait (backend)

Plan validé le 2026-12-03 (découpage 6a/6b, options recommandées de l'[ADR 0007](adr/0007-photos-lecture-publique-et-localisation-des-annonces.md)). Commits sur `phase3/lot6-listings` :

1. `docs` : PR #6 fusionnée, plan du lot 6, ADR 0007.
2. `feat(common)` : **`Idempotency-Key`** (`IdempotencyFilter`, Redis, 24 h). Même clé et même corps : réponse rejouée (`Idempotent-Replayed: true`). Autre corps : `422`. Requête encore en cours : `409`. Les échecs ne sont pas mémorisés. Les modules déclarent leurs endpoints idempotents (`IdempotentEndpoint`).
3. `fix(common)` : **client Redis dédié pour Bucket4j**. Spring Data Redis recrée son client quand sa fabrique est arrêtée puis redémarrée, ce qui arrive aux contextes de test mis en pause par Spring Framework 7. Bucket4j gardait alors une connexion fermée. Le défaut a été révélé par le nouvel ordre des tests.
4. `feat(storage)` : **photos** (V11).
   - AWS SDK v2 2.59.16, vérifié sur Maven Central, avec le client HTTP du JDK.
   - URL `PUT` pré-signée de 5 min, signée avec le type et la taille.
   - Confirmation : type réel (JPEG/PNG), 8 Mo au plus, dimensions bornées avant décodage, orientation EXIF appliquée.
   - Réencodage en 1280 px et en miniature de 320 px, **sans EXIF ni GPS**. L'original est supprimé.
   - Lecture par URL signée de 15 min. Purge des envois abandonnés après 24 h.
   - Permission `media:upload` (producteur).
   - Options de dev `S3_BIND` et `S3_PUBLIC_ENDPOINT`.
   - Tests sur SeaweedFS réel (Testcontainers).
5. `feat(marketplace)` : **annonces** (V12).
   - Codes du catalogue résolus par `CatalogLookup` ; `quantity_base` en kg seulement si l'unité a un facteur ; prix demandé en FCFA entiers.
   - 1 à 5 photos `READY` du vendeur, jamais partagées entre annonces.
   - UUID fourni par le client ; `Idempotency-Key`.
   - Statuts `PUBLISHED` / `PAUSED` / `CLOSED` / `EXPIRED`, avec historique dans `listing_status_history`, suppression comprise. Expiration planifiée ; une annonce expirée peut être prolongée puis reprise.
   - Annonce cachée → `404` ; annonce publiée d'un autre → `403`.
   - Point GPS exact visible du vendeur seul ; téléphone jamais exposé (`PublicProfiles`) ; compte suspendu → annonces invisibles.
   - Permissions `listing:create` et `listing:update` (producteur). Limite de 30 créations par heure.
6. `feat(marketplace)` : **recherche publique** (V13).
   - `unaccent` et `pg_trgm` : sans accents, tolérante aux fautes.
   - Filtres catégorie, produit, région, prix, quantité en kg et disponibilité.
   - Position de l'acheteur : rayon, tri par distance, distance arrondie au km.
   - SQL paramétré avec tri en liste blanche.
   - Lecture anonyme limitée à 300 requêtes par 5 min et par IP.
7. `chore(api-client)` : client régénéré.
8. `docs` : `api-conventions.md` (endpoints, codes d'erreur, idempotence), `data-model.md`, `security.md` (matrice, fichiers, limites), `architecture.md` (photos, recherche, tâches planifiées), journal.

Vérifications :

- `./mvnw verify` : **271 tests verts** ;
- `make lint` vert ; tests JS verts (shared 57, admin 18, mobile 23, web 28).
- Parcours réel en profil `dev` avec SeaweedFS de docker compose : inscription (OTP dans les logs), URL signée, `PUT`, confirmation, lecture de la photo, création rejouée avec la même clé (même id), recherche « mais » à 155 km de Lomé, sans point GPS dans la réponse.

Choix de mise en œuvre à connaître :

- La recherche joint en lecture SQL les tables du catalogue et le statut du compte (exception documentée dans `architecture.md`).
- Les codes d'erreur des annonces seront ajoutés à `packages/shared` et traduits au lot 6b, avec les écrans.

### Tester le lot 6a

```bash
make up && make backend   # migrations V11 à V13 au démarrage
# Swagger : http://localhost:8080/swagger-ui.html, sections « Photos » et « Annonces »
curl -s "http://localhost:8080/api/v1/listings?q=mais&latitude=6.1319&longitude=1.2228&sort=distance"
cd backend && ./mvnw verify   # dont MediaApiIntegrationTest, ListingApiIntegrationTest, ListingSearchIntegrationTest
```

## Lot 5 — fait

| Étape | Contenu                                                                                                                                                                | Commit    | Vérification                                                                            |
| ----- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------- | --------------------------------------------------------------------------------------- |
| 0     | Journal, ADR 0006 (régions seules, libellés `name_fr`/`name_ee`/`name_kbp`)                                                                                            | `27639d5` | —                                                                                       |
| 1     | V8 (tables), V9 (5 régions, 8 unités, 7 catégories, 30 produits de §9), V10 (`catalog:manage` pour `SUPER_ADMIN` et `ADMIN`)                                           | `615633a` | `ddl-auto=validate`, matrice des permissions                                            |
| 2     | Domaine (codes et facteurs immuables, désactivation, produit actif dans une catégorie active, verrouillage optimiste), lecture publique, service du back-office audité | `90cc17a` | tests unitaires du domaine                                                              |
| 3     | `GET /api/v1/catalog` (public, `Cache-Control` 5 min, `ETag` → `304`), `/api/v1/admin/catalog/**`                                                                      | `acd213a` | 17 tests d'intégration (autorisations × 4 rôles internes + jeton utilisateur + anonyme) |
| 4     | Client TypeScript régénéré                                                                                                                                             | `695c394` | `make gen-api` sans écart ensuite                                                       |
| 5     | Back-office : onglets Catégories, Produits (filtre), Unités, Régions (lecture seule) ; création, modification, activation, désactivation                               | `05cd9b7` | 18 tests Vitest ; build de production                                                   |
| 6     | Docs (api-conventions, data-model, security), journal                                                                                                                  | ce commit | —                                                                                       |

**Vérification finale (2026-12-03)** :

- `make test` : 232 tests backend ; shared 57, admin 18, web 28, mobile 23 ; `make lint` vert ; `make gen-api` sans écart ; gitleaks sans fuite sur la branche ; `pnpm audit --audit-level high` vert (4 modérées connues).
- **Parcours HTTP réel** sur le backend `dev` (migrations V8 à V10 appliquées) et le build de production du back-office, avec une vraie session admin (mot de passe puis enrôlement TOTP) : catalogue public (5 régions, 8 unités, 7 catégories, 30 produits, 5,2 Ko), `ETag` puis `304`, nouvel `ETag` après un ajout ; création d'une catégorie et d'un produit, désactivation (catégorie retirée du catalogue public), code en double → `409 CATALOG_CODE_TAKEN` ; pages `/catalog`, `/catalog/products`, `/catalog/units`, `/catalog/regions` rendues avec les bons statuts, compteurs et traductions manquantes signalées ; entrée « Référentiels » du menu activée.
- **Non testé dans un vrai navigateur** : les clics (boîtes de dialogue, actions serveur). À faire à la main (section ci-dessous).

### Décisions du lot 5

- **Régions et unités** ont pour clé leur code (comme `roles`) : les annonces porteront `region_code` et `unit_code`. Catégories et produits : UUID + code unique.
- **Facteur vers le kg immuable** : le modifier fausserait les `quantity_base` déjà enregistrées ; on crée une autre unité. Il n'apparaît donc pas dans la requête de modification.
- **Contrôleurs du back-office dans le module `admin`**, API publique du catalogue dans `catalog.admin` (`@NamedInterface`), comme pour `identity` au lot 3.
- **`GET /api/v1/catalog` unique**, `ETag` calculé sur le corps (`ShallowEtagHeaderFilter`) : simple, et l'économie porte sur le réseau (la base est toujours lue, mais les tables sont petites).
- **Codes d'erreur du catalogue traduits dans le back-office seulement** (namespace `Errors` de l'admin), et non dans `KNOWN_ERROR_CODES` de `packages/shared` comme prévu au plan : seuls les admins les rencontrent, et la liste partagée aurait imposé des traductions inutiles au mobile et au web.
- **`sortOrder` obligatoire** (`Integer` + `@NotNull`) : Jackson 3 rejette un `int` absent avant la validation, ce qui donnait une erreur non détaillée.
- **Ordre validation / autorisation** : comme au lot 3, `@PreAuthorize` s'applique après la lecture du corps ; un corps mal formé renvoie `400` même à un rôle non autorisé (les schémas sont publics dans l'OpenAPI, rien de sensible n'est exposé).

### Tester le lot 5

```bash
make up && make backend                 # applique V8 à V10
curl -i http://localhost:8080/api/v1/catalog                 # 200 + ETag + Cache-Control
curl -i -H 'If-None-Match: "<ETag reçu>"' http://localhost:8080/api/v1/catalog   # 304
make admin                              # http://localhost:3001 → Référentiels (SUPER_ADMIN ou ADMIN)
# Créer une catégorie, y ajouter un produit, la désactiver (le produit disparaît du catalogue public),
# tenter de réactiver le produit (refusé), créer une unité avec et sans équivalent en kg,
# vérifier dans « Journal d'audit » les actions CATEGORY_*, PRODUCT_*, UNIT_*.
# Avec un compte MODERATOR ou SUPPORT : l'entrée « Référentiels » n'apparaît pas.
```

## Lot 4 — fait (sauf test Android)

| Étape | Contenu                                                                                                                                                      | Commit    | Vérification                           |
| ----- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------- | -------------------------------------- |
| 0     | AVD `AgriConnect_Modest` (2 Go, 720×1280, 320 dpi, 2 cœurs, réseau EDGE), hors dépôt                                                                         | —         | démarre                                |
| 1     | `packages/shared` : schémas zod de l'identité (messages = clés i18n), `toProblem`, `errorMessageKey`, `KNOWN_ERROR_CODES`                                    | `5f0f37d` | 57 tests Vitest                        |
| 2     | Design system provisoire vert/terre, mobile (`src/theme/tokens.ts`) et web (`--brand-*` dans `globals.css`, `src/app/fonts.ts`) ; doc dans `architecture.md` | `e6a22b7` | contrastes AA vérifiés                 |
| 3     | Mobile : `token-manager` (un seul refresh, enregistrement avant rejeu, refus → déconnexion, réseau → jetons gardés), `deviceId`, SecureStore                 | `ec9dea5` | 13 tests jest-expo                     |
| 4     | Mobile : langue, accueil, rôles, inscription, OTP, connexion, mot de passe oublié, profil, mot de passe, sessions, déconnexion, bannière hors ligne          | `e766a56` | 23 tests (dont messages par code)      |
| 5     | Web : BFF (`proxy.ts` à nonce, cookies `__Host-`, `deviceId` navigateur, contrôle d'`Origin`, handlers JSON)                                                 | `b267b94` | 17 tests Vitest                        |
| 6     | Web : `/login`, `/register`, `/forgot-password`, `/account`, `/account/password`, `/account/sessions`, déconnexion, en-tête avec langue, bannière hors ligne | `38e1cce` | 28 tests (jsdom) ; build de production |
| 7     | Docs (architecture, security), journal                                                                                                                       | ce commit | —                                      |

**Vérification finale (2026-12-03)** :

- `make test` : 210 tests backend ; shared 57, admin 10, web 28, mobile 23 ; `make lint` vert ; `make gen-api` sans écart (aucun changement d'API) ;
- gitleaks (Docker) : aucune fuite dans les commits de la branche ; `pnpm audit --audit-level high` vert (4 modérées, voir Problèmes connus) ;
- **Web, parcours HTTP réel** sur le build de production et le backend `dev` (access token de 60 s) : CSP à nonce et HSTS ; `Origin` absente ou étrangère → 403 `ORIGIN_REJECTED` ; OTP puis renvoi trop tôt (`retryAfterSeconds`) ; code faux (`remainingAttempts`) ; inscription → cookies httpOnly/Secure/SameSite=Strict ; `/account` et `/account/sessions` rendus ; `/login` connecté → `/account` ; sans cookie → `/login?next=…` ; rafraîchissement par le proxy après expiration ; **3 pages simultanées avec un jeton expiré → un seul refresh** (aucune réutilisation détectée) ; ancien refresh token rejoué → session révoquée, `/login?expired=1` avec message ; connexion, modification du nom, fermeture d'une autre session, mauvais mot de passe actuel, mot de passe trop courant (`reason`), déconnexion.
- **Bug trouvé et corrigé** pendant ce test : la déconnexion n'effaçait pas les cookies `__Host-` (suppression sans `Secure` ignorée par les navigateurs) → `clearedSessionCookies()`, testé.
- **Non fait** : test Android (voir Problèmes connus), clics dans un vrai navigateur (Playwright non installé), TalkBack et police agrandie.

### Décisions du lot 4

- **OTP en dernière étape** : l'API ne vérifie le code qu'avec `/register` ou `/password-reset`. Inscription : rôles → informations → code ; mot de passe oublié : numéro → nouveau mot de passe → code. Aucun endpoint n'expose l'OTP (en dev : logs du backend, ligne `[SMS console]`).
- **Mobile** : refresh préventif si l'access token est expiré d'après `accessTokenExpiresAt` ; échec réseau pendant le refresh → pas de déconnexion. Tests avec **jest-expo + `@testing-library/react-native`** (standard Expo). Langue choisie gardée dans SecureStore (pas d'AsyncStorage).
- **Web** : `cacheComponents` et `partialPrefetching` **désactivés** dans `apps/web` (incompatibles avec la CSP à nonce, comme dans l'admin) : modifie une décision du lot 1. Lectures en server components, écritures par `fetch` vers les route handlers ; pas de TanStack Query. Données des assistants en mémoire uniquement.
- **`deviceId` du navigateur** (cookie `__Host-ac_device`) : la période de grâce de l'ADR 0004 profite aussi au web.
- **Langues** : éwé et kabiyè affichés désactivés (« bientôt disponible »), aucune traduction inventée.
- **Dépendances** (versions vérifiées le 2026-12-03) : mobile `expo-secure-store` 58.0.3, `expo-crypto` 58.0.9, `expo-device` 58.0.5, `zustand` 5.1.0, `react-hook-form` 7.92.0, `@hookform/resolvers` 7.0.10, `jest-expo` 58.0.16, `jest` 30.5.2, `@testing-library/react-native` 14.1.0 ; web `@testing-library/react` 16.3.3, `@testing-library/dom` 10.4.2, `jsdom` 31.0.1.

### Tester le lot 4

```bash
make up && make backend                 # OTP lisible dans les logs : ligne « [SMS console] »
make web                                # http://localhost:3000 → Créer un compte
make mobile                             # Expo Go (Play Store sur Android, App Store sur iPhone), même Wi-Fi
# Mobile : langue → Créer un compte → activités → informations → code (logs du backend) → profil
#          → Appareils connectés → Se déconnecter → Mot de passe oublié → connexion.
# Hors ligne : mode avion → bannière grise, boutons d'envoi désactivés.
# Rafraîchissement : lancer le backend avec APP_AUTH_ACCESS_TOKEN_TTL=60s, attendre 1 min, ouvrir « Appareils connectés ».
# Web : mêmes parcours ; vérifier dans les outils du navigateur que les cookies __Host-ac_* sont HttpOnly.
pnpm --filter @agriconnect/mobile test && pnpm --filter @agriconnect/web test
```

## Lot 3 — fait

Préalables (validés le 2026-12-03) : CI de la PR #3 notée ; doc Spring Modulith écrite dans `backend/target` (`/build/` ignoré) ; **période de grâce du refresh token** ([ADR 0004](adr/0004-periode-de-grace-du-refresh-token.md)) avec `deviceId` facultatif (UUID), audit `REFRESH_TOKEN_GRACE_REPLAYED`.

Choix validés : e-mail et région **reportés** (pas de colonne : filtre et statistique « région » affichés désactivés, pas de recherche par e-mail) ; création d'admin par **mot de passe temporaire** affiché une fois. Authentification du back-office : [ADR 0005](adr/0005-authentification-du-back-office.md).

| Étape | Contenu                                                                                                                                                | Vérification                                                   |
| ----- | ------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------- |
| 1     | ADR 0005, `MFA_ENCRYPTION_KEY`                                                                                                                         | gitleaks : clé de dev tolérée, vraie clé détectée              |
| 2     | `common` : `PageQuery`/`PageResponse` (tri en liste blanche), `AuditLogReader`                                                                         | tests unitaires + Testcontainers                               |
| 3     | V6 (sessions admin, MFA, codes de secours, mot de passe temporaire, `user_status_history`), V7 (6 permissions) ; permissions selon l'audience du jeton | `ddl-auto=validate`, matrice testée                            |
| 4     | TOTP (`java-otp` 1.0.0), AES-256-GCM, codes de secours                                                                                                 | vecteurs RFC 6238 et RFC 4648                                  |
| 5     | `/api/v1/admin/auth/**` : défi Redis, mot de passe temporaire, enrôlement, vérification, refresh, logout ; `/admin/**` réservé aux jetons admin        | 11 tests d'intégration                                         |
| 6     | `/admin/users` : recherche, fiche, suspension/réactivation (motif, historique, sessions révoquées), rôles                                              | autorisations × 4 rôles internes + jeton utilisateur + anonyme |
| 7     | `/admin/admins` : création, désactivation, rôle interne, réinitialisation MFA ; ni soi-même ni dernier `SUPER_ADMIN`                                   | idem + `FOR UPDATE`                                            |
| 8     | `/admin/audit-logs`, `/admin/dashboard/stats`, `/admin/me`                                                                                             | idem                                                           |
| 9     | `apps/admin` : `proxy.ts` (CSP à nonce, rafraîchissement dédupliqué), cookies `__Host-`, écrans de connexion et MFA                                    | Vitest ; build de production                                   |
| 10    | Barre latérale (8 entrées, 4 désactivées), tableau de bord (Recharts + tableau), Utilisateurs, Administrateurs, Journal d'audit                        | parcours HTTP réel (voir ci-dessous)                           |
| 11    | Docs (security, api-conventions, data-model, architecture, ADR), journal                                                                               | —                                                              |

**Vérification finale (2026-12-03)** :

- `make test` : 210 tests backend (Testcontainers) et tests JS verts (shared 3 fichiers, admin 2 fichiers / 10 tests) ;
- `make lint` vert ; `make gen-api` sans écart ;
- gitleaks sans fuite sur tout l'historique ; `pnpm audit --audit-level high` vert (2 modérées connues, `minimatch`) ;
- **Trivy non lancé localement** (téléchargement de sa base en échec, réseau) ; **vert dans la CI de la PR #4**.
- **Parcours de bout en bout au niveau HTTP**, sur le vrai backend `dev` et le build de production du back-office : connexion réelle (mot de passe + enrôlement TOTP, puis vérification), rendu de chaque page avec les cookies de session, 21/21 scripts portant le nonce CSP, redirection vers `/login` sans session, rafraîchissement par le proxy (nouveaux cookies httpOnly/SameSite=Strict), ancien refresh token rejoué après la fenêtre de déduplication → session révoquée (`REFRESH_TOKEN_REUSED`).
- **Non testé dans un vrai navigateur** : les clics (formulaires et server actions, boîtes de dialogue, QR code scanné par une application). Playwright n'est pas installé ; à tester à la main (section ci-dessous).

### Décisions du lot 3

- **API publique d'`identity`** pour le back-office : package `identity.admin` (`@NamedInterface("admin")`) et énumérations de codes (`@NamedInterface("codes")`) ; le module `admin` ne porte que les controllers. Vérifié par `ModularityTest`.
- **Permissions selon l'audience** : un jeton utilisateur portant un rôle interne n'ouvre rien ; corrigé dès l'étape 3 (sinon un jeton utilisateur `SUPPORT` aurait reçu `user:read`).
- **Réactivation** : `POST …/reactivation` avec motif (au lieu d'un `DELETE` avec corps, mal géré par beaucoup de clients).
- **`deviceId` non UUID** → `400 MALFORMED_REQUEST` (erreur de type JSON, comme pour un rôle inconnu), pas `VALIDATION_FAILED`.
- **`cacheComponents` désactivé dans `apps/admin`** : incompatible avec une CSP à nonce d'après la documentation de Next.js 16 (amendement de l'ADR 0005). `style-src 'unsafe-inline'` (attributs `style` de Base UI et Recharts).
- **Dépendances** (versions vérifiées le 2026-12-03) : backend `com.eatthepath:java-otp` 1.0.0 (MIT, sans dépendance) ; admin `@tanstack/react-table` 9.3.1, `recharts` 3.11.3, `zod` 4.6.7, `react-hook-form` 7.92.0, `@hookform/resolvers` 7.0.10, `qrcode` 1.5.4, `vitest` 5.1.2. TanStack Query **non ajouté** : lectures en server components, écritures en server actions.
- **Historique des statuts** : `changedByName` renvoyé par le backend (un `SUPPORT` n'a pas accès au journal d'audit pour retrouver l'auteur).

### Tester le lot 3

```bash
# .env : ajouter MFA_ENCRYPTION_KEY (voir .env.example) et, si besoin, JWT_SECRET, OTP_PEPPER,
# BOOTSTRAP_ADMIN_PHONE / BOOTSTRAP_ADMIN_PASSWORD (premier super-admin)
make up && make backend          # migrations V5 à V7
make admin                       # http://localhost:3001 → /login
# 1. Se connecter avec le super-admin, scanner le QR code (Aegis, FreeOTP…), saisir le code, noter les codes de secours.
# 2. Administrateurs → Créer un compte (rôle SUPPORT) → noter le mot de passe temporaire.
# 3. Dans une fenêtre privée : se connecter avec ce compte → nouveau mot de passe → enrôlement MFA ;
#    vérifier que le menu n'affiche ni Administrateurs ni Journal d'audit.
# 4. Utilisateurs : rechercher, ouvrir une fiche, suspendre (motif), réactiver, ajouter/retirer un rôle.
# 5. Journal d'audit : retrouver ces actions ; tenter de se désactiver soi-même (refusé).
# 6. DevTools → Application → Cookies : jetons __Host-… en HttpOnly (illisibles en JavaScript).
make test && make lint && make gen-api && git status   # rien à committer après gen-api
```

Hors lot : e-mail et région des comptes (référentiels), vérification d'identité, modération, statistiques avancées, écrans mobiles (lot 4).

## Lot 2 — fait

Choix validés (2026-12-02) : connexion par numéro + mot de passe (OTP seulement pour l'inscription et la réinitialisation), téléphone seul (pas d'e-mail), rôles libres à l'inscription `PRODUCER`, `BUYER`, `SUPPLIER`, `TRANSPORTER` (les autres sont attribués par un admin au lot 3), **backend seul** (écrans au lot 4). Jetons et secrets : [ADR 0003](adr/0003-jetons-et-secrets-d-authentification.md).

| Étape | Contenu                                                                                                                                                         | Vérification                                                  |
| ----- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| 1     | ADR 0003, variables d'environnement (`JWT_SECRET`, `OTP_PEPPER`, `SMS_PROVIDER`, `BOOTSTRAP_ADMIN_*`)                                                           | gitleaks : clés de dev tolérées, vraie clé détectée           |
| 2     | `common` : `audit_logs` (V2), `AuditLogger`, `AuditorAware` (`created_by`), `RateLimiter` (Bucket4j + Redis)                                                    | Redis de test protégé par mot de passe, contre-essai `NOAUTH` |
| 3     | `identity` : schéma (V3), référentiel 11 rôles / 4 permissions (V4), entités, repositories                                                                      | mapping validé par `ddl-auto=validate`, contraintes testées   |
| 4     | OTP (HMAC dans Redis, Lua, usage unique, 5 essais, 60 s), port `SmsSender` + fournisseur `console` refusé en `prod`                                             | démarrage `dev` réel                                          |
| 5     | `/auth/otp`, `/register`, `/login`, `/refresh`, `/logout` ; JWT HS256, refresh avec rotation et détection de réutilisation, Argon2id, politique de mot de passe | parcours `curl` sur le backend `dev`                          |
| 6     | `/auth/password-reset`, `GET`/`PATCH /me`, `PUT /me/password`, `GET /me/sessions`, `DELETE /me/sessions/{id}`                                                   | 401 / 403 / 404 testés par endpoint                           |
| 7     | Super-admin créé au démarrage, idempotent                                                                                                                       | 2 démarrages `dev` réels : créé puis « déjà présent »         |
| 8     | Limites de débit de l'authentification (`AuthRateLimits`)                                                                                                       | 429 + `Retry-After` testés                                    |
| 9     | Docs (api-conventions, architecture, security, data-model, README), vérification complète, journal                                                              | voir ci-dessous                                               |

**Vérification finale (2026-12-03)** : `make test` → 122 tests backend (Testcontainers) + tests JS verts ; `make lint` (Spotless, ESLint, typecheck, Prettier) vert ; `make gen-api` sans écart ; gitleaks sans fuite sur tout l'historique ; Trivy (HIGH/CRITICAL, comme la CI) sans résultat ; `pnpm audit --audit-level high` vert après la mise à jour de `cross-spawn`.

### Décisions du lot 2

- **Dépendances** (versions vérifiées sur Maven Central) : Bucket4j **8.23.0** (`bucket4j_jdk17-core` + `-lettuce`), `spring-boot-starter-security-oauth2-resource-server` (géré par Spring Boot 4.2.0 ; l'ancien nom est déprécié), `bcprov-jdk18on` **1.87** (requis par Argon2).
- **Mots de passe courants** : SecLists `10k-most-common.txt` (licence MIT, commit `913b327`), 2 087 entrées de 8 caractères ou plus, dans `backend/src/main/resources/security/common-passwords.txt`.
- **Clés de dev** (`JWT_SECRET`, `OTP_PEPPER`) : Base64 d'un texte `dev-only-…` ; `.gitleaks.toml` n'exclut que ce préfixe. Mots de passe fictifs des tests marqués `// gitleaks:allow` ligne par ligne.
- **Référentiels** : `roles` et `permissions` ont pour clé primaire leur code stable (exception documentée dans `data-model.md`). Libre / attribué par un admin / interne : règle du code (`RoleCode`).
- **`audit_logs`** : ajout seul, sans `updated_at` / `version` / clé étrangère ; écriture JDBC dans sa propre transaction (une action refusée reste consignée).
- **Endpoints publics** déclarés par chaque module (`PublicEndpoint`) : `common` ne connaît pas leurs URL.
- **SMS** en français **sans accents** (alphabet GSM 7 bits : 160 caractères par SMS au lieu de 70). Traductions ewe et kabyè : TODO(verify).
- **Codes d'erreur** : mot de passe actuel faux → `400 CURRENT_PASSWORD_INVALID` (pas 401, pour ne pas déconnecter le client) ; réinitialisation pour un numéro inconnu, suspendu ou interne → `OTP_EXPIRED` (anti-énumération).
- **Limites de débit** dans les cas d'usage (la limite par numéro a besoin du corps), plus une limite par utilisateur sur le changement de mot de passe. Valeurs dans `security.md`.
- **Super-admin** : idempotence par numéro ; un compte existant non super-admin n'est jamais élevé (le démarrage échoue).
- **CGU** : version `draft-2026-12` (`TERMS_VERSION`), TODO(verify) : CGU à rédiger.
- **`cross-spawn` 7.0.6 → 7.1.2** (lockfile seul, commit `chore(deps)` séparé, validé le 2026-12-03) : avis critique GHSA-ghv9-86vm-4v8m (injection de commande sous Windows) apparu pendant le lot ; toutes les plages acceptaient `^7.0.x`, même mainteneur et mêmes dépendances.

### Tester le lot 2

```bash
# .env : copier les nouvelles variables de .env.example (JWT_SECRET, OTP_PEPPER, SMS_PROVIDER, BOOTSTRAP_ADMIN_*)
make up && make backend          # Swagger : http://localhost:8080/swagger-ui.html (bouton Authorize = access token)
P=+22890000001; B=localhost:8080/api/v1/auth
curl -s -H 'Content-Type: application/json' -d "{\"phone\":\"$P\",\"purpose\":\"SIGNUP\"}" $B/otp -w '%{http_code}\n'   # 202
# code : ligne « [SMS console] » dans les logs du backend
curl -s -H 'Content-Type: application/json' -d "{\"phone\":\"$P\",\"otp\":\"<CODE>\",\"password\":\"igname-de-kara-2026\",\"displayName\":\"Test\",\"roles\":[\"PRODUCER\"],\"acceptTerms\":true}" $B/register
curl -s -H "Authorization: Bearer <accessToken>" localhost:8080/api/v1/me
curl -s -H 'Content-Type: application/json' -d '{"refreshToken":"<refreshToken>"}' $B/refresh   # 2e fois avec le même : REFRESH_TOKEN_REUSED
make test && make lint && make gen-api && git status   # rien à committer après gen-api
```

Hors lot : écrans (lot 4), connexion et MFA du back-office, gestion des utilisateurs et des rôles par un admin (lot 3), e-mail, organisations, export et suppression du compte.

## Lot 1 — fait

| Étape | Contenu                                                                                                                                                                                | Vérification                                                                                                                  |
| ----- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| 0     | Inventaire des skills (CLAUDE.md §11)                                                                                                                                                  | —                                                                                                                             |
| 1     | Monorepo pnpm + Turborepo, editorconfig, prettier, `.env.example`, README                                                                                                              | `pnpm format:check`                                                                                                           |
| 2     | `infra/docker-compose.yml` : PostGIS 18-3.7, Redis 8.8, SeaweedFS 4.55 (S3), Mailpit 1.34                                                                                              | 4 services `healthy`, bucket privé (accès anonyme → 403)                                                                      |
| 3     | Backend Spring Boot 4.2.0 / Java 25 : profils, Flyway V1 (PostGIS), Problem Details, sécurité par défaut, CORS, en-têtes, springdoc (dev), Modulith (11 modules), `BaseEntity` UUID v7 | 22 tests verts (Testcontainers) ; `/actuator/health` UP en dev                                                                |
| 4     | `apps/web`, `apps/admin` : Next.js 16.4, Tailwind 4, shadcn/ui, next-intl (fr), page `/status`                                                                                         | lint, typecheck, build ; `/status` → « Le serveur fonctionne normalement »                                                    |
| 5     | `apps/mobile` : Expo SDK 58, Expo Router, i18next (fr), TanStack Query, écran de statut (chargement, OK, problème, injoignable, hors ligne)                                            | lint, typecheck, expo-doctor 20/20, export Android                                                                            |
| 6     | `packages/shared` (FCFA, +228, Africa/Lome, zod), `packages/api-client` (openapi-typescript + openapi-fetch)                                                                           | 23 tests Vitest ; `make gen-api`                                                                                              |
| 7     | Makefile                                                                                                                                                                               | toutes les cibles exécutées                                                                                                   |
| 8     | CI GitHub Actions (backend, JS, sécurité)                                                                                                                                              | actionlint OK ; gitleaks et Trivy verts en local ; branche poussée ; résultat de la CI sur la PR à confirmer (onglet Actions) |
| 9     | Docs : architecture, conventions d'API, sécurité, modèle de données, ADR 0001 et 0002                                                                                                  | —                                                                                                                             |

## Décisions du lot 1

- **Java 25** (LTS) ; **Spring Boot 4.2.0**, **Spring Modulith 2.2.0** et **springdoc 3.2.1** : versions stables et compatibles, vérifiées le 2026-11-27. Les métadonnées de start.spring.io proposaient encore Modulith 2.2.0-M1, mais la 2.2.0 GA est sur Maven Central depuis le 19/11.
- **JDK local** : Temurin 25.0.5.1+2 installé dans `~/.local/share/jdks/` (SHA-256 vérifié) faute de pouvoir exécuter `sudo` depuis Claude Code. Le Makefile utilise `JAVA_HOME` en priorité, et ce dossier seulement en repli. La CI utilise Temurin 25 (`actions/setup-java`) avec `./mvnw`. Le paquet Arch `jdk25-openjdk` reste possible.
- **Stockage S3 de dev : SeaweedFS 4.55** (`weed mini`) : MinIO communautaire est archivé depuis avril 2026. Le bucket est créé au démarrage (`-bucket`) au lieu d'un conteneur d'initialisation séparé.
- **pnpm en mode isolé** compatible avec Expo SDK 58 : `node-linker=hoisted` n'est pas nécessaire, donc pas d'ADR 0003.
- **URL de l'API sur mobile** : `EXPO_PUBLIC_API_URL`, sinon l'hôte du serveur Metro (même machine, port 8080). Vérifié : le manifeste Expo annonce l'IP LAN et le backend y répond.
- **TanStack Query** dès le lot 1 sur mobile (la règle React interdit un `setState` déclenché par un effet).
- **Next.js 16** avec Cache Components : `/status` est rendu à la requête (`connection()`).
- **gitleaks** : `.agents/` est exclu (exemples volontairement vulnérables dans les skills tierces).
- **Actions GitHub** épinglées par SHA ; Trivy en `offline-scan` après résolution des dépendances Maven (Maven Central renvoie 429 sinon).
- **Conventions d'API validées** (2026-11-28, reprises dans CLAUDE.md §4.3) : montants FCFA en nombre entier JSON ; quantités en chaîne décimale ; points GPS `{latitude, longitude}` ; `404` pour une ressource que l'appelant ne peut pas voir, `403` pour une action interdite sur une ressource visible.

## Commandes pour tout vérifier (lot 1)

```bash
cp -n .env.example .env && pnpm install
make up                          # 4 services healthy
make backend                     # puis, dans un autre terminal :
curl localhost:8080/actuator/health          # {"status":"UP",...}
xdg-open http://localhost:8080/swagger-ui.html
curl -i localhost:8080/api/v1/x              # 401 application/problem+json, code UNAUTHENTICATED
make web    # http://localhost:3000/status
make admin  # http://localhost:3001/status
make mobile # scanner le QR code avec Expo Go, ouvrir « État de connexion au serveur »
make test && make lint && make gen-api && git status   # rien à committer après gen-api
```

## Problèmes connus

- **Push réel non testé (lot 9c)** : projet Firebase et compte Expo (EAS Build) à créer ; `FcmPushSender` n'a jamais parlé à FCM (`TODO(verify)`). iOS hors lot (compte Apple Developer).
- **Base locale (lot 9c)** : deux comptes « Test 9c … », une annonce, une demande et une négociation créés par la vérification ; sans conséquence pour le code.
- **Justificatifs (lot 10c)** : texte du consentement et liste des pièces acceptées en `TODO(verify)` (ADR 0012) ; règle CORS du bucket privé posée seulement en `dev` : en production, le bucket et sa règle (origine du web, PUT, `content-type`) seront à provisionner au lot déploiement.
- **Test Android du lot 10c non fait** : NDK 27.1 non téléchargé (réseau lent), voir « Vérifications faites » du lot 10c.
- **Base locale (lot 10c)** : la vérification a créé deux comptes (« Test 10c Acheteur », « Test 10c Productrice »), une annonce, une commande terminée, des évaluations, un litige ouvert, des signalements et une demande de vérification en attente ; sans conséquence pour le code.

- **Base locale (lot 10b)** : la vérification a créé deux comptes internes de test (« Test 10b MODERATOR », « Test 10b SUPPORT », mot de passe temporaire non conservé) et une consultation de pièce dans le journal d'audit ; sans conséquence pour le code.
- **Test mobile du lot 7 non fait sur appareil** : même raison que le lot 6b ; parcours dans « Tester le lot 7 ».
- **Base locale (lot 7)** : la vérification a créé dans la base `dev` des comptes de test (« Kossi Testeur », « Afi Testeuse », « Yao Web », « Yao Curl », « Essi Productrice »), une annonce de maïs et quelques demandes ; sans conséquence pour le code.
- **Base locale (lot 6a)** : le test de bout en bout a créé un producteur de test (« Smoke Producteur », `+228 97 …`), une photo et une annonce de maïs dans la base `dev` ; sans conséquence pour le code.
- **Envoi de photos depuis le navigateur** : pas nécessaire au lot 6b (le web ne publie pas d'annonce) ; une règle CORS sur le bucket sera à ajouter le jour où le web publiera.
- **Test mobile du lot 6b non fait** : `agent-device` n'est pas installé et Expo Go ne s'installe pas sur l'émulateur (voir lot 4). Parcours à faire sur téléphone (section « Tester le lot 6b »).
- **URL signées dans le cache persisté** : les URL des photos expirent après 15 min ; hors ligne, les images déjà vues restent affichées grâce au cache d'`expo-image` ; en ligne, la liste est rechargée (60 s).
- **Base locale (lot 5)** : le test de bout en bout a créé un super-admin de test (`+228 96 •• •• 47`, MFA enrôlée), une catégorie `SPICES` (désactivée) et un produit `GINGER` dans la base `dev` ; sans conséquence pour le code.
- **Pas de compression HTTP** : le catalogue (5,2 Ko) est servi sans gzip. À activer au déploiement (proxy inverse ou `server.compression`), lot 11 ; l'`ETag` évite déjà de le retélécharger.

- **Test Android du lot 4 non fait** : l'émulateur modeste est prêt, mais Expo Go n'est pas installable (téléchargement de l'APK de 224 Mo à environ 0,7 Mo/min). À faire sur un **téléphone Android réel** avec Expo Go du Play Store (exigence du lot), puis sur iPhone. Les corrections éventuelles iront dans des commits `fix(mobile)`.
- **`pnpm audit`** : 2 nouvelles failles **modérées** dans `glob` ([GHSA-3g3m-2fjr-6pw4](https://github.com/advisories/GHSA-3g3m-2fjr-6pw4), [GHSA-qxr8-q827-836c](https://github.com/advisories/GHSA-qxr8-q827-836c)), apportées uniquement par Jest (`@testing-library/react-native` → `jest` → `jest-config` / `jest-runtime`) : outillage de test, absent de l'application. Sous le seuil « high ».
- **Déduplication du rafraîchissement web** : comme pour l'admin, elle vit dans le processus Node ; avec plusieurs instances, la période de grâce (grâce au `deviceId` du navigateur) couvre les cas restants.

- **`make backend` ne lisait pas `.env`** (corrigé au lot 6b, comme `make web` et `make admin`) : les variables n'arrivaient au backend que si elles étaient exportées dans le shell. Symptôme : `MFA_ENCRYPTION_KEY doit être encodé en Base64` (Spring transmettait le texte brut `${MFA_ENCRYPTION_KEY}`).
- **`.env` local à compléter (lot 3)** : `MFA_ENCRYPTION_KEY` est requise ; ton `.env` local ne contient pas non plus `JWT_SECRET`, `OTP_PEPPER` ni `BOOTSTRAP_ADMIN_*` (le test de bout en bout les a passés à part, sans modifier `.env`). Le backend ne démarre pas sans elles.
- **Base locale** : le test du lot 3 a créé dans la base `dev` un super-admin de test (`+228 99 •• •• 01`, MFA enrôlée) ; sans conséquence pour le code.
- **Déduplication du rafraîchissement admin** : elle vit dans le processus Node du back-office. Avec plusieurs instances, il faudra un verrou partagé (Redis) ou un `deviceId` de navigateur pour la période de grâce (ADR 0004).
- **Fiche d'un compte inexistant** (UUID valide) : contenu « Page introuvable » mais statut HTTP `200` (rendu en streaming dans un `<Suspense>`). Identifiant invalide et route inconnue : `404`.
- **Dernier super-admin sans MFA** (téléphone et codes de secours perdus) : réinitialisation en base uniquement (procédure dans `security.md`).
- **Région et e-mail** : absents des comptes ; filtre et statistique « région » affichés désactivés jusqu'au référentiel des régions.

- **Refresh sur réseau instable** : résolu par l'[ADR 0004](adr/0004-periode-de-grace-du-refresh-token.md) (période de grâce de 60 s, même appareil, successeur inutilisé).

- **`.env` local à compléter** : le backend ne démarre plus en `dev` sans `JWT_SECRET` et `OTP_PEPPER`. Copier les nouvelles variables de `.env.example`.
- **Pas de fournisseur SMS réel** (TODO(verify)) : le profil `prod` ne peut pas démarrer tant qu'un fournisseur n'est pas choisi et intégré derrière `SmsSender`.
- **Base locale** : les vérifications du lot 2 ont créé un utilisateur de test et un super-admin de test dans la base `dev` (sans conséquence pour le code).
- **Révocation non immédiate** (ADR 0003) : après déconnexion, suspension ou changement de mot de passe, un access token déjà émis reste valable 15 min au plus.
- **CGU** : version `draft-2026-12` tant que le document n'existe pas.

- Skill `cybersecurity` : dossier réel versionné dans `.claude/skills/` (16 fichiers suivis par Git), conservé tel quel par décision du propriétaire.
- Machine de dev : port Redis 6379 déjà pris par un autre projet (`.env` local en 6380) ; port 8081 pris par un autre conteneur, Metro utilise automatiquement 8082.
- Téléphone réel : si l'écran de statut affiche « injoignable », vérifier que le pare-feu de la machine autorise le port 8080 en entrée sur le Wi-Fi.
- `next dev` et le template Expo créent un `AGENTS.md` dans chaque app (versionné pour garder l'arbre propre).
- `pnpm audit` : 2 vulnérabilités **modérées** dans `minimatch` 10.2.6 : [GHSA-g3hv-75wg-m249](https://github.com/advisories/GHSA-g3hv-75wg-m249) (déni de service par amplification de motifs glob) et, apparue pendant le lot 2, [GHSA-c859-jr93-m5j4](https://github.com/advisories/GHSA-c859-jr93-m5j4) (`minimatch.escape()`, corrigée en 11.0.8 seulement). Même analyse pour les deux : Dépendance **transitive de prod** de `apps/mobile` (`expo` → `@expo/fingerprint` → `minimatch`), mais `@expo/fingerprint` est un outil Node.js de la CLI Expo (empreinte du projet natif) : il ne fait pas partie du bundle de l'application et ne traite que des motifs du projet. **Pas de correctif sans rupture** au 2026-11-28 : le correctif n'existe qu'en `minimatch` 11.0.1 (version majeure), alors que la dernière version de `@expo/fingerprint` (avec Expo 58.1.0) exige `^10.2.6`, et 10.2.6 est la dernière 10.x. Forcer la 11 par un `override` casserait la plage déclarée par Expo. À revoir à chaque mise à jour d'Expo (`pnpm audit`). Sous le seuil « high » de la CI.
- CI GitHub : elle ne se déclenche que sur une pull request ou sur `main` ; résultat consultable avec `gh pr checks <n>`.
- Réseau local : l'iPhone n'a d'abord pas pu joindre la machine (Safari ne chargeait ni Metro ni le backend), puis l'a fait lors du test suivant. Si le problème revient : même Wi-Fi sans isolation des appareils, autorisation « Réseau local » pour Expo Go, ou partage de connexion de l'iPhone.

## Prochaine étape

1. PR #17 du lot 9c, fusion après CI verte ; ensuite lot 11 (déploiement). Toi : créer le projet Firebase (app Android `tg.agriconnect.app`, `google-services.json`, clé de compte de service) et un compte Expo pour EAS Build.
2. Toi : parcours du lot 10c sur iPhone et sur un téléphone Android réel (section « Tester le lot 10c »), et les parcours mobiles encore en attente (lots 4, 5, 6b, 7, 8b et 9b). Les corrections iront dans des commits `fix(mobile)` sur une nouvelle branche si la PR est déjà fusionnée.
