/**
 * Back-office : endpoints /api/v1/admin/** réservés aux rôles internes, statistiques et tableau
 * de bord. Phases 2–3.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Admin")
package tg.agriconnect.admin;

import org.springframework.modulith.ApplicationModule;
