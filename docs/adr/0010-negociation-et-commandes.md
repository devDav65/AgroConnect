# ADR 0010 — Négociation, commandes et réservation du stock

- **Statut** : accepté
- **Date** : 2026-12-03
- **Contexte du lot** : phase 3, lot 8 (8a : backend ; 8b : écrans)

## Contexte

La synthèse prévoit la « négociation des prix », la « gestion des commandes et de leur statut » et l'« historique des transactions ». Le paiement se fait hors plateforme en MVP : il est seulement déclaré puis confirmé par les parties (CLAUDE.md §6). Une commande ou une réservation de stock n'est confirmée qu'après la réponse du serveur. Le lot 7 a livré les demandes ciblées (acceptées par le vendeur) et les besoins ouverts (ADR 0009).

## Décisions (validées le 2026-12-03)

1. **Point de départ (option A)** : une négociation s'ouvre avec sa première offre, uniquement
   - sur une **demande ciblée acceptée** (par l'acheteur ou le vendeur) ; une seule négociation par demande ;
   - sur un **besoin ouvert**, par un producteur qui cite une de ses annonces publiées du même produit ; une seule négociation par paire (besoin, annonce), plusieurs producteurs possibles.
     Option écartée : offre directe sur une annonce, qui doublerait la demande ciblée.
2. **Offres** : quantité (dans l'unité de l'annonce), prix par unité en FCFA entiers, date de livraison facultative, note de 300 caractères au plus. Les offres alternent : on ne répond pas à sa propre offre. Accepter vise une offre précise (`offerId`) : seule la dernière offre de l'autre partie est acceptable.
3. **Fin d'une négociation** : `AGREED` (offre acceptée → commande), `BROKEN` (rompue par une partie), `EXPIRED` (14 jours sans nouvelle offre, tâche planifiée).
4. **Commande** : créée `CONFIRMED` dans la même transaction que l'acceptation. Prix obtenu par unité (`unit_price_xof`) et total arrondi au franc le plus proche (`total_xof`) : troisième type de prix, jamais mélangé au prix demandé ni au prix proposé. Statuts : `CONFIRMED` → `DELIVERED` (vendeur) → `RECEIVED` (acheteur) → `COMPLETED` (reçue et paiement confirmé) ; `CANCELLED` avec motif, par l'une ou l'autre partie tant que rien n'est livré. Paiement suivi à part : `NONE` → `DECLARED` (acheteur) → `CONFIRMED` (vendeur). AgriConnect ne détient aucun fonds.
5. **Stock (option A)** : la confirmation retire la quantité de l'annonce, ligne verrouillée (`SELECT … FOR UPDATE`) ; quantité insuffisante → `409 STOCK_INSUFFICIENT`. À 0, l'annonce est close avec `sold_out = true`. Une annulation rend la quantité ; si cette commande avait épuisé l'annonce et qu'elle n'est pas expirée, l'annonce est republiée. Option écartée : pas de réservation (risque de vendre deux fois).
6. **Module** : `trade` ; la réservation passe par le service public de `marketplace`, jamais par son dépôt.
7. **Droits** : `negotiation:write` et `order:write` (rôles `BUYER` et `PRODUCER`), plus le contrôle de la partie concernée : tiers → `404`, action réservée à l'autre partie → `403`. `version` sur toutes les écritures, `Idempotency-Key` sur la création d'offres, 60 offres par heure et par utilisateur.
8. **Découpage** : 8a (backend, client TS), 8b (écrans mobile et web).

## Conséquences

- Migration V15 : `negotiations`, `offers`, `orders`, `order_status_history`, `listings.sold_out`, permissions.
- La quantité affichée d'une annonce baisse au fil des commandes confirmées.
- Évaluations, litiges, messagerie libre et notifications restent hors du lot 8.
