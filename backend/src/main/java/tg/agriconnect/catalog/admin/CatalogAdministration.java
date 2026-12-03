package tg.agriconnect.catalog.admin;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.LocalizedText;
import tg.agriconnect.catalog.admin.CatalogCommands.CategoryChanges;
import tg.agriconnect.catalog.admin.CatalogCommands.NewCategory;
import tg.agriconnect.catalog.admin.CatalogCommands.NewProduct;
import tg.agriconnect.catalog.admin.CatalogCommands.NewUnit;
import tg.agriconnect.catalog.admin.CatalogCommands.ProductChanges;
import tg.agriconnect.catalog.admin.CatalogCommands.UnitChanges;
import tg.agriconnect.catalog.admin.CatalogViews.CategoryView;
import tg.agriconnect.catalog.admin.CatalogViews.ProductView;
import tg.agriconnect.catalog.admin.CatalogViews.UnitView;
import tg.agriconnect.catalog.application.KgFactors;
import tg.agriconnect.catalog.domain.CatalogErrorCode;
import tg.agriconnect.catalog.domain.Category;
import tg.agriconnect.catalog.domain.Names;
import tg.agriconnect.catalog.domain.Product;
import tg.agriconnect.catalog.domain.Unit;
import tg.agriconnect.catalog.infrastructure.CategoryRepository;
import tg.agriconnect.catalog.infrastructure.ProductRepository;
import tg.agriconnect.catalog.infrastructure.UnitRepository;
import tg.agriconnect.common.audit.AuditAction;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;

/**
 * Gestion des catégories, produits et unités par le back-office. Règles : codes immuables, facteur
 * de conversion d'une unité immuable, désactivation au lieu de suppression, produit actif
 * seulement dans une catégorie active, verrouillage optimiste ({@code version}). Chaque
 * modification est consignée dans {@code audit_logs} avec l'état avant et après.
 */
@Service
public class CatalogAdministration {

    static final String TARGET_CATEGORY = "CATEGORY";
    static final String TARGET_PRODUCT = "PRODUCT";

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final UnitRepository units;
    private final AuditLogger auditLogger;

    CatalogAdministration(
            CategoryRepository categories, ProductRepository products, UnitRepository units, AuditLogger auditLogger) {
        this.categories = categories;
        this.products = products;
        this.units = units;
        this.auditLogger = auditLogger;
    }

