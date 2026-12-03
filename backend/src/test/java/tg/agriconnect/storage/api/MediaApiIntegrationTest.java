package tg.agriconnect.storage.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.UserApiTestSupport;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.storage.TestImages;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Envoi de photos de bout en bout sur SeaweedFS (Testcontainers) : URL pré-signée réelle. */
@IntegrationTest
class MediaApiIntegrationTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UserRepository users;

    UserApiTestSupport api;
    String producer;
    final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        api = new UserApiTestSupport(mvc, json, jwtEncoder, users);
        producer = api.tokenFor(RoleCode.PRODUCER);
    }

    private JsonNode startUpload(String token, String contentType, long size) {
        MvcTestResult result = api.call(
                HttpMethod.POST, "/api/v1/media/uploads", Map.of("contentType", contentType, "sizeBytes", size), token);
        assertThat(result).hasStatus(201);
        return api.body(result);
    }

    private int put(JsonNode upload, byte[] content, String contentType) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(upload.get("uploadUrl").asString()))
                .header("Content-Type", contentType)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private byte[] download(String url) throws Exception {
        HttpResponse<byte[]> response =
                http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private MvcTestResult confirm(String token, String mediaId) {
        return api.call(HttpMethod.POST, "/api/v1/media/" + mediaId + "/confirmation", null, token);
    }

    @Test
    void uploadsConfirmsAndServesAPhotoWithoutExif() throws Exception {
        byte[] photo = TestImages.jpegWithExif(1600, 1200, 1);
        JsonNode upload = startUpload(producer, "image/jpeg", photo.length);
        assertThat(upload.get("method").asString()).isEqualTo("PUT");
        assertThat(upload.get("headers").get("Content-Type").asString()).isEqualTo("image/jpeg");

        assertThat(put(upload, photo, "image/jpeg")).isEqualTo(200);
        MvcTestResult confirmed = confirm(producer, upload.get("mediaId").asString());
        assertThat(confirmed).hasStatusOk();
        JsonNode media = api.body(confirmed);
        assertThat(media.get("status").asString()).isEqualTo("READY");
        assertThat(media.get("width").asInt()).isEqualTo(1280);
        assertThat(media.get("height").asInt()).isEqualTo(960);

        byte[] display = download(media.get("displayUrl").asString());
        assertThat(TestImages.contains(display, TestImages.GPS_MARKER)).isFalse();
        assertThat(TestImages.contains(display, "Exif")).isFalse();
        assertThat(download(media.get("thumbnailUrl").asString())).isNotEmpty();

        // Confirmation rejouée (réseau coupé avant la réponse) : même résultat.
        assertThat(confirm(producer, upload.get("mediaId").asString())).hasStatusOk();
    }

    @Test
    void theBucketIsPrivate() throws Exception {
        byte[] photo = TestImages.jpeg(100, 100);
        JsonNode upload = startUpload(producer, "image/jpeg", photo.length);
        put(upload, photo, "image/jpeg");
        JsonNode media = api.body(confirm(producer, upload.get("mediaId").asString()));
        URI signed = URI.create(media.get("displayUrl").asString());
        URI unsigned = new URI(signed.getScheme(), signed.getAuthority(), signed.getPath(), null, null);
        int status = http.send(HttpRequest.newBuilder(unsigned).build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
        assertThat(status).isEqualTo(403);
    }

    @Test
    void rejectsAFileWhoseRealTypeIsNotAnImage() throws Exception {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes();
        JsonNode upload = startUpload(producer, "image/jpeg", html.length);
        put(upload, html, "image/jpeg");
        MvcTestResult result = confirm(producer, upload.get("mediaId").asString());
        assertThat(result).hasStatus(400);
        assertThat(api.body(result).get("code").asString()).isEqualTo("MEDIA_TYPE_NOT_ALLOWED");
    }

    @Test
    void theSignedUploadOnlyAcceptsTheDeclaredSizeAndType() throws Exception {
        byte[] photo = TestImages.jpeg(100, 100);
        JsonNode upload = startUpload(producer, "image/jpeg", photo.length);
        byte[] bigger = java.util.Arrays.copyOf(photo, photo.length + 1000);
        assertThat(put(upload, bigger, "image/jpeg")).isGreaterThanOrEqualTo(400);
        assertThat(put(upload, photo, "image/png")).isGreaterThanOrEqualTo(400);
    }

    @Test
    void confirmingBeforeUploadingIsAConflict() {
        JsonNode upload = startUpload(producer, "image/png", 1000);
        MvcTestResult result = confirm(producer, upload.get("mediaId").asString());
        assertThat(result).hasStatus(409);
        assertThat(api.body(result).get("code").asString()).isEqualTo("MEDIA_NOT_UPLOADED");
    }

    @Test
    void validatesTheDeclaredTypeAndSize() {
        MvcTestResult gif = api.call(
                HttpMethod.POST,
                "/api/v1/media/uploads",
                Map.of("contentType", "image/gif", "sizeBytes", 1000),
                producer);
        assertThat(gif).hasStatus(400);
        assertThat(api.body(gif).get("code").asString()).isEqualTo("MEDIA_TYPE_NOT_ALLOWED");

        MvcTestResult huge = api.call(
                HttpMethod.POST,
                "/api/v1/media/uploads",
                Map.of("contentType", "image/jpeg", "sizeBytes", 9L * 1024 * 1024),
                producer);
        assertThat(api.body(huge).get("code").asString()).isEqualTo("MEDIA_TOO_LARGE");
    }

    @Test
    void anotherUsersPhotoLooksMissing() throws Exception {
        byte[] photo = TestImages.jpeg(100, 100);
        JsonNode upload = startUpload(producer, "image/jpeg", photo.length);
        put(upload, photo, "image/jpeg");
        String other = api.tokenFor(RoleCode.PRODUCER);

        MvcTestResult result = confirm(other, upload.get("mediaId").asString());
        assertThat(result).hasStatus(404);
        assertThat(api.body(result).get("code").asString()).isEqualTo("MEDIA_NOT_FOUND");
        assertThat(api.get("/api/v1/media/" + upload.get("mediaId").asString(), other))
                .hasStatus(404);
        assertThat(api.get("/api/v1/media/" + UUID.randomUUID(), producer)).hasStatus(404);
    }

    @Test
    void onlyProducersCanUploadForNow() {
        Map<String, Object> body = Map.of("contentType", "image/jpeg", "sizeBytes", 1000);
        assertThat(api.call(HttpMethod.POST, "/api/v1/media/uploads", body, api.tokenFor(RoleCode.BUYER)))
                .hasStatus(403);
        assertThat(api.call(HttpMethod.POST, "/api/v1/media/uploads", body, null))
                .hasStatus(401);
    }
}
