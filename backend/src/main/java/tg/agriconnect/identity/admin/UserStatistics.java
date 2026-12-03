package tg.agriconnect.identity.admin;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.infrastructure.UserAdminQueries;
import tg.agriconnect.identity.infrastructure.UserRepository;

/** Chiffres du tableau de bord (comptes non internes) et noms affichés pour le journal d'audit. */
@Service
public class UserStatistics {

    /** Répartition des comptes : chaque rôle utilisateur et chaque statut figurent, même à 0. */
    public record UserCounts(long total, Map<RoleCode, Long> byRole, Map<AccountStatus, Long> byStatus) {}

    private final UserAdminQueries queries;
    private final UserRepository users;

    UserStatistics(UserAdminQueries queries, UserRepository users) {
        this.queries = queries;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public UserCounts counts() {
        Map<RoleCode, Long> rawByRole = queries.countByRole();
        Map<RoleCode, Long> byRole = new LinkedHashMap<>();
        Arrays.stream(RoleCode.values())
                .filter(role -> !role.isInternal())
                .forEach(role -> byRole.put(role, rawByRole.getOrDefault(role, 0L)));
        Map<AccountStatus, Long> rawByStatus = queries.countByStatus();
        Map<AccountStatus, Long> byStatus = new LinkedHashMap<>();
        Arrays.stream(AccountStatus.values()).forEach(s -> byStatus.put(s, rawByStatus.getOrDefault(s, 0L)));
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new UserCounts(total, byRole, byStatus);
    }

    /** Noms affichés des comptes donnés (identifiants inconnus absents du résultat). */
    @Transactional(readOnly = true)
    public Map<UUID, String> displayNames(Collection<UUID> userIds) {
        Map<UUID, String> names = new LinkedHashMap<>();
        if (!userIds.isEmpty()) {
            users.findAllById(List.copyOf(userIds)).forEach(user -> names.put(user.getId(), user.getDisplayName()));
        }
        return names;
    }
}
