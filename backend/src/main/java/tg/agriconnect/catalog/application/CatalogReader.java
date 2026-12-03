package tg.agriconnect.catalog.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.application.PublicCatalog.CategoryItem;
import tg.agriconnect.catalog.application.PublicCatalog.ProductItem;
import tg.agriconnect.catalog.application.PublicCatalog.RegionItem;
import tg.agriconnect.catalog.application.PublicCatalog.UnitItem;
import tg.agriconnect.catalog.infrastructure.CategoryRepository;
import tg.agriconnect.catalog.infrastructure.ProductRepository;
import tg.agriconnect.catalog.infrastructure.RegionRepository;
import tg.agriconnect.catalog.infrastructure.UnitRepository;

/** Lecture des référentiels actifs pour les clients (mobile, web). */
@Service
public class CatalogReader {

    private final RegionRepository regions;
    private final UnitRepository units;
    private final CategoryRepository categories;
    private final ProductRepository products;

    CatalogReader(
            RegionRepository regions, UnitRepository units, CategoryRepository categories, ProductRepository products) {
        this.regions = regions;
        this.units = units;
        this.categories = categories;
        this.products = products;
    }

    /** Catégories inactives exclues, avec leurs produits ; produits inactifs exclus. */
    @Transactional(readOnly = true)
    public PublicCatalog activeCatalog() {
        Map<UUID, List<ProductItem>> productsByCategory = products.findByActiveTrueOrderBySortOrderAscCodeAsc().stream()
                .collect(Collectors.groupingBy(
                        p -> p.getCategoryId(),
                        Collectors.mapping(
                                p -> new ProductItem(
                                        p.getId(), p.getCode(), p.getNames().toText()),
                                Collectors.toList())));
        return new PublicCatalog(
                regions.findAllByOrderBySortOrderAscCodeAsc().stream()
                        .map(r -> new RegionItem(r.getCode(), r.getNames().toText()))
                        .toList(),
                units.findByActiveTrueOrderBySortOrderAscCodeAsc().stream()
                        .map(u -> new UnitItem(u.getCode(), u.getNames().toText(), KgFactors.format(u.getKgFactor())))
                        .toList(),
                categories.findByActiveTrueOrderBySortOrderAscCodeAsc().stream()
                        .map(c -> new CategoryItem(
                                c.getId(),
                                c.getCode(),
                                c.getNames().toText(),
                                productsByCategory.getOrDefault(c.getId(), List.of())))
                        .toList());
    }
}
