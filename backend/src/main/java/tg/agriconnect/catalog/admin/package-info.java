/**
 * API publique du module catalog pour le back-office (lot 5) : gestion des catégories, produits
 * et unités. Utilisée par le module {@code admin}, qui porte les endpoints {@code
 * /api/v1/admin/catalog/**}. Les régions sont des données officielles en lecture seule.
 */
@NamedInterface("admin")
package tg.agriconnect.catalog.admin;

import org.springframework.modulith.NamedInterface;
