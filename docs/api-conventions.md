# Conventions d'API — AgriConnect Togo

Ces règles s'appliquent à tous les endpoints REST du backend. En cas de conflit, [`CLAUDE.md`](../CLAUDE.md) §4.3 fait foi.

## Généralités

- Préfixe : `/api/v1`. Back-office : `/api/v1/admin/**`, réservé aux rôles internes.
- JSON en **camelCase**. Les requêtes et les réponses sont des DTO (records Java) : une entité JPA ne sort jamais d'un controller.
- Ressources au pluriel, en anglais, en kebab-case dans les URL : `/api/v1/listings`, `/api/v1/purchase-requests/{id}`.
- Identifiants : UUID (v7 généré côté serveur, ou fourni par le client mobile pour une ressource créée hors ligne).
- Méthodes : `GET` (lecture), `POST` (création ou action), `PATCH` (modification partielle), `PUT` (remplacement complet, rare), `DELETE`.
- Actions métier : sous-ressource verbale en `POST`, par exemple `POST /api/v1/listings/{id}/publish` ou `POST /api/v1/orders/{id}/cancel`.

## Types de données

| Donnée             | Format JSON                                                            | Exemple                                  |
| ------------------ | ---------------------------------------------------------------------- | ---------------------------------------- |
| Date et heure      | ISO 8601 UTC                                                           | `"2026-11-27T14:05:00Z"`                 |
| Date seule         | ISO 8601                                                               | `"2026-12-15"`                           |
| Montant            | **nombre entier** JSON en FCFA (XOF), jamais une chaîne, suffixe `Xof` | `"priceXof": 150000`                     |
| Quantité           | chaîne décimale (3 décimales max) + unité                              | `"quantity": "12.500", "unitCode": "KG"` |
| Téléphone          | E.164                                                                  | `"+22890123456"`                         |
| Point géographique | `{ "latitude": 6.1319, "longitude": 1.2228 }`                          | WGS 84                                   |
| Énumération        | MAJUSCULES                                                             | `"status": "PUBLISHED"`                  |

L'affichage côté client se fait à l'heure de Lomé (`Africa/Lome`, UTC+0) avec `@agriconnect/shared`.

## Erreurs : Problem Details (RFC 9457)

Toute erreur renvoie `Content-Type: application/problem+json` :

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "La requête contient des champs invalides.",
  "instance": "/api/v1/listings",
  "code": "VALIDATION_FAILED",
  "errors": [{ "field": "priceXof", "code": "Positive", "message": "doit être supérieur à 0" }]
}
```

- `code` : identifiant métier **stable**, toujours présent. Les clients traduisent l'erreur à partir de ce code, jamais à partir de `detail`.
- `errors` : uniquement pour la validation, avec un élément par champ.
- Aucune trace, aucun message technique interne, aucune donnée d'un autre utilisateur.
- Codes transverses (`CommonErrorCode`) :

| Code                     | Statut |
| ------------------------ | ------ |
| `VALIDATION_FAILED`      | 400    |
| `MALFORMED_REQUEST`      | 400    |
| `UNAUTHENTICATED`        | 401    |
| `ACCESS_DENIED`          | 403    |
| `NOT_FOUND`              | 404    |
| `METHOD_NOT_ALLOWED`     | 405    |
| `CONFLICT`               | 409    |
| `UNSUPPORTED_MEDIA_TYPE` | 415    |
| `TOO_MANY_REQUESTS`      | 429    |
| `INTERNAL_ERROR`         | 500    |

- Codes de module : chaque module définit un enum qui implémente `ErrorCode` (par exemple `OTP_EXPIRED` ou `LISTING_NOT_FOUND`) et lève une `BusinessException`.
- **404 ou 403** :
  - ressource que l'appelant n'a pas le droit de **voir** (ex. commande, brouillon ou conversation d'un autre utilisateur) → `404 NOT_FOUND`, exactement comme si elle n'existait pas (anti-énumération) ;
  - ressource **visible** par l'appelant (ex. annonce publiée) mais **action interdite** (ex. la modifier sans en être le propriétaire) → `403 ACCESS_DENIED`.

## Pagination, tri, filtres

Requête : `?page=0&size=20&sort=createdAt,desc`. `page` commence à 0, `size` vaut 20 par défaut et 100 au maximum.

Réponse :

```json
{ "items": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```

Les filtres sont des paramètres nommés explicitement (`?regionCode=MARITIME&minPriceXof=1000`). Seuls les champs de tri autorisés (liste blanche) sont acceptés.

## Idempotence

L'en-tête `Idempotency-Key` (UUID) est accepté sur les `POST` sensibles : annonce, offre, commande, message. Pour une même clé et un même utilisateur, le serveur renvoie la réponse initiale au lieu de créer un doublon. C'est indispensable à la synchronisation hors ligne du mobile.

## Concurrence

Les entités portent une `version`. Une modification concurrente renvoie `409 CONFLICT` : le client recharge la ressource puis réessaie.

## Sécurité

- `Authorization: Bearer <access token>` (lot 2). Le web et l'admin passent par leur BFF (cookies `httpOnly`).
- Permissions `ressource:action` vérifiées sur chaque endpoint, plus un contrôle de propriété sur chaque ressource.
- Ne jamais faire confiance à un rôle, un identifiant d'utilisateur ou un prix envoyé par le client.

## Contrat OpenAPI et client TypeScript

- springdoc génère le contrat. Swagger UI n'est disponible qu'en profil `dev` : http://localhost:8080/swagger-ui.html.
- `make gen-api` exporte `packages/api-client/openapi.json`, puis génère `packages/api-client/src/schema.d.ts`.
- Ne jamais écrire à la main un type qui duplique l'API. Régénérer après chaque changement d'API et committer les deux fichiers : la CI vérifie qu'ils sont à jour.

## Santé

`GET /actuator/health` est public et renvoie `{"status":"UP"}`. C'est le seul endpoint Actuator exposé.
