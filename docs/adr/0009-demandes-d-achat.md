# ADR 0009 — Demandes d'achat : demandes ciblées et besoins ouverts

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 7 (demandes d'achat)

## Contexte

La synthèse prévoit la « publication de demandes d'achat » et la « mise en relation entre vendeurs et acheteurs ». Le numéro d'un vendeur n'est jamais exposé (ADR 0007) : un acheteur qui trouve une annonce n'a aujourd'hui aucun moyen de manifester son intérêt. CLAUDE.md range les demandes d'achat dans le module `marketplace`, et les offres, la négociation et les commandes dans `trade` (lot 8).

## Décisions (validées le 2026-12-03)

1. **Une notion, deux formes (option A)** :
   - **demande ciblée** (`TARGETED`) : un acheteur s'adresse au vendeur d'une annonce publiée. Visible de l'acheteur et du vendeur seulement. Statuts : `PENDING` → `ACCEPTED` ou `DECLINED` (vendeur), `CANCELLED` (acheteur), `EXPIRED`.
   - **besoin ouvert** (`OPEN`) : un acheteur publie ce qu'il cherche. Visible de tous les producteurs. Statuts : `OPEN` → `CLOSED` (acheteur), `EXPIRED`.
     Options écartées : besoins ouverts seuls (pas de contact à partir d'une annonce) ; demandes ciblées seules (pas de publication de besoin).
2. **Contenu** : produit (celui de l'annonce pour une demande ciblée), quantité et unité, **prix proposé** par unité (facultatif, FCFA entiers), date souhaitée (facultative), région de livraison (obligatoire pour un besoin ouvert), message de 500 caractères au plus. Le prix proposé est un quatrième type de prix, distinct du prix demandé (annonce), du prix observé (AgriPrix) et du prix obtenu (commande) : il n'est jamais agrégé avec eux.
3. **Expiration** : à la date souhaitée, sinon 30 jours après la création. Tâche planifiée, comme pour les annonces.
4. **Après acceptation** : la demande est marquée acceptée, sans autre effet. Aucun numéro n'est révélé ; la suite (offres, commande, messagerie) arrive aux lots 8 et 9. Un producteur peut consulter les besoins ouverts mais pas encore y répondre (offres : lot 8).
5. **Règles** : pas de demande sur sa propre annonce ni sur une annonce non publiée ; une seule demande ciblée `PENDING` par acheteur et par annonce ; limite de 30 créations par heure ; `Idempotency-Key` et UUID client acceptés à la création.
6. **Droits** : `purchase-request:create` (rôle `BUYER`), `purchase-request:respond` (rôle `PRODUCER` : demandes reçues, besoins ouverts). Contrôle de propriété sur chaque demande : invisible → `404`, visible mais action interdite → `403`.
7. **Clients** : actions en ligne seulement (pas de file hors ligne). Une demande n'apparaît comme envoyée qu'après la réponse du serveur.

## Conséquences

- Nouvelles tables `purchase_requests` et `purchase_request_status_history` (V14).
- Les écrans « Contact : bientôt » des fiches d'annonce deviennent « Demander ce produit ».
- Le lot 8 rattachera les offres et la négociation aux demandes acceptées et aux besoins ouverts.
