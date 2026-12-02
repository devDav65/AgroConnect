package tg.agriconnect.identity.infrastructure;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tg.agriconnect.identity.domain.RoleCode;

/** Lecture du référentiel rôles → permissions ({@code role_permissions}, migrations Flyway). */
@Repository
public class RolePermissionRepository {

    private final JdbcClient jdbc;

    RolePermissionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Toutes les permissions par rôle ; chaque rôle de {@link RoleCode} est présent (éventuellement vide). */
    public Map<RoleCode, Set<String>> findAll() {
        Map<RoleCode, Set<String>> result = new EnumMap<>(RoleCode.class);
        for (RoleCode role : RoleCode.values()) {
            result.put(role, new HashSet<>());
        }
        jdbc.sql("SELECT role_code, permission_code FROM role_permissions")
                .query((rs, rowNum) -> Map.entry(RoleCode.valueOf(rs.getString(1)), rs.getString(2)))
                .list()
                .forEach(entry -> result.get(entry.getKey()).add(entry.getValue()));
        result.replaceAll((role, permissions) -> Set.copyOf(permissions));
        return result;
    }
}
