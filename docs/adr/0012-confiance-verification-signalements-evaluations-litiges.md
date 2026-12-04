# ADR 0012 — Confiance : vérification d'identité, signalements, modération, évaluations et litiges

- **Statut** : accepté
- **Date** : 2026-12-04
- **Contexte du lot** : phase 3, lot 10 (10a : backend ; 10b : back-office ; 10c : écrans mobile et web)

## Contexte

La synthèse demande la « vérification des utilisateurs », l'« évaluation des vendeurs et acheteurs », le traitement des « signalements, litiges et réclamations » et la modération des annonces et contenus (§4.1, §4.2, §5.2, §5.3, §8). Les comptes ont déjà un statut de vérification (`UNVERIFIED`, `PENDING`, `VERIFIED`, `REJECTED`) et le back-office sait suspendre un compte. AgriConnect ne détient pas de fonds : un litige ne peut donner lieu qu'à une médiation. Une pièce d'identité est une donnée personnelle sensible (collecte minimale, consentement, accès restreint : `CLAUDE.md` §5).

## Décisions (validées le 2026-12-04)

1. **Vérification d'identité (D1-A)** : l'utilisateur dépose la photo d'une « pièce d'identité officielle » (recto, verso facultatif ; liste exacte des pièces acceptées : `TODO(verify)` avec le propriétaire), après un consentement explicite enregistré. Les photos vont dans un **bucket séparé, privé**, lisible seulement par une URL signée de 5 minutes ; chaque consultation est journalisée (`audit_logs`). Le compte passe `PENDING` ; l'équipe décide `VERIFIED` ou `REJECTED` (motif). Les photos sont **supprimées 30 jours après la décision** ; seule la décision reste. Option écartée : vérification sans document (moins fiable, sans trace).
2. **Signalements** : annonce, besoin ouvert, message ou compte ; motif parmi `FRAUD`, `PROHIBITED`, `WRONG_INFO`, `SPAM`, `ABUSE`, `OTHER`, commentaire facultatif (500). On ne signale que ce qu'on peut voir ; un seul signalement ouvert par auteur et par contenu ; 10 signalements par heure et par utilisateur.
3. **Modération** : un signalement est classé sans suite ou traité par une action : retrait d'une annonce (**D3-A** : statut `REMOVED` définitif, non republiable, vendeur notifié avec le motif), masquage d'un message, suspension du compte (existant). Toutes les actions sont journalisées (qui, quoi, quand, avant/après).
4. **Contexte d'un message signalé (D4-A)** : le modérateur voit le message signalé et ses 5 messages précédents de la même conversation, et rien d'autre ; chaque consultation est journalisée. L'équipe n'a aucun accès libre aux conversations.
5. **Évaluations (D2-B)** : après une commande `COMPLETED`, chaque partie note l'autre (1 à 5, commentaire facultatif de 300 caractères), une fois, sans modification. **Notation à l'aveugle** : une note n'est publiée que lorsque les deux parties ont noté, ou 14 jours après la fin de la commande (tâche planifiée). Moyenne et nombre de notes publiées sont affichés avec le nom de la partie ; un commentaire peut être signalé et masqué.
6. **Litiges** : sur une commande non annulée, jusqu'à 30 jours après sa fin, une partie ouvre un litige (motif, description). Le support le clôt (`RESOLVED` ou `REJECTED`) avec une conclusion visible des deux parties. Médiation seulement : aucun remboursement ni pénalité automatique.
7. **Droits** : utilisateurs `verification:request` et `report:create` (tous les rôles utilisateurs), `rating:write` et `dispute:write` (`BUYER`, `PRODUCER`) ; équipe `verification:review` et `report:review` (`SUPER_ADMIN`, `ADMIN`, `MODERATOR`), `dispute:manage` (`SUPER_ADMIN`, `ADMIN`, `SUPPORT`).

## Conséquences

- Nouvelles tables (module `moderation`) : vérifications, signalements, évaluations, litiges ; nouveaux types de notification.
- Nouvelle variable `S3_PRIVATE_BUCKET` (bucket des pièces d'identité), créé au démarrage de l'infra de dev.
- Les annonces gagnent le statut `REMOVED` ; les messages un masquage par la modération, distinct de la suppression par l'auteur.
