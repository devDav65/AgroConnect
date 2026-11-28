/**
 * Messagerie : conversations liées à une annonce, une demande d'achat ou une commande, messages
 * et accusés de lecture. Phase 3, lot 9.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Messaging")
package tg.agriconnect.messaging;

import org.springframework.modulith.ApplicationModule;
