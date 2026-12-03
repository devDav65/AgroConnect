package tg.agriconnect.catalog.admin;

import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.catalog.LocalizedText;

/** Vues des référentiels pour le back-office (actifs et inactifs). */
public final class CatalogViews {

    private CatalogViews() {}

    /** {@code productCount} : produits de la catégorie, actifs ou non. */
    public record CategoryView(
            UUID id,
            String code,
            LocalizedText names,
            int sortOrder,
            boolean active,
            long productCount,
            Instant updatedAt,
            long version) {}

    public record ProductView(
            UUID id,
            String code,
            UUID categoryId,
            String categoryCode,
            LocalizedText names,
            int sortOrder,
            boolean active,
            Instant updatedAt,
            long version) {}

    /** {@code kgFactor} : chaîne décimale (3 décimales), {@code null} sans conversion fiable. */
    public record UnitView(
            String code,
            LocalizedText names,
            String kgFactor,
            int sortOrder,
            boolean active,
            Instant updatedAt,
            long version) {}
}