    // --- Catégories ------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CategoryView> listCategories() {
        Map<UUID, Long> counts = products.countByCategory().stream()
                .collect(Collectors.toMap(
                        ProductRepository.CategoryCount::getCategoryId, ProductRepository.CategoryCount::getTotal));
        return categories.findAllByOrderBySortOrderAscCodeAsc().stream()
                .map(c -> view(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public CategoryView createCategory(NewCategory command, UUID actorId) {
        if (categories.existsByCode(command.code())) {
            throw codeTaken();
        }
        Category category = new Category(command.code(), names(command.names()), command.sortOrder());
        saveNew(() -> categories.saveAndFlush(category));
        auditLogger.record(AuditEntry.of(CatalogAuditAction.CATEGORY_CREATED)
                .actor(actorId)
                .target(TARGET_CATEGORY, category.getId())
                .after(state(category)));
        return view(category, 0);
    }

    @Transactional
    public CategoryView updateCategory(UUID id, CategoryChanges changes, UUID actorId) {
        Category category = requireCategory(id);
        requireVersion(category.getVersion(), changes.version());
        Map<String, Object> before = state(category);
        category.rename(names(changes.names()), changes.sortOrder());
        categories.flush();
        auditLogger.record(AuditEntry.of(CatalogAuditAction.CATEGORY_UPDATED)
                .actor(actorId)
                .target(TARGET_CATEGORY, id)
                .before(before)
                .after(state(category)));
        return view(category, productCount(id));
    }

    /** Désactiver une catégorie retire aussi ses produits du catalogue public (sans les modifier). */
    @Transactional
    public CategoryView setCategoryActive(UUID id, boolean active, UUID actorId) {
        Category category = requireCategory(id);
        if (category.isActive() != active) {
            category.setActive(active);
            categories.flush();
            auditLogger.record(AuditEntry.of(
                            active ? CatalogAuditAction.CATEGORY_ACTIVATED : CatalogAuditAction.CATEGORY_DEACTIVATED)
                    .actor(actorId)
                    .target(TARGET_CATEGORY, id)
                    .before(Map.of("active", !active))
                    .after(Map.of("active", active, "code", category.getCode())));
        }
        return view(category, productCount(id));
    }

    // --- Produits --------------------------------------------------------------------------

    /** Tous les produits, ou ceux d'une catégorie. */
    @Transactional(readOnly = true)
    public List<ProductView> listProducts(UUID categoryId) {
        Map<UUID, String> categoryCodes =
                categories.findAll().stream().collect(Collectors.toMap(Category::getId, Category::getCode));
        List<Product> found = categoryId == null
                ? products.findAllByOrderBySortOrderAscCodeAsc()
                : products.findByCategoryIdOrderBySortOrderAscCodeAsc(categoryId);
        return found.stream()
                .map(p -> view(p, categoryCodes.get(p.getCategoryId())))
                .toList();
    }

    @Transactional
    public ProductView createProduct(NewProduct command, UUID actorId) {
        Category category = requireCategory(command.categoryId());
        if (products.existsByCode(command.code())) {
            throw codeTaken();
        }
        Product product = new Product(category, command.code(), names(command.names()), command.sortOrder());
        saveNew(() -> products.saveAndFlush(product));
        auditLogger.record(AuditEntry.of(CatalogAuditAction.PRODUCT_CREATED)
                .actor(actorId)
                .target(TARGET_PRODUCT, product.getId())
                .after(state(product, category)));
        return view(product, category.getCode());
    }

    @Transactional
    public ProductView updateProduct(UUID id, ProductChanges changes, UUID actorId) {
        Product product = requireProduct(id);
        requireVersion(product.getVersion(), changes.version());
        Category previous = requireCategory(product.getCategoryId());
        Category category = requireCategory(changes.categoryId());
        Map<String, Object> before = state(product, previous);
        product.update(category, names(changes.names()), changes.sortOrder());
        products.flush();
        auditLogger.record(AuditEntry.of(CatalogAuditAction.PRODUCT_UPDATED)
                .actor(actorId)
                .target(TARGET_PRODUCT, id)
                .before(before)
                .after(state(product, category)));
        return view(product, category.getCode());
    }

    @Transactional
    public ProductView setProductActive(UUID id, boolean active, UUID actorId) {
        Product product = requireProduct(id);
        Category category = requireCategory(product.getCategoryId());
        if (product.isActive() != active) {
            if (active) {
                product.activate(category);
            } else {
                product.deactivate();
            }
            products.flush();
            auditLogger.record(AuditEntry.of(
                            active ? CatalogAuditAction.PRODUCT_ACTIVATED : CatalogAuditAction.PRODUCT_DEACTIVATED)
                    .actor(actorId)
                    .target(TARGET_PRODUCT, id)
                    .before(Map.of("active", !active))
                    .after(Map.of("active", active, "code", product.getCode())));
        }
        return view(product, category.getCode());
    }

    // --- Unités ----------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<UnitView> listUnits() {
        return units.findAllByOrderBySortOrderAscCodeAsc().stream()
                .map(CatalogAdministration::view)
                .toList();
    }

    @Transactional
    public UnitView createUnit(NewUnit command, UUID actorId) {
        if (units.existsById(command.code())) {
            throw codeTaken();
        }
        BigDecimal factor = command.kgFactor() == null ? null : new BigDecimal(command.kgFactor());
        if (factor != null && factor.signum() == 0) {
            throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "Facteur nul");
        }
        Unit unit = new Unit(command.code(), names(command.names()), factor, command.sortOrder());
        saveNew(() -> units.saveAndFlush(unit));
        recordUnit(CatalogAuditAction.UNIT_CREATED, actorId, null, state(unit));
        return view(unit);
    }

    @Transactional
    public UnitView updateUnit(String code, UnitChanges changes, UUID actorId) {
        Unit unit = requireUnit(code);
        requireVersion(unit.getVersion(), changes.version());
        Map<String, Object> before = state(unit);
        unit.rename(names(changes.names()), changes.sortOrder());
        units.flush();
        recordUnit(CatalogAuditAction.UNIT_UPDATED, actorId, before, state(unit));
        return view(unit);
    }

