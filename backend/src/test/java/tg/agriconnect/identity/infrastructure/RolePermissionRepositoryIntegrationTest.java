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

/** Référentiel V4 : rôles alignés sur {@link RoleCode} et matrice rôles × permissions du lot 2. */
@IntegrationTest
class RolePermissionRepositoryIntegrationTest {

    private static final Set<String> USER_PERMISSIONS =
            Set.of("profile:read", "profile:update", "session:read", "session:revoke");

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
    void everyUserRoleManagesOwnProfileAndSessionsAndInternalRolesHaveNothingYet() {
        Map<RoleCode, Set<String>> matrix = rolePermissions.findAll();

        assertThat(matrix).containsOnlyKeys(RoleCode.values());
        matrix.forEach((role, permissions) -> {
            if (role.isInternal()) {
                assertThat(permissions).as(role.name()).isEmpty();
            } else {
                assertThat(permissions).as(role.name()).containsExactlyInAnyOrderElementsOf(USER_PERMISSIONS);
            }
        });
    }
}
