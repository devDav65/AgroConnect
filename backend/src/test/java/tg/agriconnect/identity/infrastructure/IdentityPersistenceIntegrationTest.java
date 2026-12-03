package tg.agriconnect.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.Consent;
import tg.agriconnect.identity.domain.ConsentType;
import tg.agriconnect.identity.domain.RefreshToken;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.SessionRevocationReason;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.domain.UserSession;

/** Mapping JPA ↔ schéma V3 (ddl-auto=validate) et contraintes de la base. */
@IntegrationTest
class IdentityPersistenceIntegrationTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    UserRepository users;

    @Autowired
    UserCredentialRepository credentials;

    @Autowired
    UserSessionRepository sessions;

    @Autowired
    RefreshTokenRepository refreshTokens;

    @Autowired
    ConsentRepository consents;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    private User newUser() {
        return users.saveAndFlush(
                User.selfRegister(randomPhone(), "Afi", Set.of(RoleCode.PRODUCER, RoleCode.BUYER), NOW));
    }

    @Test
    void userWithRolesIsPersistedAndReloaded() {
        User saved = newUser();

        User reloaded = users.findByPhoneE164(saved.getPhoneE164()).orElseThrow();

        assertThat(reloaded.getId()).isEqualTo(saved.getId());
        assertThat(reloaded.roleCodes()).containsExactlyInAnyOrder(RoleCode.PRODUCER, RoleCode.BUYER);
        assertThat(reloaded.getPhoneVerifiedAt()).isEqualTo(NOW);
        assertThat(reloaded.getVersion()).isZero();
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(users.existsByPhoneE164(saved.getPhoneE164())).isTrue();
    }

    @Test
    void createdByIsTheAuthenticatedUser() {
        UUID actor = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(actor.toString(), null, "X"));

        User saved = newUser();

        assertThat(saved.getCreatedBy()).isEqualTo(actor);
    }

    @Test
    void phoneNumberIsUnique() {
        User saved = newUser();

        assertThatThrownBy(() -> users.saveAndFlush(
                        User.selfRegister(saved.getPhoneE164(), "Doublon", Set.of(RoleCode.BUYER), NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void credentialSessionRefreshTokenAndConsentAreLinkedToTheUser() throws Exception {
        User user = newUser();
        credentials.saveAndFlush(new UserCredential(user.getId(), "$argon2id$v=19$m=16384,t=2,p=1$test", NOW));
        UserSession session = sessions.saveAndFlush(UserSession.open(
                user.getId(), null, "Itel A70", "okhttp/4", InetAddress.getByName("196.170.2.3"), NOW));
        String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
        refreshTokens.saveAndFlush(new RefreshToken(session.getId(), hash, NOW.plus(30, ChronoUnit.DAYS)));
        consents.saveAndFlush(new Consent(user.getId(), ConsentType.TERMS_OF_SERVICE, "2026-12", null, NOW));

        assertThat(credentials.findByUserId(user.getId()))
                .get()
                .extracting(UserCredential::getPasswordHash)
                .asString()
                .startsWith("$argon2id$");
        assertThat(sessions.findByIdAndUserId(session.getId(), user.getId()))
                .get()
                .extracting(s -> s.getIpAddress().getHostAddress())
                .isEqualTo("196.170.2.3");
        assertThat(sessions.findByIdAndUserId(session.getId(), UUID.randomUUID()))
                .isEmpty();
        assertThat(refreshTokens.findByTokenHash(hash))
                .get()
                .extracting(RefreshToken::getSessionId)
                .isEqualTo(session.getId());
        assertThat(consents.findByUserId(user.getId()))
                .singleElement()
                .extracting(Consent::getType)
                .isEqualTo(ConsentType.TERMS_OF_SERVICE);
    }

    @Test
    void revokedSessionsAreNotListedAsActive() {
        User user = newUser();
        UserSession active = sessions.saveAndFlush(UserSession.open(user.getId(), null, "A", null, null, NOW));
        UserSession revoked = UserSession.open(user.getId(), null, "B", null, null, NOW);
        revoked.revoke(SessionRevocationReason.LOGOUT, NOW);
        sessions.saveAndFlush(revoked);

        assertThat(sessions.findByUserIdAndRevokedAtIsNullOrderByLastUsedAtDesc(user.getId()))
                .extracting(UserSession::getId)
                .containsExactly(active.getId());
    }

    @Test
    void onlyOneActiveConsentPerType() {
        User user = newUser();
        consents.saveAndFlush(new Consent(user.getId(), ConsentType.TERMS_OF_SERVICE, "2026-12", null, NOW));

        assertThatThrownBy(() -> consents.saveAndFlush(
                        new Consent(user.getId(), ConsentType.TERMS_OF_SERVICE, "2027-01", null, NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownRoleIsRejectedByTheDatabase() {
        User user = newUser();

        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO user_roles (user_id, role_code, granted_at) VALUES (?, 'HACKER', now())",
                        user.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
