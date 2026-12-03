package tg.agriconnect.catalog;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.domain.Product;
import tg.agriconnect.catalog.infrastructure.CategoryRepository;
import tg.agriconnect.catalog.infrastructure.ProductRepository;
import tg.agriconnect.catalog.infrastructure.RegionRepository;
import tg.agriconnect.catalog.infrastructure.UnitRepository;

/** API publique du catalogue pour les autres modules (annonces) : références actives par code. */
@Service
public class CatalogLookup {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final UnitRepository units;
    private final RegionRepository regions;

    CatalogLookup(
            ProductRepository products, CategoryRepository categories, UnitRepository units, RegionRepository regions) {
        this.products = products;
        this.categories = categories;
        this.units = units;
        this.regions = regions;
    }

    /** Produit actif d'une catégorie active. */
    public record ProductRef(UUID id, String code, UUID categoryId, String categoryCode) {}

    /** {@code kgFactor} absent : pas de conversion fiable vers le kg. */
    public record UnitRef(String code, BigDecimal kgFactor) {}

    @Transactional(readOnly = true)
    public Optional<ProductRef> activeProduct(String code) {
        return products.findByCode(code)
                .filter(product -> product.isActive())
                .flatMap(product -> categories
                        .findById(product.getCategoryId())
                        .filter(category -> category.isActive())
                        .map(category -> new ProductRef(
                                product.getId(), product.getCode(), category.getId(), category.getCode())));
    }

    /** Produits par identifiant, actifs ou non (affichage d'annonces existantes). */
    @Transactional(readOnly = true)
    public Map<UUID, ProductRef> productsById(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<Product> found = products.findAllById(ids);
        Map<UUID, String> categoryCodes = new HashMap<>();
        categories
                .findAllById(found.stream().map(Product::getCategoryId).collect(Collectors.toSet()))
                .forEach(category -> categoryCodes.put(category.getId(), category.getCode()));
        Map<UUID, ProductRef> result = new HashMap<>();
        for (Product product : found) {
            result.put(
                    product.getId(),
                    new ProductRef(
                            product.getId(),
                            product.getCode(),
                            product.getCategoryId(),
                            categoryCodes.get(product.getCategoryId())));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Optional<UnitRef> activeUnit(String code) {
        return units.findById(code)
                .filter(unit -> unit.isActive())
                .map(unit -> new UnitRef(unit.getCode(), unit.getKgFactor()));
    }

    @Transactional(readOnly = true)
    public boolean regionExists(String code) {
        return regions.existsById(code);
    }
}
