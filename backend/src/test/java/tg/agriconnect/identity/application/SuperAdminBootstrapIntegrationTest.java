package tg.agriconnect.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;

@IntegrationTest
class SuperAdminBootstrapIntegrationTest {

    private static final String ADMIN_PASSWORD = "tres-long-secret-admin-2026"; // gitleaks:allow
    private static final String OTHER_PASSWORD = "autre-secret-admin-2027"; // gitleaks:allow

    @Autowired
    SuperAdminBootstrap bootstrap;

    @Autowired
    UserRepository users;

    @Autowired
    UserCredentialRepository credentials;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    AuthService authService;

    @Autowired
    JdbcTemplate jdbc;

    private static String randomPhone() {
        return "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    @Test
    void createsTheSuperAdminOnceAndNeverOverwritesItsPassword() {
        String phone = randomPhone();

        assertThat(bootstrap.ensureSuperAdmin(phone, ADMIN_PASSWORD, "Super-administrateur"))
                .isEqualTo(SuperAdminBootstrap.Outcome.CREATED);
        assertThat(bootstrap.ensureSuperAdmin(" " + phone + " ", OTHER_PASSWORD, "Autre"))
                .isEqualTo(SuperAdminBootstrap.Outcome.ALREADY_EXISTS);

        User admin = users.findByPhoneE164(phone).orElseThrow();
        assertThat(admin.roleCodes()).containsExactly(RoleCode.SUPER_ADMIN);
        assertThat(admin.isInternal()).isTrue();
        assertThat(admin.getPhoneVerifiedAt()).isNull();
        assertThat(admin.getDisplayName()).isEqualTo("Super-administrateur");
        String hash = credentials.findByUserId(admin.getId()).orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("$argon2id$");
        assertThat(passwordEncoder.matches(ADMIN_PASSWORD, hash)).isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM audit_logs WHERE action = 'SUPER_ADMIN_BOOTSTRAPPED' AND target_id = ?",
                        Integer.class,
                        admin.getId()))
                .isOne();
    }

    @Test
    void theSuperAdminCannotUseTheUserLogin() {
        String phone = randomPhone();
        bootstrap.ensureSuperAdmin(phone, ADMIN_PASSWORD, "Super-administrateur");

        assertThatThrownBy(() -> authService.login(phone, ADMIN_PASSWORD, null, null, new ClientInfo(null, null)))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(IdentityErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    void neverElevatesAnExistingNonAdminAccount() {
        String phone = randomPhone();
        users.saveAndFlush(User.selfRegister(phone, "Kafui", Set.of(RoleCode.BUYER), Instant.now()));

        assertThatThrownBy(() -> bootstrap.ensureSuperAdmin(phone, ADMIN_PASSWORD, "Super-administrateur"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("refus de l'élever");
        assertThat(users.findByPhoneE164(phone).orElseThrow().roleCodes()).containsExactly(RoleCode.BUYER);
    }

    @Test
    void emptyPhoneSkipsAndInvalidConfigurationFailsFast() {
        assertThat(bootstrap.ensureSuperAdmin("", "", "x")).isEqualTo(SuperAdminBootstrap.Outcome.SKIPPED);
        assertThat(bootstrap.ensureSuperAdmin(null, null, "x")).isEqualTo(SuperAdminBootstrap.Outcome.SKIPPED);

        assertThatThrownBy(() -> bootstrap.ensureSuperAdmin("90123456", ADMIN_PASSWORD, "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("+228XXXXXXXX");
        assertThatThrownBy(() -> bootstrap.ensureSuperAdmin(randomPhone(), " ", "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD est requis");
        assertThatThrownBy(() -> bootstrap.ensureSuperAdmin(randomPhone(), "password", "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TOO_COMMON")
                .hasMessageNotContaining("password");
    }
}
