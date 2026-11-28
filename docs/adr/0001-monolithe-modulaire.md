# ADR 0001 — Backend en monolithe modulaire (Spring Boot + Spring Modulith)

- **Statut** : accepté
- **Date** : 2026-11-27
- **Contexte du lot** : phase 2, lot 1

## Contexte

AgriConnect Togo est développé **par une seule personne**, avec un budget limité. Le système couvre beaucoup de domaines : identité, catalogue, annonces, négociation, commandes, messagerie, notifications, modération, puis exploitations, coopératives, transport, paiements, prix et traçabilité. Tous partagent les mêmes utilisateurs et une seule base de données. Les trois interfaces (mobile, web, back-office) consomment la même API.

Il faut un découpage qui garde les domaines indépendants, mais sans le coût d'exploitation d'un système distribué.

## Options

1. **Microservices** : un service par domaine, communication réseau, éventuellement un bus de messages. Isolation forte, mais déploiement, observabilité, transactions distribuées et cohérence des données sont lourds à porter seul. CLAUDE.md §2 l'interdit sauf ADR contraire.
2. **Monolithe « en couches » classique** (`controller/`, `service/`, `repository/` globaux) : simple au départ, mais les frontières entre domaines s'effacent vite et le couplage devient diffus.
3. **Monolithe modulaire** : un seul déployable, un package par module métier, chacun avec sa propre API publique et ses détails internes. Les frontières sont vérifiées automatiquement par Spring Modulith.

## Décision

Option 3.

- Package racine `tg.agriconnect`, un package par module (`identity`, `catalog`, `marketplace`, `trade`…) et un module partagé ouvert `common`.
- Dans chaque module : `api` (controllers, DTO), `application` (cas d'usage), `domain` (entités, règles) et `infrastructure` (repositories, adaptateurs).
- API publique d'un module : son package racine et les sous-packages annotés `@NamedInterface`. Le reste est interne.
- Communication entre modules : appel aux services publics, ou événements applicatifs (`@ApplicationModuleListener`). Jamais d'accès au repository d'un autre module.
- `ModularityTest` (`ApplicationModules.of(...).verify()`) fait échouer le build en cas de cycle ou d'accès à un type interne.
- Les dépendances externes (SMS, e-mail, stockage, push, paiement) sont placées derrière des ports, avec une implémentation de dev et une réelle par profil.

Versions retenues : Spring Boot 4.2.0, Spring Modulith 2.2.0, Java 25 (LTS), toutes stables et vérifiées le 2026-11-27.

## Conséquences

- ✅ Un seul déploiement, une seule base de données, des transactions locales simples : adapté à une infrastructure légère.
- ✅ Les frontières sont explicites et testées. Un module pourra être extrait plus tard si un besoin réel apparaît (charge, équipe).
- ✅ Les événements applicatifs préparent un découplage asynchrone sans bus externe.
- ⚠️ La discipline repose sur la vérification Modulith : elle doit rester verte et ne jamais être désactivée.
- ⚠️ Montée en charge verticale d'abord. Elle suffit largement pour le pilote et le MVP.