    @Transactional
    public UnitView setUnitActive(String code, boolean active, UUID actorId) {
        Unit unit = requireUnit(code);
        if (unit.isActive() != active) {
            unit.setActive(active);
            units.flush();
            recordUnit(
                    active ? CatalogAuditAction.UNIT_ACTIVATED : CatalogAuditAction.UNIT_DEACTIVATED,
                    actorId,
                    Map.of("code", code, "active", !active),
                    Map.of("code", code, "active", active));
        }
        return view(unit);
    }

    // --- Outils ----------------------------------------------------------------------------

    /** Les unités ont pour clé leur code (pas d'UUID) : il figure dans l'état journalisé. */
    private void recordUnit(AuditAction action, UUID actorId, Map<String, Object> before, Map<String, Object> after) {
        auditLogger.record(AuditEntry.of(action).actor(actorId).before(before).after(after));
    }

    private static Names names(LocalizedText text) {
        try {
            return Names.of(text);
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, invalid.getMessage());
        }
    }

    private static void requireVersion(Long current, Long expected) {
        if (!Objects.equals(current, expected)) {
            throw new BusinessException(CommonErrorCode.CONFLICT, "Modifié entre-temps par quelqu'un d'autre");
        }
    }

    /** Code pris entre la vérification et l'insertion (deux admins en même temps). */
    private static void saveNew(Runnable save) {
        try {
            save.run();
        } catch (DataIntegrityViolationException duplicate) {
            throw codeTaken();
        }
    }

    private static BusinessException codeTaken() {
        return new BusinessException(CatalogErrorCode.CATALOG_CODE_TAKEN, "Code déjà utilisé");
    }

    private Category requireCategory(UUID id) {
        return categories
                .findById(id)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.CATEGORY_NOT_FOUND, "Catégorie inconnue"));
    }

    private Product requireProduct(UUID id) {
        return products.findById(id)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.PRODUCT_NOT_FOUND, "Produit inconnu"));
    }

    private Unit requireUnit(String code) {
        return units.findById(code)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.UNIT_NOT_FOUND, "Unité inconnue"));
    }

    private long productCount(UUID categoryId) {
        return products.countByCategoryId(categoryId);
    }

    private static Map<String, Object> names(Names names, Map<String, Object> into) {
        into.put("nameFr", names.fr());
        into.put("nameEe", names.ee());
        into.put("nameKbp", names.kbp());
        return into;
    }

    private static Map<String, Object> state(Category c) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("code", c.getCode());
        names(c.getNames(), state);
        state.put("sortOrder", c.getSortOrder());
        state.put("active", c.isActive());
        return state;
    }

    private static Map<String, Object> state(Product p, Category category) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("code", p.getCode());
        state.put("categoryCode", category.getCode());
        names(p.getNames(), state);
        state.put("sortOrder", p.getSortOrder());
        state.put("active", p.isActive());
        return state;
    }

    private static Map<String, Object> state(Unit u) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("code", u.getCode());
        names(u.getNames(), state);
        state.put("kgFactor", KgFactors.format(u.getKgFactor()));
        state.put("sortOrder", u.getSortOrder());
        state.put("active", u.isActive());
        return state;
    }

    private static CategoryView view(Category c, long productCount) {
        return new CategoryView(
                c.getId(),
                c.getCode(),
                c.getNames().toText(),
                c.getSortOrder(),
                c.isActive(),
                productCount,
                c.getUpdatedAt(),
                c.getVersion());
    }

    private static ProductView view(Product p, String categoryCode) {
        return new ProductView(
                p.getId(),
                p.getCode(),
                p.getCategoryId(),
                categoryCode,
                p.getNames().toText(),
                p.getSortOrder(),
                p.isActive(),
                p.getUpdatedAt(),
                p.getVersion());
    }

    private static UnitView view(Unit u) {
        return new UnitView(
                u.getCode(),
                u.getNames().toText(),
                KgFactors.format(u.getKgFactor()),
                u.getSortOrder(),
                u.isActive(),
                u.getUpdatedAt(),
                u.getVersion());
    }
}
