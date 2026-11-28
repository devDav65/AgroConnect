/**
 * Transactions : offres et négociation, commandes, historique des statuts, paiement déclaré hors
 * plateforme. Phase 3, lots 7–8.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Trade")
package tg.agriconnect.trade;

import org.springframework.modulith.ApplicationModule;
