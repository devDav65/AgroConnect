package tg.agriconnect.catalog.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.catalog.application.CatalogReader;
import tg.agriconnect.catalog.application.PublicCatalog;

/** Référentiels publics : une seule requête, mise en cache et revalidée par ETag (réseau 2G/3G). */
@RestController
@Tag(name = "Référentiels", description = "Régions, unités, catégories et produits actifs")
class CatalogController {

    static final String PATH = "/api/v1/catalog";

    /** Les clients réutilisent leur copie 5 min, puis la revalident (304 si rien n'a changé). */
    static final Duration MAX_AGE = Duration.ofMinutes(5);

    private final CatalogReader reader;

    CatalogController(CatalogReader reader) {
        this.reader = reader;
    }

    @GetMapping(PATH)
    @Operation(
            summary = "Référentiels actifs",
            description = "Sans authentification. En-tête ETag : renvoyer If-None-Match pour obtenir 304 quand rien "
                    + "n'a changé. Libellés en français, éwé et kabiyè (null si non traduit : afficher le français).")
    ResponseEntity<PublicCatalog> catalog() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(MAX_AGE).cachePublic())
                .body(reader.activeCatalog());
    }
}
