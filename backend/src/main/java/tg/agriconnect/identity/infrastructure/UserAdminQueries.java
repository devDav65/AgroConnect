package tg.agriconnect.identity.infrastructure;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.VerificationStatus;

/**
 * Recherche des comptes pour le back-office. Requête paramétrée : seuls des fragments SQL fixes
 * sont assemblés (critères présents, tri choisi dans une liste fermée), jamais une valeur du client.
 */
@Repository
public class UserAdminQueries {

    /** Tri autorisé : champ de l'API → expression SQL. */
    public static final Map<String, String> SORTS = Map.of(
            "createdAt", "u.created_at",
            "displayName", "lower(u.display_name)",
            "lastLoginAt", "u.last_login_at");

    public record Row(
            UUID id,
            String displayName,
            String phoneE164,
            List<RoleCode> roles,
            AccountStatus accountStatus,
            VerificationStatus verificationStatus,
            Instant createdAt,
            Instant lastLoginAt) {}

    public record Criteria(
            String nameContains,
            String phoneDigits,
            RoleCode role,
            AccountStatus status,
            VerificationStatus verification,
            boolean internal) {}

    public record Page(List<Row> rows, long total) {}

    private final JdbcClient jdbc;

    UserAdminQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param sortExpression une valeur de {@link #SORTS}
     * @param descending sens du tri
     */
    public Page search(Criteria criteria, String sortExpression, boolean descending, int limit, long offset) {
        if (!SORTS.containsValue(sortExpression)) {
            throw new IllegalArgumentException("Tri non autorisé");
        }
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("internalRoles", internalRoleNames());
        conditions.add((criteria.internal() ? "" : "NOT ")
                + "EXISTS (SELECT 1 FROM user_roles ir WHERE ir.user_id = u.id AND ir.role_code IN (:internalRoles))");
        if (criteria.role() != null) {
            conditions.add("EXISTS (SELECT 1 FROM user_roles fr WHERE fr.user_id = u.id AND fr.role_code = :role)");
            params.put("role", criteria.role().name());
        }
        if (criteria.status() != null) {
            conditions.add("u.account_status = :status");
            params.put("status", criteria.status().name());
        }
        if (criteria.verification() != null) {
            conditions.add("u.verification_status = :verification");
            params.put("verification", criteria.verification().name());
        }
        List<String> text = new ArrayList<>();
        if (criteria.nameContains() != null) {
            text.add("lower(u.display_name) LIKE :name ESCAPE '\\'");
            params.put("name", "%" + escapeLike(criteria.nameContains().toLowerCase(Locale.ROOT)) + "%");
        }
        if (criteria.phoneDigits() != null) {
            text.add("u.phone_e164 LIKE :phone ESCAPE '\\'");
            params.put("phone", "%" + escapeLike(criteria.phoneDigits()) + "%");
        }
        if (!text.isEmpty()) {
            conditions.add("(" + String.join(" OR ", text) + ")");
        }
        String where = " WHERE " + String.join(" AND ", conditions);

        long total = jdbc.sql("SELECT count(*) FROM users u" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<Row> rows = jdbc.sql("""
                        SELECT u.id, u.display_name, u.phone_e164, u.account_status, u.verification_status,
                               u.created_at, u.last_login_at,
                               (SELECT array_agg(r.role_code ORDER BY r.role_code) FROM user_roles r
                                WHERE r.user_id = u.id) AS roles
                        FROM users u""" + where + " ORDER BY " + sortExpression + (descending ? " DESC" : " ASC")
                        + " NULLS LAST, u.id LIMIT :limit OFFSET :offset")
                .params(params)
                .param("limit", limit)
                .param("offset", offset)
                .query(UserAdminQueries::map)
                .list();
        return new Page(rows, total);
    }

    /** Nombre de comptes non internes par rôle et par statut (tableau de bord). */
    public Map<RoleCode, Long> countByRole() {
        Map<RoleCode, Long> counts = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT r.role_code, count(*) FROM user_roles r
                        WHERE NOT EXISTS (SELECT 1 FROM user_roles ir WHERE ir.user_id = r.user_id
                                          AND ir.role_code IN (:internalRoles))
                        GROUP BY r.role_code""")
                .param("internalRoles", internalRoleNames())
                .query((rs, n) -> Map.entry(RoleCode.valueOf(rs.getString(1)), rs.getLong(2)))
                .list()
                .forEach(e -> counts.put(e.getKey(), e.getValue()));
        return counts;
    }

    public Map<AccountStatus, Long> countByStatus() {
        Map<AccountStatus, Long> counts = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT u.account_status, count(*) FROM users u
                        WHERE NOT EXISTS (SELECT 1 FROM user_roles ir WHERE ir.user_id = u.id
                                          AND ir.role_code IN (:internalRoles))
                        GROUP BY u.account_status""")
                .param("internalRoles", internalRoleNames())
                .query((rs, n) -> Map.entry(AccountStatus.valueOf(rs.getString(1)), rs.getLong(2)))
                .list()
                .forEach(e -> counts.put(e.getKey(), e.getValue()));
        return counts;
    }

    /**
     * Identifiants des SUPER_ADMIN actifs, verrouillés jusqu'à la fin de la transaction : deux
     * rétrogradations ou désactivations simultanées ne peuvent pas retirer le dernier.
     */
    public List<UUID> lockActiveSuperAdmins() {
        return jdbc.sql("""
                        SELECT u.id FROM users u
                        JOIN user_roles r ON r.user_id = u.id AND r.role_code = 'SUPER_ADMIN'
                        WHERE u.account_status = 'ACTIVE'
                        ORDER BY u.id
                        FOR UPDATE OF u""").query(UUID.class).list();
    }

    private static List<String> internalRoleNames() {
        return Arrays.stream(RoleCode.values())
                .filter(RoleCode::isInternal)
                .map(Enum::name)
                .toList();
    }

    private static Row map(ResultSet rs, int rowNum) throws SQLException {
        Array roles = rs.getArray("roles");
        List<RoleCode> roleCodes = roles == null
                ? List.of()
                : Arrays.stream((String[]) roles.getArray())
                        .map(RoleCode::valueOf)
                        .toList();
        Timestamp lastLogin = rs.getTimestamp("last_login_at");
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("display_name"),
                rs.getString("phone_e164"),
                roleCodes,
                AccountStatus.valueOf(rs.getString("account_status")),
                VerificationStatus.valueOf(rs.getString("verification_status")),
                rs.getTimestamp("created_at").toInstant(),
                lastLogin == null ? null : lastLogin.toInstant());
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
