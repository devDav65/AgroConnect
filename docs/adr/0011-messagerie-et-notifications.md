# ADR 0011 — Messagerie liée aux demandes d'achat et notifications in-app

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 9 (9a : backend ; 9b : écrans ; push réel : lot 9c)

## Contexte

La synthèse prévoit la « messagerie entre utilisateurs » et des notifications pour les « commandes, messages, demandes d'achat et livraisons », avec des « informations utiles sans notifications excessives ». Les utilisateurs sont souvent sur Android modeste et réseau 2G/3G instable. Le numéro de téléphone n'est jamais montré à l'autre partie. Aucun fournisseur SMS ni projet Firebase n'est encore choisi, et les comptes n'ont pas d'e-mail.

## Décisions (validées le 2026-12-03)

1. **Périmètre des conversations (option A)** : une conversation est rattachée à une **demande d'achat** et réunit l'acheteur et un vendeur :
   - demande ciblée : le vendeur de l'annonce, dès la création de la demande ;
   - besoin ouvert : chaque producteur qui a ouvert une négociation sur ce besoin.
     Une seule conversation par paire (demande, vendeur) ; les fiches de négociation et de commande y renvoient. Options écartées : une conversation par négociation (pas d'échange avant la première offre), messagerie libre (démarchage, modération nécessaire dès maintenant).
2. **Messages** : texte seul, 1 000 caractères au plus, non modifiable. L'auteur peut supprimer son message (suppression logique : « Message supprimé »). Accusé de lecture par participant (`last_read_at`). Photos et signalements : plus tard (lot 10 pour la modération).
3. **Temps réel (option A)** : interrogation régulière seulement quand l'écran est ouvert (conversation : 10 s, compteur de non-lus : 60 s). Option écartée : WebSocket/SSE (connexions longues fragiles en 2G/3G, plus complexes derrière le BFF).
4. **Notifications in-app (option A)** : les modules publient des événements applicatifs ; le module `notification` les écoute (sens précisé pendant l'implémentation, voir Conséquences) (`@ApplicationModuleListener`) et crée les notifications **après le commit**. Fiabilité par le registre d'événements de Spring Modulith (`spring-modulith-starter-jpa`, nouvelle dépendance, table `event_publication` créée par Flyway) : un échec de notification n'annule pas l'action métier, et l'événement est rejoué. Option écartée : création dans la même transaction.
5. **Sobriété** : une seule notification non lue par conversation (un nouveau message met à jour la notification existante). Purge des notifications de plus de 90 jours.
6. **Push (option A)** : pas de push dans ce lot. La livraison via Firebase Cloud Messaging fera l'objet du lot 9c quand le projet Firebase existera (compte de service par variable d'environnement, `google-services.json`, _development build_ Expo). Pas de SMS ni d'e-mail de notification.
7. **Droits** : permission `message:write` (`BUYER`, `PRODUCER`) plus le contrôle de participation : tiers → `404`. `Idempotency-Key` sur l'envoi d'un message ; 30 messages par minute et par utilisateur. Les notifications ne sont visibles que de leur destinataire.

## Conséquences

- Migration V16 : `conversations`, `conversation_participants` (accusés de lecture, table séparée pour qu'une lecture ne touche pas la version de la conversation), `messages`, permission `message:write`. `last_message_at` et `last_read_at` sont mis à jour par des requêtes ciblées qui ne reculent jamais : pas de conflit de verrou optimiste entre les deux parties.
- Migration V17 : `notifications` et tables du registre (`event_publication`, `event_publication_archive`), copiées du schéma PostgreSQL « v2 » fourni par Spring Modulith 2.2.0 (`spring-modulith-events-jdbc`), car Hibernate valide le schéma (`ddl-auto=validate`). Publication supprimée une fois traitée (`completion-mode: delete`), publications en attente rejouées au redémarrage.
- **Sens de l'événement (précision du 2026-12-03)** : `identity` dépend déjà de `notification` (envoi des SMS d'OTP) et `marketplace` dépend d'`identity`. Si `notification` écoutait des événements propres à `marketplace` ou `trade`, il dépendrait de ces modules : cycle refusé par Spring Modulith. Le module `notification` expose donc dans son package racine un événement unique `NotificationRequested` (destinataire, type, sujet, code produit et nom affiché de l'auteur, jamais son numéro) ; `marketplace` (demande reçue, acceptée, refusée), `trade` (offre reçue ; négociation conclue, rompue ; commande livrée, reçue, paiement déclaré, confirmé, annulée) et `messaging` (message reçu) le publient. `notification` ne dépend d'aucun module métier.
- Le texte d'une notification n'est pas stocké : le client le compose à partir du type (traductions éwé et kabiyè possibles plus tard). Le contenu des messages n'apparaît jamais dans une notification.
- Traitement asynchrone (`@EnableAsync`) : la notification apparaît une fraction de seconde après la réponse de l'action métier.
