package tg.agriconnect.identity.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tg.agriconnect.RecordingSmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Appels de l'API d'authentification pour les tests (comme le ferait un client). */
final class AuthApiTestSupport {

    // Mots de passe fictifs des tests (pas des secrets) : exemptés ligne par ligne de gitleaks.
    static final String STRONG_PASSWORD = "igname-de-kara-2026"; // gitleaks:allow
    static final String CHANGED_PASSWORD = "manioc-de-tsevie-2027"; // gitleaks:allow
    static final String RESET_PASSWORD = "sorgho-de-dapaong-2027"; // gitleaks:allow

    private final MockMvcTester mvc;
    private final JsonMapper json;
    private final RecordingSmsSender sms;
    /** IP propre à chaque instance : les limites par IP des autres tests ne s'appliquent pas. */
    private final String clientIp = "198.18." + ThreadLocalRandom.current().nextInt(0, 256) + "."
            + ThreadLocalRandom.current().nextInt(1, 255);

    AuthApiTestSupport(MockMvcTester mvc, JsonMapper json, RecordingSmsSender sms) {
        this.mvc = mvc;
        this.json = json;
        this.sms = sms;
    }

    static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    RequestPostProcessor fromClient() {
        return request -> {
            request.setRemoteAddr(clientIp);
            request.addHeader(HttpHeaders.USER_AGENT, "AgriConnectTest/1.0");
            return request;
        };
    }

    MvcTestResult post(String path, Map<String, ?> body) {
        return mvc.post()
                .uri(path)
                .with(fromClient())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))
                .exchange();
    }

    MvcTestResult post(String path, Map<String, ?> body, String accessToken) {
        return mvc.post()
                .uri(path)
                .with(fromClient())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))
                .exchange();
    }

    /** Requête authentifiée quelconque ({@code body} {@code null} = sans corps). */
    MvcTestResult call(HttpMethod method, String path, Map<String, ?> body, String accessToken) {
        var request = mvc.method(method).uri(path).with(fromClient());
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (body != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return request.exchange();
    }

    String requestOtp(String phone, String purpose) {
        assertThat(post("/api/v1/auth/otp", Map.of("phone", phone, "purpose", purpose)))
                .hasStatus(202);
        return sms.lastOtpFor(phone).orElseThrow();
    }

    String requestSignupOtp(String phone) {
        assertThat(post("/api/v1/auth/otp", Map.of("phone", phone, "purpose", "SIGNUP")))
                .hasStatus(202);
        return sms.lastOtpFor(phone).orElseThrow();
    }

    Map<String, Object> registerBody(String phone, String otp, String password, List<String> roles) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("phone", phone);
        body.put("otp", otp);
        body.put("password", password);
        body.put("displayName", "Akossiwa Agbeko");
        body.put("roles", roles);
        body.put("acceptTerms", true);
        body.put("deviceName", "Tecno Spark 10");
        return body;
    }

    /** Inscription complète (OTP + register) ; renvoie la réponse JSON des jetons. */
    JsonNode register(String phone) {
        String otp = requestSignupOtp(phone);
        MvcTestResult result =
                post("/api/v1/auth/register", registerBody(phone, otp, STRONG_PASSWORD, List.of("PRODUCER")));
        assertThat(result).hasStatus(201);
        return body(result);
    }

    JsonNode login(String phone, String password) {
        MvcTestResult result =
                post("/api/v1/auth/login", Map.of("phone", phone, "password", password, "deviceName", "Itel A70"));
        assertThat(result).hasStatusOk();
        return body(result);
    }

    /** Connexion avec un identifiant d'appareil (ADR 0004). */
    JsonNode loginOnDevice(String phone, String password, java.util.UUID deviceId) {
        MvcTestResult result = post(
                "/api/v1/auth/login", Map.of("phone", phone, "password", password, "deviceId", deviceId.toString()));
        assertThat(result).hasStatusOk();
        return body(result);
    }

    JsonNode body(MvcTestResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
