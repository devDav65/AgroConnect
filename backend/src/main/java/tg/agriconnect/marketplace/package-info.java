/**
 * AgriMarket : annonces de vente, demandes d'achat, recherche et filtres (texte, géographie).
 * Phase 3, lots 6–7.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Marketplace")
package tg.agriconnect.marketplace;

import org.springframework.modulith.ApplicationModule;
