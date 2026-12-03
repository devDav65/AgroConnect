package tg.agriconnect.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.UserApiTestSupport;
import tools.jackson.databind.JsonNode;

/** Photo prête pour les tests d'autres modules : envoi réel sur SeaweedFS puis confirmation. */
public final class PhotoUploads {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private PhotoUploads() {}

    public static UUID readyPhoto(UserApiTestSupport api, String token) {
        byte[] photo = TestImages.jpeg(200, 150);
        MvcTestResult started = api.call(
                HttpMethod.POST,
                "/api/v1/media/uploads",
                Map.of("contentType", "image/jpeg", "sizeBytes", photo.length),
                token);
        assertThat(started).hasStatus(201);
        JsonNode upload = api.body(started);
        try {
            HttpResponse<Void> put = HTTP.send(
                    HttpRequest.newBuilder(URI.create(upload.get("uploadUrl").asString()))
                            .header("Content-Type", "image/jpeg")
                            .PUT(HttpRequest.BodyPublishers.ofByteArray(photo))
                            .build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(put.statusCode()).isEqualTo(200);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        String id = upload.get("mediaId").asString();
        assertThat(api.call(HttpMethod.POST, "/api/v1/media/" + id + "/confirmation", null, token))
                .hasStatusOk();
        return UUID.fromString(id);
    }
}
