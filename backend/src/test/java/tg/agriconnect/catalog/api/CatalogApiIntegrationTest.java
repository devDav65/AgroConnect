package tg.agriconnect.catalog.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lecture publique des référentiels : contenu initial (CLAUDE.md §9), cache et ETag. */
@IntegrationTest
class CatalogApiIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    private JsonNode catalog() {
        MvcTestResult result = mvc.get().uri("/api/v1/catalog").exchange();
        assertThat(result).hasStatusOk();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static List<String> codes(JsonNode items) {
        List<String> codes = new ArrayList<>();
        items.forEach(item -> codes.add(item.get("code").asString()));
        return codes;
    }

    private static JsonNode byCode(JsonNode items, String code) {
        for (JsonNode item : items) {
            if (item.get("code").asString().equals(code)) {
                return item;
            }
        }
        throw new AssertionError(code + " absent");
    }

    @Test
    void isPublicAndContainsTheInitialReferenceData() {
        JsonNode catalog = catalog();

        assertThat(codes(catalog.get("regions")))
                .containsExactly("MARITIME", "PLATEAUX", "CENTRALE", "KARA", "SAVANES");
        JsonNode maritime = byCode(catalog.get("regions"), "MARITIME").get("names");
        assertThat(maritime.get("fr").asString()).isEqualTo("Maritime");
        // Aucune traduction inventée : éwé et kabiyè absents.
        assertThat(maritime.get("ee").isNull()).isTrue();
        assertThat(maritime.get("kbp").isNull()).isTrue();

        JsonNode units = catalog.get("units");
        assertThat(codes(units)).contains("KG", "TONNE", "BAG_50KG", "BAG_100KG", "BASIN", "HEAP", "PIECE", "LITRE");
        assertThat(byCode(units, "KG").get("kgFactor").asString()).isEqualTo("1.000");
        assertThat(byCode(units, "BAG_50KG").get("kgFactor").asString()).isEqualTo("50.000");
        assertThat(byCode(units, "TONNE").get("kgFactor").asString()).isEqualTo("1000.000");
        assertThat(byCode(units, "BASIN").get("kgFactor").isNull()).isTrue();
        assertThat(byCode(units, "LITRE").get("kgFactor").isNull()).isTrue();

        JsonNode categories = catalog.get("categories");
        assertThat(codes(categories))
                .contains(
                        "CEREALS",
                        "LEGUMES_OILSEEDS",
                        "ROOTS_TUBERS",
                        "CASH_CROPS",
                        "FRUITS",
                        "VEGETABLES",
                        "PROCESSED");
        JsonNode cereals = byCode(categories, "CEREALS");
        assertThat(cereals.get("names").get("fr").asString()).isEqualTo("Céréales");
        assertThat(codes(cereals.get("products"))).startsWith("MAIZE", "SORGHUM", "MILLET", "RICE", "FONIO");
        assertThat(byCode(cereals.get("products"), "MAIZE")
                        .get("names")
                        .get("fr")
                        .asString())
                .isEqualTo("Maïs");
        assertThat(byCode(categories, "PROCESSED").get("products").size()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void canBeCachedAndRevalidatedWithItsEtag() {
        MvcTestResult first = mvc.get().uri("/api/v1/catalog").exchange();
        assertThat(first).hasStatusOk();
        String etag = first.getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(etag).isNotBlank();
        assertThat(first.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
                .contains("max-age=300")
                .contains("public");

        MvcTestResult revalidated = mvc.get()
                .uri("/api/v1/catalog")
                .header(HttpHeaders.IF_NONE_MATCH, etag)
                .exchange();
        assertThat(revalidated).hasStatus(304);
        assertThat(revalidated.getResponse().getContentAsByteArray()).isEmpty();
    }

    @Test
    void anInvalidTokenIsStillRejected() {
        assertThat(mvc.get()
                        .uri("/api/v1/catalog")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
                        .exchange())
                .hasStatus(401);
    }
}
