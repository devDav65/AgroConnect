package tg.agriconnect.common.audit;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.common.security.CurrentActor;
import tools.jackson.databind.json.JsonMapper;

/**
 * Écrit dans {@code audit_logs}. L'IP et le user-agent sont pris dans la requête HTTP courante
 * (l'IP tient compte de {@code X-Forwarded-For} en prod, via {@code forward-headers-strategy}).
 *
 * <p>Chaque écriture a sa propre transaction ({@code REQUIRES_NEW}) : un échec (ex. connexion
 * refusée, qui lève une exception) reste journalisé même si la transaction de l'appelant est
 * annulée. Conséquence : journaliser un succès seulement une fois l'action réellement faite.
 */
@Service
public class AuditLogger {

    static final int USER_AGENT_MAX_LENGTH = 512;

    private final JdbcClient jdbc;
    private final JsonMapper jsonMapper;

    AuditLogger(JdbcClient jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID record(AuditEntry entry) {
        UUID id = UuidV7.randomUuid();
        UUID actor =
                entry.actorId() != null ? entry.actorId() : CurrentActor.id().orElse(null);
        HttpServletRequest request = currentRequest();
        jdbc.sql("""
                        INSERT INTO audit_logs (id, occurred_at, actor_id, action, target_type, target_id,
                                                ip_address, user_agent, before_state, after_state)
                        VALUES (:id, :occurredAt, :actor, :action, :targetType, :targetId,
                                CAST(:ip AS inet), :userAgent, CAST(:before AS jsonb), CAST(:after AS jsonb))
                        """)
                .param("id", id)
                .param("occurredAt", Timestamp.from(Instant.now()))
                .param("actor", actor)
                .param("action", entry.action().code())
                .param("targetType", entry.targetType())
                .param("targetId", entry.targetId())
                .param("ip", request != null ? request.getRemoteAddr() : null)
                .param("userAgent", request != null ? truncate(request.getHeader("User-Agent")) : null)
                .param("before", toJson(entry.before()))
                .param("after", toJson(entry.after()))
                .update();
        return id;
    }

    private String toJson(Map<String, Object> state) {
        return state == null ? null : jsonMapper.writeValueAsString(state);
    }

    private static String truncate(String value) {
        return value == null || value.length() <= USER_AGENT_MAX_LENGTH
                ? value
                : value.substring(0, USER_AGENT_MAX_LENGTH);
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}
