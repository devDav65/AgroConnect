package tg.agriconnect.identity.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.infrastructure.RolePermissionRepository;

/**
 * Rôles du jeton → droits Spring Security : {@code ROLE_<rôle>} et chaque permission {@code
 * ressource:action}. Le référentiel ne change que par migration : il est chargé une fois au
 * démarrage (l'édition par un admin, au lot 3, devra recharger ce cache).
 */
@Service
public class PermissionResolver {

    private final Map<RoleCode, Set<String>> permissionsByRole;

    PermissionResolver(RolePermissionRepository rolePermissions) {
        this.permissionsByRole = rolePermissions.findAll();
    }

    /** Droits des rôles donnés ; un code de rôle inconnu est ignoré. */
    public Set<GrantedAuthority> authorities(Collection<String> roleCodes) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        for (String code : roleCodes) {
            RoleCode role;
            try {
                role = RoleCode.valueOf(code);
            } catch (IllegalArgumentException unknown) {
                continue;
            }
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
            permissionsByRole.get(role).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        }
        return authorities;
    }
}
