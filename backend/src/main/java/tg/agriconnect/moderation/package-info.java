/**
 * Confiance : vérification des utilisateurs, signalements, litiges, évaluations. Phase 3, lot
 * 10.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Moderation")
package tg.agriconnect.moderation;

import org.springframework.modulith.ApplicationModule;
