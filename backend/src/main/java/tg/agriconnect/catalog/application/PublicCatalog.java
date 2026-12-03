package tg.agriconnect.catalog.application;

import java.util.List;
import java.util.UUID;
import tg.agriconnect.catalog.LocalizedText;

/**
 * Référentiels actifs, en une seule réponse (lecture publique, mise en cache par les clients).
 *
 * @param regions les 5 régions du Togo
 * @param units unités actives
 * @param categories catégories actives et leurs produits actifs
 */
public record PublicCatalog(List<RegionItem> regions, List<UnitItem> units, List<CategoryItem> categories) {

    public record RegionItem(String code, LocalizedText names) {}

    /**
     * @param kgFactor nombre de kg pour une unité (chaîne décimale, 3 décimales), {@code null} si
     *     aucune conversion fiable
     */
    public record UnitItem(String code, LocalizedText names, String kgFactor) {}

    public record CategoryItem(UUID id, String code, LocalizedText names, List<ProductItem> products) {}

    public record ProductItem(UUID id, String code, LocalizedText names) {}
}
