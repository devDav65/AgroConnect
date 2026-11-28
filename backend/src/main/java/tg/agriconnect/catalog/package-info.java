/**
 * Référentiels : catégories, produits, unités (conversion vers le kg), régions et localités.
 * Phase 3, lot 5.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Catalog")
package tg.agriconnect.catalog;

import org.springframework.modulith.ApplicationModule;
