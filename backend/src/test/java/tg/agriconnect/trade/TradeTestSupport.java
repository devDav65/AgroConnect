package tg.agriconnect.trade;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.UserApiTestSupport;
import tg.agriconnect.storage.PhotoUploads;

/** Annonces, demandes d'achat et offres pour les tests du module trade. */
public final class TradeTestSupport {

    public static final String NEGOTIATIONS = "/api/v1/negotiations";
    public static final String ORDERS = "/api/v1/orders";

    private final UserApiTestSupport api;

    public TradeTestSupport(UserApiTestSupport api) {
        this.api = api;
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    /** Annonce de maïs publiée (50 sacs de 100 kg à 25 000 FCFA) ; renvoie son identifiant. */
    public String listing(String sellerToken, String quantity) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("productCode", "MAIZE");
        fields.put("quantity", quantity);
        fields.put("unitCode", "BAG_100KG");
        fields.put("priceXof", 25_000);
        fields.put("negotiable", true);
        fields.put("availableFrom", today().toString());
        fields.put("regionCode", "PLATEAUX");
        fields.put("photoIds", List.of(PhotoUploads.readyPhoto(api, sellerToken)));
        MvcTestResult result = api.call(HttpMethod.POST, "/api/v1/listings", Map.of("listing", fields), sellerToken);
        assertThat(result).hasStatus(201);
        return api.body(result).get("id").asString();
    }

    /** Demande ciblée de l'acheteur, acceptée par le vendeur ; renvoie son identifiant. */
    public String acceptedRequest(String listingId, String buyerToken, String sellerToken) {
        MvcTestResult created = api.call(
                HttpMethod.POST,
                "/api/v1/purchase-requests",
                Map.of("request", Map.of("listingId", listingId, "quantity", "20", "unitCode", "BAG_100KG")),
                buyerToken);
        assertThat(created).hasStatus(201);
        String id = api.body(created).get("id").asString();
        assertThat(api.call(HttpMethod.POST, "/api/v1/purchase-requests/" + id + "/accept", null, sellerToken))
                .hasStatusOk();
        return id;
    }

    public static Map<String, Object> offer(String quantity, long unitPriceXof) {
        Map<String, Object> offer = new HashMap<>();
        offer.put("quantity", quantity);
        offer.put("unitPriceXof", unitPriceXof);
        return offer;
    }

    public MvcTestResult open(String requestId, String listingId, Map<String, Object> offer, String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("purchaseRequestId", requestId);
        if (listingId != null) {
            body.put("listingId", listingId);
        }
        body.put("offer", offer);
        return api.call(HttpMethod.POST, NEGOTIATIONS, body, token);
    }

    public MvcTestResult counter(String id, long version, Map<String, Object> offer, String token) {
        return api.call(
                HttpMethod.POST,
                NEGOTIATIONS + "/" + id + "/offers",
                Map.of("offer", offer, "version", version),
                token);
    }

    public String code(MvcTestResult result) {
        return api.body(result).get("code").asString();
    }
}
