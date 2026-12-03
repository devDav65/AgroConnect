package tg.agriconnect.common.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;

@IntegrationTest
class AuditLogReaderIntegrationTest {

    enum ReaderTestAction implements AuditAction {
        READER_FIRST,
        READER_SECOND;

        @Override
        public String code() {
            return name();
        }
    }

    @Autowired
    AuditLogger auditLogger;

    @Autowired
    AuditLogReader reader;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void filtersByActorActionTargetAndPeriodNewestFirst() {
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID first = auditLogger.record(AuditEntry.of(ReaderTestAction.READER_FIRST)
                .actor(actor)
                .target("USER", target)
                .after(Map.of("reason", "test")));
        UUID second = auditLogger.record(
                AuditEntry.of(ReaderTestAction.READER_SECOND).actor(actor).target("USER", target));
        auditLogger.record(AuditEntry.of(ReaderTestAction.READER_SECOND).actor(UUID.randomUUID()));
        jdbc.update("UPDATE audit_logs SET occurred_at = occurred_at - interval '2 days' WHERE id = ?", first);

        PageResponse<AuditLogRecord> byActor =
                reader.search(new AuditLogFilter(actor, null, null, null, null, null), new PageQuery(0, 10, null));
        assertThat(byActor.items()).extracting(AuditLogRecord::id).containsExactly(second, first);
        assertThat(byActor.totalElements()).isEqualTo(2);
        assertThat(byActor.items().get(1).after()).containsEntry("reason", "test");

        assertThat(reader.search(
                                new AuditLogFilter(actor, "READER_FIRST", "USER", target, null, null),
                                new PageQuery(0, 10, null))
                        .items())
                .extracting(AuditLogRecord::id)
                .containsExactly(first);

        Instant oneDayAgo = Instant.now().minusSeconds(86_400);
        assertThat(reader.search(
                                new AuditLogFilter(actor, null, null, null, oneDayAgo, null),
                                new PageQuery(0, 10, null))
                        .items())
                .extracting(AuditLogRecord::id)
                .containsExactly(second);
        assertThat(reader.search(
                                new AuditLogFilter(actor, null, null, null, null, oneDayAgo),
                                new PageQuery(0, 10, null))
                        .items())
                .extracting(AuditLogRecord::id)
                .containsExactly(first);
    }

    @Test
    void paginates() {
        UUID actor = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            auditLogger.record(AuditEntry.of(ReaderTestAction.READER_FIRST).actor(actor));
        }

        PageResponse<AuditLogRecord> page =
                reader.search(new AuditLogFilter(actor, null, null, null, null, null), new PageQuery(1, 2, null));

        assertThat(page.items()).hasSize(1);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
    }
}
