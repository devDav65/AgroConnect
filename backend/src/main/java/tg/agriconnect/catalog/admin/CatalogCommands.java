package tg.agriconnect.catalog.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import tg.agriconnect.catalog.LocalizedText;
import tg.agriconnect.catalog.domain.CatalogCodes;

/** Requêtes du back-office sur les référentiels (corps JSON validés). */
public final class CatalogCommands {

    public static final int SORT_ORDER_MAX = 9999;

    /** Facteur vers le kg : chaîne décimale positive, 3 décimales au plus. */
    public static final String KG_FACTOR_REGEX = "^(0|[1-9]\\d{0,10})(\\.\\d{1,3})?$";

    private CatalogCommands() {}

    /** Nouvelle catégorie ; le code ne pourra plus changer. */
    public record NewCategory(
            @NotNull @Size(max = CatalogCodes.MAX_LENGTH) @Pattern(regexp = CatalogCodes.REGEX)
            String code,

            @NotNull @Valid LocalizedText names,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder) {}

    /** {@code version} : version lue avant modification (verrouillage optimiste). */
    public record CategoryChanges(
            @NotNull @Valid LocalizedText names,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder,
            @NotNull Long version) {}

    public record NewProduct(
            @NotNull UUID categoryId,

            @NotNull @Size(max = CatalogCodes.MAX_LENGTH) @Pattern(regexp = CatalogCodes.REGEX)
            String code,

            @NotNull @Valid LocalizedText names,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder) {}

    public record ProductChanges(
            @NotNull UUID categoryId,
            @NotNull @Valid LocalizedText names,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder,
            @NotNull Long version) {}

    /** {@code kgFactor} absent : unité sans conversion fiable vers le kg. Immuable ensuite. */
    public record NewUnit(
            @NotNull @Size(max = CatalogCodes.UNIT_MAX_LENGTH) @Pattern(regexp = CatalogCodes.REGEX)
            String code,

            @NotNull @Valid LocalizedText names,
            @Pattern(regexp = KG_FACTOR_REGEX) String kgFactor,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder) {}

    /** Libellés et ordre seulement : le facteur de conversion ne change pas. */
    public record UnitChanges(
            @NotNull @Valid LocalizedText names,
            @NotNull @Min(0) @Max(SORT_ORDER_MAX) Integer sortOrder,
            @NotNull Long version) {}
}
