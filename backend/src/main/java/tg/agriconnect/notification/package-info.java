/**
 * Notifications in-app, push, SMS et e-mail derrière des ports, préférences par type. Phases
 * 2–3.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Notification")
package tg.agriconnect.notification;

import org.springframework.modulith.ApplicationModule;
