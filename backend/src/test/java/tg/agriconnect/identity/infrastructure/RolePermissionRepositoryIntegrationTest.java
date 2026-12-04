package tg.agriconnect.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tg.agriconnect.IntegrationTest;
import tg.agriconnect.identity.domain.RoleCode;

/** Référentiel V4 : rôles alignés sur {@link RoleCode} et matrice rôles × permissions des utilisateurs. */
@IntegrationTest
class RolePermissionRepositoryIntegrationTest {

    private static final Set<String> USER_PERMISSIONS = Set.of(
            "profile:read",
            "profile:update",
            "session:read",
            "session:revoke",
            "verification:request",
            "report:create");

    /** Permissions métier propres à certains rôles utilisateurs (lot 6 : publication par les producteurs). */
    private static final Map<RoleCode, Set<String>> ROLE_SPECIFIC = Map.of(
            RoleCode.PRODUCER,
            Set.of(
                    "media:upload",
                    "listing:create",
                    "listing:update",
                    "purchase-request:respond",
                    "negotiation:write",
                    "order:write",
                    "message:write",
                    "rating:write",
                    "dispute:write"),
            RoleCode.BUYER,
            Set.of(
                    "purchase-request:create",
                    "negotiation:write",
                    "order:write",
                    "message:write",
                    "rating:write",
                    "dispute:write"));

    @Autowired
    RolePermissionRepository rolePermissions;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void rolesTableMatchesRoleCodeEnum() {
        Set<String> dbRoles = Set.copyOf(jdbc.queryForList("SELECT code FROM roles", String.class));

        assertThat(dbRoles)
                .containsExactlyInAnyOrderElementsOf(
                        Arrays.stream(RoleCode.values()).map(Enum::name).toList());
    }

    @Test
    void everyUserRoleManagesOwnProfileAndSessionsAndInternalRolesOnlyHaveBackOfficePermissions() {
        Map<RoleCode, Set<String>> matrix = rolePermissions.findAll();

        assertThat(matrix).containsOnlyKeys(RoleCode.values());
        matrix.forEach((role, permissions) -> {
            if (role.isInternal()) {
                // Matrice détaillée : BackOfficePersistenceIntegrationTest.
                assertThat(permissions).as(role.name()).isNotEmpty().doesNotContainAnyElementsOf(USER_PERMISSIONS);
            } else {
                Set<String> expected = new java.util.HashSet<>(USER_PERMISSIONS);
                expected.addAll(ROLE_SPECIFIC.getOrDefault(role, Set.of()));
                assertThat(permissions).as(role.name()).containsExactlyInAnyOrderElementsOf(expected);
            }
        });
    }
}
