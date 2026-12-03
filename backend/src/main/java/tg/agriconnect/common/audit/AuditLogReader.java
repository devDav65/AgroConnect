package tg.agriconnect.common.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lecture filtrée de {@code audit_logs}, du plus récent au plus ancien. Requête paramétrée : seuls
 * des fragments SQL fixes sont assemblés selon les critères présents, jamais une valeur du client.
 */
@Service
public class AuditLogReader {

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper jsonMapper;

    AuditLogReader(JdbcClient jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogRecord> search(AuditLogFilter filter, PageQuery query) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        if (filter.actorId() != null) {
            conditions.add("actor_id = :actorId");
            params.put("actorId", filter.actorId());
        }
        if (filter.action() != null) {
            conditions.add("action = :action");
            params.put("action", filter.action());
        }
        if (filter.targetType() != null) {
            conditions.add("target_type = :targetType");
            params.put("targetType", filter.targetType());
        }
        if (filter.targetId() != null) {
            conditions.add("target_id = :targetId");
            params.put("targetId", filter.targetId());
        }
        if (filter.from() != null) {
            conditions.add("occurred_at >= :from");
            params.put("from", Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            conditions.add("occurred_at < :to");
            params.put("to", Timestamp.from(filter.to()));
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);

        long total = jdbc.sql("SELECT count(*) FROM audit_logs" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<AuditLogRecord> items = jdbc.sql(
                        """
                        SELECT id, occurred_at, actor_id, action, target_type, target_id,
                               host(ip_address) AS ip, user_agent,
                               before_state::text AS before_json, after_state::text AS after_json
                        FROM audit_logs""" + where + " ORDER BY occurred_at DESC, id DESC LIMIT :limit OFFSET :offset")
                .params(params)
                .param("limit", query.size())
                .param("offset", query.offset())
                .query(this::map)
                .list();
        return PageResponse.of(items, query, total);
    }

    private AuditLogRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new AuditLogRecord(
                rs.getObject("id", UUID.class),
                rs.getTimestamp("occurred_at").toInstant(),
                rs.getObject("actor_id", UUID.class),
                rs.getString("action"),
                rs.getString("target_type"),
                rs.getObject("target_id", UUID.class),
                rs.getString("ip"),
                rs.getString("user_agent"),
                json(rs.getString("before_json")),
                json(rs.getString("after_json")));
    }

    private Map<String, Object> json(String value) {
        return value == null ? null : jsonMapper.readValue(value, JSON_OBJECT);
    }
}
