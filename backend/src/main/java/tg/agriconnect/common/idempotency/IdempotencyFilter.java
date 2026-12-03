package tg.agriconnect.common.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.PathContainer;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import tg.agriconnect.common.crypto.Hashes;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.error.ErrorCode;
import tg.agriconnect.common.error.ProblemDetails;
import tg.agriconnect.common.security.CurrentActor;
import tools.jackson.databind.json.JsonMapper;

/**
 * Applique {@code Idempotency-Key} sur les endpoints déclarés ({@link IdempotentEndpoint}). Placé
 * après Spring Security : la clé est propre à chaque utilisateur authentifié.
 *
 * <p>Première requête : la clé est réservée dans Redis (24 h) avec l'empreinte du corps, puis la
 * réponse est mémorisée si elle est un succès (2xx). Sinon la réservation est levée et le client
 * peut réessayer. Requête suivante avec la même clé : même corps → réponse d'origine rejouée
 * (en-tête {@code Idempotent-Replayed: true}) ; autre corps → {@code 422}; première requête encore
 * en cours → {@code 409}.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";
    static final Duration TTL = Duration.ofHours(24);
    static final Duration IN_PROGRESS_TTL = Duration.ofMinutes(2);
    static final int MAX_BODY_BYTES = 1024 * 1024;

    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9_-]{1,100}$");

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final List<PathPattern> patterns;

    public IdempotencyFilter(StringRedisTemplate redis, JsonMapper jsonMapper, List<IdempotentEndpoint> endpoints) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
        PathPatternParser parser = PathPatternParser.defaultInstance;
        this.patterns = endpoints.stream()
                .flatMap(endpoint -> endpoint.patterns().stream())
                .map(parser::parse)
                .toList();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod()) || request.getHeader(HEADER) == null) {
            return true;
        }
        PathContainer path = PathContainer.parsePath(
                request.getRequestURI().substring(request.getContextPath().length()));
        return patterns.stream().noneMatch(pattern -> pattern.matches(path));
    }

    /** État mémorisé : {@code body} en Base64, absent tant que la requête est en cours. */
    record Stored(String requestHash, Integer status, String contentType, String body) {

        boolean done() {
            return status != null;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        if (!KEY.matcher(key).matches()) {
            writeProblem(response, IdempotencyErrorCode.IDEMPOTENCY_KEY_INVALID, "Idempotency-Key invalide.");
            return;
        }
        Optional<UUID> actor = CurrentActor.id();
        if (actor.isEmpty()) {
            // Endpoint idempotent sans authentification : la sécurité a déjà refusé ou laissé passer.
            chain.doFilter(request, response);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            writeProblem(response, CommonErrorCode.MALFORMED_REQUEST, "Corps de requête trop volumineux.");
            return;
        }
        CachedBodyRequest cached = new CachedBodyRequest(request, body);
        String requestHash =
                Hashes.sha256Hex(request.getRequestURI() + "\n" + HexFormat.of().formatHex(body));
        String redisKey = "idempotency:" + actor.get() + ":" + Hashes.sha256Hex(key);

        Boolean reserved = redis.opsForValue()
                .setIfAbsent(redisKey, write(new Stored(requestHash, null, null, null)), IN_PROGRESS_TTL);
        if (!Boolean.TRUE.equals(reserved)) {
            String existing = redis.opsForValue().get(redisKey);
            if (existing == null) {
                // Expirée entre-temps : traitée comme une nouvelle requête au prochain essai.
                writeProblem(
                        response, IdempotencyErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS, "Réessayez dans un instant.");
                return;
            }
            Stored stored = jsonMapper.readValue(existing, Stored.class);
            if (!stored.requestHash().equals(requestHash)) {
                writeProblem(
                        response,
                        IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "Cette Idempotency-Key a déjà servi pour une autre requête.");
            } else if (!stored.done()) {
                writeProblem(
                        response,
                        IdempotencyErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS,
                        "La première requête est encore en cours.");
            } else {
                replay(response, stored);
            }
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        boolean stored = false;
        try {
            chain.doFilter(cached, wrapper);
            int status = wrapper.getStatus();
            if (status >= 200 && status < 300) {
                redis.opsForValue()
                        .set(
                                redisKey,
                                write(new Stored(
                                        requestHash,
                                        status,
                                        wrapper.getContentType(),
                                        Base64.getEncoder().encodeToString(wrapper.getContentAsByteArray()))),
                                TTL);
                stored = true;
            }
        } finally {
            if (!stored) {
                redis.delete(redisKey);
            }
            wrapper.copyBodyToResponse();
        }
    }

    private void replay(HttpServletResponse response, Stored stored) throws IOException {
        response.setStatus(stored.status());
        if (stored.contentType() != null) {
            response.setContentType(stored.contentType());
        }
        response.setHeader(REPLAYED_HEADER, "true");
        response.getOutputStream().write(Base64.getDecoder().decode(stored.body()));
    }

    private String write(Stored stored) {
        return jsonMapper.writeValueAsString(stored);
    }

    private void writeProblem(HttpServletResponse response, ErrorCode code, String detail) throws IOException {
        ProblemDetail problem = ProblemDetails.of(code, detail);
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }

    /** Requête dont le corps, déjà lu pour l'empreinte, peut être relu par le contrôleur. */
    static final class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public int read(byte[] buffer, int offset, int length) {
                    return input.read(buffer, offset, length);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
