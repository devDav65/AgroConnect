package tg.agriconnect.identity.application;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import tg.agriconnect.common.crypto.Hashes;
import tg.agriconnect.common.security.CurrentActor;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserSession;

/** Émission des access tokens (JWT HS256) et génération des refresh tokens opaques (ADR 0003). */
@Service
public class TokenService {

    /** Claim portant l'identifiant de la session (appareil). */
    public static final String SESSION_CLAIM = CurrentActor.SESSION_CLAIM;

    /** Claim portant les codes de rôle de l'utilisateur. */
    public static final String ROLES_CLAIM = "roles";

    private static final int REFRESH_TOKEN_BYTES = 32;

    record IssuedToken(String value, Instant expiresAt) {}

    /** {@code hash} : empreinte SHA-256 hexadécimale, seule stockée en base. */
    record NewRefreshToken(String value, String hash, Instant expiresAt) {}

    private final JwtEncoder jwtEncoder;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();

    TokenService(JwtEncoder jwtEncoder, AuthProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
    }

    /** Access token d'une session : audience et durée selon son type (utilisateur ou back-office). */
    IssuedToken issueAccessToken(User user, UserSession session, Instant now) {
        return session.isAdmin()
                ? issue(user, session.getId(), properties.adminAudience(), properties.adminAccessTokenTtl(), now)
                : issue(user, session.getId(), properties.audience(), properties.accessTokenTtl(), now);
    }

    private IssuedToken issue(User user, UUID sessionId, String audience, Duration ttl, Instant now) {
        Instant expiresAt = now.plus(ttl);
        JwsHeader header =
                JwsHeader.with(MacAlgorithm.HS256).keyId(properties.jwtKeyId()).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .audience(List.of(audience))
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(SESSION_CLAIM, sessionId.toString())
                .claim(
                        ROLES_CLAIM,
                        user.roleCodes().stream().map(Enum::name).sorted().toList())
                .build();
        String value =
                jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(value, expiresAt);
    }

    NewRefreshToken newRefreshToken(Instant now) {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        random.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new NewRefreshToken(value, Hashes.sha256Hex(value), now.plus(properties.refreshTokenTtl()));
    }
}
