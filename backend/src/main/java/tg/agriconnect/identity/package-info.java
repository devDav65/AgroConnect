/**
 * Identité : utilisateurs, inscription, OTP, connexion, sessions par appareil, rôles et
 * permissions (RBAC), consentements. Phase 2, lot 2.
 *
 * <p>Couches : {@code api} (controllers, DTO), {@code application} (cas d'usage), {@code domain}
 * (entités, règles), {@code infrastructure} (repositories, adaptateurs). Seuls le package racine
 * et les sous-packages annotés {@code @NamedInterface} forment l'API publique du module ; les
 * autres modules y accèdent par cette API ou par des événements applicatifs.
 */
@ApplicationModule(displayName = "Identity")
package tg.agriconnect.identity;

import org.springframework.modulith.ApplicationModule;
