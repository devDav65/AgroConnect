package tg.agriconnect.identity.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import tg.agriconnect.common.security.AdminApi;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.infrastructure.RolePermissionRepository;

/**
 * Rôles du jeton → droits Spring Security : {@code ROLE_<rôle>} et chaque permission {@code
 * ressource:action}. Le référentiel ne change que par migration : il est chargé une fois au
 * démarrage (l'édition par un admin, au lot 3, devra recharger ce cache).
 */
@Service
public class PermissionResolver {

    /** Autorité exigée sur {@code /api/v1/admin/**} : jeton du back-office d'un compte interne. */
    public static final String ADMIN_API = AdminApi.AUTHORITY;

    private final Map<RoleCode, Set<String>> permissionsByRole;

    PermissionResolver(RolePermissionRepository rolePermissions) {
        this.permissionsByRole = rolePermissions.findAll();
    }

    /**
     * Droits portés par un jeton. Jeton utilisateur : rôles utilisateurs seulement. Jeton du
     * back-office ({@code adminToken}) : rôles internes seulement, plus {@link #ADMIN_API} (ADR
     * 0005). Un rôle qui ne correspond pas au type de jeton, ou un code inconnu, est ignoré.
     */
    public Set<GrantedAuthority> authorities(Collection<String> roleCodes, boolean adminToken) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        for (String code : roleCodes) {
            RoleCode role;
            try {
                role = RoleCode.valueOf(code);
            } catch (IllegalArgumentException unknown) {
                continue;
            }
            if (role.isInternal() != adminToken) {
                continue;
            }
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
            permissionsByRole.get(role).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        }
        if (adminToken && !authorities.isEmpty()) {
            authorities.add(new SimpleGrantedAuthority(ADMIN_API));
        }
        return authorities;
    }
}
