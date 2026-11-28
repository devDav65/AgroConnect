/**
 * Fichiers et photos : URL pré-signées, contrôle du type MIME et de la taille, miniatures,
 * bucket privé. Phase 3.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Storage")
package tg.agriconnect.storage;

import org.springframework.modulith.ApplicationModule;
