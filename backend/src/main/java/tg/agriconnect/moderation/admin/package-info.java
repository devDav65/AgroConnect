/**
 * API publique du module moderation pour le back-office (ADR 0012) : vérifications d'identité,
 * signalements, litiges. Utilisée par le module {@code admin}, qui porte les endpoints {@code
 * /api/v1/admin/**}.
 */
@NamedInterface("admin")
package tg.agriconnect.moderation.admin;

import org.springframework.modulith.NamedInterface;
