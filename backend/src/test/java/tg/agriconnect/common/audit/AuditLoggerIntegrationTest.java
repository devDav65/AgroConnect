package tg.agriconnect.common.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tg.agriconnect.IntegrationTest;

@IntegrationTest
class AuditLoggerIntegrationTest {

    enum TestAction implements AuditAction {
        TEST_ACTION;

        @Override
        public String code() {
            return name();
        }
    }

    @Autowired
    AuditLogger auditLogger;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactionTemplate;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsWhoWhatWhenIpAndStates() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("196.168.1.20");
        request.addHeader("User-Agent", "AgriConnect/1.0 " + "x".repeat(600));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        UUID id = auditLogger.record(AuditEntry.of(TestAction.TEST_ACTION)
                .actor(actor)
                .target("USER", target)
                .before(Map.of("status", "ACTIVE"))
                .after(Map.of("status", "SUSPENDED")));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT actor_id, action, target_type, target_id, host(ip_address) AS ip, user_agent,"
                        + " before_state->>'status' AS before, after_state->>'status' AS after, occurred_at"
                        + " FROM audit_logs WHERE id = ?",
                id);
        assertThat(row)
                .containsEntry("actor_id", actor)
                .containsEntry("action", "TEST_ACTION")
                .containsEntry("target_type", "USER")
                .containsEntry("target_id", target)
                .containsEntry("ip", "196.168.1.20")
                .containsEntry("before", "ACTIVE")
                .containsEntry("after", "SUSPENDED");
        assertThat((String) row.get("user_agent")).hasSize(AuditLogger.USER_AGENT_MAX_LENGTH);
        assertThat(row.get("occurred_at")).isNotNull();
    }

    @Test
    void actorDefaultsToAuthenticatedUserAndEntryOutlivesCallerRollback() {
        UUID user = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(user.toString(), null, "X"));

        UUID id = transactionTemplate.execute(status -> {
            UUID recorded = auditLogger.record(AuditEntry.of(TestAction.TEST_ACTION));
            status.setRollbackOnly(); // ex. connexion refusée : l'appelant annule, l'audit reste
            return recorded;
        });

        assertThat(jdbc.queryForObject("SELECT actor_id FROM audit_logs WHERE id = ?", UUID.class, id))
                .isEqualTo(user);
    }

    @Test
    void anonymousActionOutsideHttpRequestHasNoActorNorIp() {
        // Le contexte de test attache une requête simulée au thread : on la retire (ex. tâche planifiée).
        RequestContextHolder.resetRequestAttributes();

        UUID id = auditLogger.record(AuditEntry.of(TestAction.TEST_ACTION));

        Map<String, Object> row =
                jdbc.queryForMap("SELECT actor_id, ip_address, user_agent FROM audit_logs WHERE id = ?", id);
        assertThat(row.values()).containsOnlyNulls();
    }
}
