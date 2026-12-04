package tg.agriconnect.storage.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import tg.agriconnect.IntegrationTest;

/**
 * Règle CORS du bucket des pièces d'identité (lot 10c) : seul le web configuré peut y envoyer un
 * fichier depuis le navigateur, et seulement par PUT.
 */
@IntegrationTest
class PrivateBucketCorsIntegrationTest {

    @Value("${app.storage.endpoint}")
    String endpoint;

    @Value("${app.storage.private-bucket}")
    String privateBucket;

    final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<Void> preflight(String origin, String method) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint + "/" + privateBucket + "/uploads/x.jpg"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", origin)
                .header("Access-Control-Request-Method", method)
                .header("Access-Control-Request-Headers", "content-type")
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void allowsAPutFromTheWebOrigin() throws Exception {
        HttpResponse<Void> response = preflight("http://localhost:3000", "PUT");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:3000");
        assertThat(response.headers().firstValue("Access-Control-Allow-Methods"))
                .contains("PUT");
    }

    @Test
    void refusesAnotherOriginOrMethod() throws Exception {
        assertThat(preflight("https://evil.example", "PUT").statusCode()).isEqualTo(403);
        // SeaweedFS répond au préflight GET sans annoncer la méthode : le navigateur refuse.
        HttpResponse<Void> delete = preflight("http://localhost:3000", "DELETE");
        assertThat(delete.headers().firstValue("Access-Control-Allow-Methods")).isEmpty();
    }
}
