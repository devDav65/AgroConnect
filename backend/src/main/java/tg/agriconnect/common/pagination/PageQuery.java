package tg.agriconnect.common.pagination;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;

/**
 * Paramètres de pagination {@code ?page=&size=&sort=} (CLAUDE.md §4.3), à recevoir avec {@code
 * @Valid @ParameterObject}. {@code sort} : {@code champ} ou {@code champ,asc|desc}, limité aux
 * champs autorisés par l'endpoint (jamais un nom de colonne venant du client).
 */
public record PageQuery(
        @Schema(description = "Numéro de page (à partir de 0)", defaultValue = "0") @Min(0) @Max(10_000)
        Integer page,

        @Schema(description = "Taille de page (100 au plus)", defaultValue = "20") @Min(1) @Max(MAX_SIZE)
        Integer size,

        @Schema(description = "Tri : champ ou champ,asc|desc", example = "createdAt,desc")
        @Pattern(regexp = "^[a-zA-Z]{1,40}(,(asc|desc))?$")
        String sort) {

    public static final int MAX_SIZE = 100;
    public static final int DEFAULT_SIZE = 20;

    public PageQuery {
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
    }

    public static PageQuery first(int size) {
        return new PageQuery(0, size, null);
    }

    public long offset() {
        return (long) page * size;
    }

    /**
     * Tri demandé, traduit par {@code allowed} (champ de l'API → propriété ou colonne), ou {@code
     * defaultSort} si aucun tri n'est demandé. Un champ non autorisé → {@code 400 VALIDATION_FAILED}.
     */
    public Sort sortOr(Map<String, String> allowed, Sort defaultSort) {
        if (sort == null || sort.isBlank()) {
            return defaultSort;
        }
        String[] parts = sort.split(",");
        String property = allowed.get(parts[0]);
        if (property == null) {
            throw new BusinessException(
                    CommonErrorCode.VALIDATION_FAILED,
                    "Tri non autorisé",
                    Map.of(
                            "sort",
                            parts[0],
                            "allowed",
                            allowed.keySet().stream().sorted().toList()));
        }
        Sort.Direction direction =
                parts.length > 1 && parts[1].equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(direction, property);
    }

    public Pageable toPageable(Map<String, String> allowedSorts, Sort defaultSort) {
        return PageRequest.of(page, size, sortOr(allowedSorts, defaultSort));
    }
}
