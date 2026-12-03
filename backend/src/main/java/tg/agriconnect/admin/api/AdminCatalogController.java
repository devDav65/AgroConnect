package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.catalog.admin.CatalogAdministration;
import tg.agriconnect.catalog.admin.CatalogCommands.CategoryChanges;
import tg.agriconnect.catalog.admin.CatalogCommands.NewCategory;
import tg.agriconnect.catalog.admin.CatalogCommands.NewProduct;
import tg.agriconnect.catalog.admin.CatalogCommands.NewUnit;
import tg.agriconnect.catalog.admin.CatalogCommands.ProductChanges;
import tg.agriconnect.catalog.admin.CatalogCommands.UnitChanges;
import tg.agriconnect.catalog.admin.CatalogViews.CategoryView;
import tg.agriconnect.catalog.admin.CatalogViews.ProductView;
import tg.agriconnect.catalog.admin.CatalogViews.UnitView;
import tg.agriconnect.common.infrastructure.OpenApiConfig;

/**
 * Référentiels dans le back-office : catégories, produits, unités. Lecture et modification
 * réservées à {@code catalog:manage} ; les listes sont courtes (pas de pagination). Les régions
 * (données officielles) se lisent sur {@code GET /api/v1/catalog}.
 */
@RestController
@RequestMapping("/api/v1/admin/catalog")
@Validated
@PreAuthorize("hasAuthority('catalog:manage')")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — référentiels", description = "Catégories, produits et unités")
class AdminCatalogController {

    private final CatalogAdministration catalog;

    AdminCatalogController(CatalogAdministration catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    @Operation(summary = "Catégories (actives et désactivées)")
    List<CategoryView> categories() {
        return catalog.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une catégorie", description = "Le code ne pourra plus changer.")
    CategoryView createCategory(@Valid @RequestBody NewCategory request) {
        return catalog.createCategory(request, CurrentAdmin.id());
    }

    @PutMapping("/categories/{categoryId}")
    @Operation(summary = "Modifier une catégorie", description = "Libellés et ordre ; version lue obligatoire.")
    CategoryView updateCategory(@PathVariable UUID categoryId, @Valid @RequestBody CategoryChanges request) {
        return catalog.updateCategory(categoryId, request, CurrentAdmin.id());
    }

    @PostMapping("/categories/{categoryId}/activation")
    @Operation(summary = "Activer une catégorie")
    CategoryView activateCategory(@PathVariable UUID categoryId) {
        return catalog.setCategoryActive(categoryId, true, CurrentAdmin.id());
    }

    @PostMapping("/categories/{categoryId}/deactivation")
    @Operation(
            summary = "Désactiver une catégorie",
            description = "Ses produits disparaissent du catalogue public sans être modifiés.")
    CategoryView deactivateCategory(@PathVariable UUID categoryId) {
        return catalog.setCategoryActive(categoryId, false, CurrentAdmin.id());
    }

    @GetMapping("/products")
    @Operation(summary = "Produits (actifs et désactivés)")
    List<ProductView> products(
            @Parameter(description = "Seulement les produits de cette catégorie") @RequestParam(required = false)
                    UUID categoryId) {
        return catalog.listProducts(categoryId);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Créer un produit",
            description = "Dans une catégorie active ; le code ne pourra plus changer.")
    ProductView createProduct(@Valid @RequestBody NewProduct request) {
        return catalog.createProduct(request, CurrentAdmin.id());
    }

    @PutMapping("/products/{productId}")
    @Operation(summary = "Modifier un produit", description = "Catégorie, libellés et ordre ; version lue obligatoire.")
    ProductView updateProduct(@PathVariable UUID productId, @Valid @RequestBody ProductChanges request) {
        return catalog.updateProduct(productId, request, CurrentAdmin.id());
    }

    @PostMapping("/products/{productId}/activation")
    @Operation(summary = "Activer un produit", description = "Sa catégorie doit être active.")
    ProductView activateProduct(@PathVariable UUID productId) {
        return catalog.setProductActive(productId, true, CurrentAdmin.id());
    }

    @PostMapping("/products/{productId}/deactivation")
    @Operation(summary = "Désactiver un produit")
    ProductView deactivateProduct(@PathVariable UUID productId) {
        return catalog.setProductActive(productId, false, CurrentAdmin.id());
    }

    @GetMapping("/units")
    @Operation(summary = "Unités (actives et désactivées)")
    List<UnitView> units() {
        return catalog.listUnits();
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Créer une unité",
            description = "Facteur vers le kg facultatif (absent = pas de conversion fiable), immuable ensuite.")
    UnitView createUnit(@Valid @RequestBody NewUnit request) {
        return catalog.createUnit(request, CurrentAdmin.id());
    }

    @PutMapping("/units/{unitCode}")
    @Operation(summary = "Modifier une unité", description = "Libellés et ordre seulement ; version lue obligatoire.")
    UnitView updateUnit(@PathVariable String unitCode, @Valid @RequestBody UnitChanges request) {
        return catalog.updateUnit(unitCode, request, CurrentAdmin.id());
    }

    @PostMapping("/units/{unitCode}/activation")
    @Operation(summary = "Activer une unité")
    UnitView activateUnit(@PathVariable String unitCode) {
        return catalog.setUnitActive(unitCode, true, CurrentAdmin.id());
    }

    @PostMapping("/units/{unitCode}/deactivation")
    @Operation(summary = "Désactiver une unité")
    UnitView deactivateUnit(@PathVariable String unitCode) {
        return catalog.setUnitActive(unitCode, false, CurrentAdmin.id());
    }
}
