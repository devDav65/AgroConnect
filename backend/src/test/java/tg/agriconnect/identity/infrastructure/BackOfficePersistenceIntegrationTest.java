package tg.agriconnect.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.AdminBackupCode;
import tg.agriconnect.identity.domain.AdminMfa;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.SessionType;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.domain.UserStatusChange;

/** Tables du back-office (V6) et référentiel des permissions admin (V7). */
@IntegrationTest
class BackOfficePersistenceIntegrationTest {

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    UserRepository users;

    @Autowired
    UserCredentialRepository credentials;

    @Autowired
    UserSessionRepository sessions;

    @Autowired
    AdminMfaRepository mfas;

    @Autowired
    AdminBackupCodeRepository backupCodes;

    @Autowired
    UserStatusChangeRepository statusChanges;

    @Autowired
    RolePermissionRepository rolePermissions;

    @Autowired
    JdbcTemplate jdbc;

    private User newAdmin() {
        String phone = "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        return users.saveAndFlush(User.createInternal(phone, "Afi", RoleCode.ADMIN, null, NOW));
    }

    @Test
    void adminSessionTemporaryPasswordAndMfaArePersisted() {
        User admin = newAdmin();
        credentials.saveAndFlush(UserCredential.temporary(admin.getId(), "hash", NOW));
        UserSession session =
                sessions.saveAndFlush(UserSession.openAdmin(admin.getId(), "Firefox", null, Duration.ofHours(8), NOW));
        mfas.saveAndFlush(new AdminMfa(admin.getId(), new byte[] {9, 8, 7}, 42, NOW));
        backupCodes.saveAndFlush(new AdminBackupCode(admin.getId(), "h1"));
        AdminBackupCode used = new AdminBackupCode(admin.getId(), "h2");
        used.markUsed(NOW);
        backupCodes.saveAndFlush(used);

        assertThat(credentials.findByUserId(admin.getId()).orElseThrow().isMustChangePassword())
                .isTrue();
        UserSession reloaded = sessions.findById(session.getId()).orElseThrow();
        assertThat(reloaded.getSessionType()).isEqualTo(SessionType.ADMIN);
        assertThat(reloaded.getAbsoluteExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
        AdminMfa mfa = mfas.findByUserId(admin.getId()).orElseThrow();
        assertThat(mfa.getSecretCiphertext()).containsExactly(9, 8, 7);
        assertThat(mfa.getLastUsedStep()).isEqualTo(42);
        assertThat(backupCodes.countByUserIdAndUsedAtIsNull(admin.getId())).isEqualTo(1);
        assertThatThrownBy(() -> mfas.saveAndFlush(new AdminMfa(admin.getId(), new byte[] {1}, 1, NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void statusHistoryIsOrderedNewestFirstAndRequiresAReason() {
        User user = users.saveAndFlush(User.selfRegister(
                "+228" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000),
                "Kossi",
                Set.of(RoleCode.PRODUCER),
                NOW));
        User admin = newAdmin();
        statusChanges.saveAndFlush(new UserStatusChange(
                user.getId(), AccountStatus.ACTIVE, AccountStatus.SUSPENDED, "Fraude", admin.getId(), NOW));
        statusChanges.saveAndFlush(new UserStatusChange(
                user.getId(),
                AccountStatus.SUSPENDED,
                AccountStatus.ACTIVE,
                "Erreur levée",
                admin.getId(),
                NOW.plusSeconds(60)));

        assertThat(statusChanges.findTop20ByUserIdOrderByChangedAtDesc(user.getId()))
                .extracting(UserStatusChange::getReason)
                .containsExactly("Erreur levée", "Fraude");
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO user_status_history (id, user_id, from_status, to_status, reason, changed_at,"
                                + " created_at, updated_at, version) VALUES (?, ?, 'ACTIVE', 'SUSPENDED', ' ',"
                                + " now(), now(), now(), 0)",
                        UUID.randomUUID(),
                        user.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void internalRolesHaveTheBackOfficePermissions() {
        var permissions = rolePermissions.findAll();

        assertThat(permissions.get(RoleCode.SUPER_ADMIN))
                .containsExactlyInAnyOrder(
                        "dashboard:read",
                        "user:read",
                        "user:suspend",
                        "user:manage-roles",
                        "audit:read",
                        "admin-user:manage",
                        "catalog:manage",
                        "verification:review",
                        "report:review",
                        "dispute:manage");
        assertThat(permissions.get(RoleCode.ADMIN))
                .containsExactlyInAnyOrder(
                        "dashboard:read",
                        "user:read",
                        "user:suspend",
                        "user:manage-roles",
                        "audit:read",
                        "catalog:manage",
                        "verification:review",
                        "report:review",
                        "dispute:manage");
        assertThat(permissions.get(RoleCode.MODERATOR))
                .containsExactlyInAnyOrder(
                        "dashboard:read", "user:read", "user:suspend", "verification:review", "report:review");
        assertThat(permissions.get(RoleCode.SUPPORT))
                .containsExactlyInAnyOrder("dashboard:read", "user:read", "dispute:manage");
        assertThat(permissions.get(RoleCode.PRODUCER)).doesNotContain("user:read", "dashboard:read", "catalog:manage");
    }
}
