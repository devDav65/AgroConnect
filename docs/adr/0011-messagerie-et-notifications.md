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
4. **Notifications in-app (option A)** : les modules publient des événements applicatifs ; le module `notification` les écoute (`@ApplicationModuleListener`) et crée les notifications **après le commit**. Fiabilité par le registre d'événements de Spring Modulith (`spring-modulith-starter-jpa`, nouvelle dépendance, table `event_publication` créée par Flyway) : un échec de notification n'annule pas l'action métier, et l'événement est rejoué. Option écartée : création dans la même transaction.
5. **Sobriété** : une seule notification non lue par conversation (un nouveau message met à jour la notification existante). Purge des notifications de plus de 90 jours.
6. **Push (option A)** : pas de push dans ce lot. La livraison via Firebase Cloud Messaging fera l'objet du lot 9c quand le projet Firebase existera (compte de service par variable d'environnement, `google-services.json`, _development build_ Expo). Pas de SMS ni d'e-mail de notification.
7. **Droits** : permission `message:write` (`BUYER`, `PRODUCER`) plus le contrôle de participation : tiers → `404`. `Idempotency-Key` sur l'envoi d'un message ; 30 messages par minute et par utilisateur. Les notifications ne sont visibles que de leur destinataire.

## Conséquences

- Migration V16 : `conversations`, `conversation_participants`, `messages`, `notifications`, `event_publication`, permission `message:write`.
- `marketplace` et `trade` publient des événements (demande reçue, acceptée, refusée ; offre reçue ; négociation conclue, rompue ; commande livrée, reçue, paiement déclaré, confirmé, annulée).
- Le registre d'événements ajoute une table technique et une reprise des événements non traités au démarrage.
