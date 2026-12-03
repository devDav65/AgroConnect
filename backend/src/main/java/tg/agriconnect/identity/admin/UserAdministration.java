package tg.agriconnect.identity.admin;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.application.AccountService;
import tg.agriconnect.identity.application.IdentityErrorCode;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.SessionRevocationReason;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserStatusChange;
import tg.agriconnect.identity.infrastructure.AdminMfaRepository;
import tg.agriconnect.identity.infrastructure.UserAdminQueries;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.identity.infrastructure.UserSessionRepository;
import tg.agriconnect.identity.infrastructure.UserStatusChangeRepository;

/**
 * Gestion des comptes utilisateurs (non internes) par le back-office : recherche, fiche,
 * suspension, réactivation, rôles. Les comptes internes passent par {@link AdminAccounts}. Chaque
 * action est consignée dans {@code audit_logs} avec l'état avant et après.
 */
@Service
public class UserAdministration {

    static final String TARGET_USER = "USER";

    private final UserRepository users;
    private final UserSessionRepository sessions;
    private final UserStatusChangeRepository statusChanges;
    private final AdminMfaRepository mfas;
    private final UserAdminQueries queries;
    private final AccountService accountService;
    private final AuditLogger auditLogger;

    UserAdministration(
            UserRepository users,
            UserSessionRepository sessions,
            UserStatusChangeRepository statusChanges,
            AdminMfaRepository mfas,
            UserAdminQueries queries,
            AccountService accountService,
            AuditLogger auditLogger) {
        this.users = users;
        this.sessions = sessions;
        this.statusChanges = statusChanges;
        this.mfas = mfas;
        this.queries = queries;
        this.accountService = accountService;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummary> search(UserSearchCriteria criteria, PageQuery page) {
        return searchAccounts(criteria, page, false);
    }

    @Transactional(readOnly = true)
    public UserDetail get(UUID userId) {
        return detail(requireUser(userId, false));
    }

    @Transactional
    public UserDetail suspend(UUID userId, String reason, UUID actorId) {
        User user = requireUser(userId, false);
        changeStatus(user, AccountStatus.SUSPENDED, reason, actorId, AdministrationAuditAction.USER_SUSPENDED);
        return detail(user);
    }

    @Transactional
    public UserDetail reactivate(UUID userId, String reason, UUID actorId) {
        User user = requireUser(userId, false);
        changeStatus(user, AccountStatus.ACTIVE, reason, actorId, AdministrationAuditAction.USER_REACTIVATED);
        return detail(user);
    }

    /** Ajoute un rôle utilisateur (libre ou attribué par un admin). Sans effet s'il est déjà présent. */
    @Transactional
    public UserDetail grantRole(UUID userId, RoleCode role, UUID actorId) {
        User user = requireUser(userId, false);
        if (role.isInternal()) {
            throw new BusinessException(
                    IdentityErrorCode.ROLE_NOT_ASSIGNABLE, "Rôle interne : passer par la gestion des administrateurs");
        }
        if (!user.hasRole(role)) {
            List<RoleCode> before = sortedRoles(user);
            user.grantRole(role, actorId, now());
            auditRoles(AdministrationAuditAction.USER_ROLE_GRANTED, user, actorId, before, role);
        }
        return detail(user);
    }

    /** Retire un rôle utilisateur. Sans effet s'il est absent ; le dernier rôle ne se retire pas. */
    @Transactional
    public UserDetail revokeRole(UUID userId, RoleCode role, UUID actorId) {
        User user = requireUser(userId, false);
        if (role.isInternal()) {
            throw new BusinessException(
                    IdentityErrorCode.ROLE_NOT_ASSIGNABLE, "Rôle interne : passer par la gestion des administrateurs");
        }
        if (user.hasRole(role)) {
            if (user.roleCodes().size() == 1) {
                throw new BusinessException(IdentityErrorCode.LAST_ROLE, "Un compte garde au moins un rôle");
            }
            List<RoleCode> before = sortedRoles(user);
            user.revokeRole(role);
            auditRoles(AdministrationAuditAction.USER_ROLE_REVOKED, user, actorId, before, role);
        }
        return detail(user);
    }

    // --- Partagé avec AdminAccounts --------------------------------------------------------------

    PageResponse<UserSummary> searchAccounts(UserSearchCriteria criteria, PageQuery page, boolean internal) {
        String query = criteria.query() == null ? null : criteria.query().strip();
        String digits = query == null ? "" : query.replaceAll("\\D", "");
        Sort.Order order = page.sortOr(UserAdminQueries.SORTS, Sort.by(Sort.Direction.DESC, "u.created_at"))
                .iterator()
                .next();
        UserAdminQueries.Page result = queries.search(
                new UserAdminQueries.Criteria(
                        query == null || query.isEmpty() ? null : query,
                        digits.length() >= 2 ? digits : null,
                        criteria.role(),
                        criteria.status(),
                        criteria.verification(),
                        internal),
                order.getProperty(),
                order.isDescending(),
                page.size(),
                page.offset());
        return PageResponse.of(
                result.rows().stream()
                        .map(row -> new UserSummary(
                                row.id(),
                                row.displayName(),
                                PhoneMasker.mask(row.phoneE164()),
                                row.roles(),
                                row.accountStatus(),
                                row.verificationStatus(),
                                row.createdAt(),
                                row.lastLoginAt()))
                        .toList(),
                page,
                result.total());
    }

    /** Compte existant du bon type (interne ou non) ; sinon 404, comme s'il n'existait pas. */
    User requireUser(UUID userId, boolean internal) {
        return users.findById(userId)
                .filter(user -> user.isInternal() == internal)
                .orElseThrow(() -> new BusinessException(IdentityErrorCode.USER_NOT_FOUND, "Compte introuvable"));
    }

    void changeStatus(User user, AccountStatus target, String reason, UUID actorId, AdministrationAuditAction action) {
        if (user.getId().equals(actorId)) {
            throw new BusinessException(
                    IdentityErrorCode.CANNOT_TARGET_SELF, "Action impossible sur son propre compte");
        }
        AccountStatus before = user.getAccountStatus();
        if (before == target || before == AccountStatus.DELETED) {
            throw new BusinessException(
                    IdentityErrorCode.ACCOUNT_STATUS_CONFLICT,
                    "Statut actuel incompatible",
                    Map.of("accountStatus", before.name()));
        }
        Instant now = now();
        UserStatusChange change = new UserStatusChange(user.getId(), before, target, reason, actorId, now);
        if (target == AccountStatus.SUSPENDED) {
            user.suspend();
            accountService.revokeSessions(user.getId(), null, SessionRevocationReason.ACCOUNT_SUSPENDED, now);
        } else {
            user.reactivate();
        }
        statusChanges.save(change);
        auditLogger.record(AuditEntry.of(action)
                .actor(actorId)
                .target(TARGET_USER, user.getId())
                .before(Map.of("accountStatus", before.name()))
                .after(Map.of("accountStatus", target.name(), "reason", change.getReason())));
    }

    UserDetail detail(User user) {
        List<UserDetail.Role> roles = user.getRoleGrants().stream()
                .sorted(Comparator.comparing(grant -> grant.getRole().name()))
                .map(grant -> new UserDetail.Role(grant.getRole(), grant.getGrantedAt(), grant.getGrantedBy()))
                .toList();
        List<UserStatusChange> changes = statusChanges.findTop20ByUserIdOrderByChangedAtDesc(user.getId());
        Map<UUID, String> authors = new LinkedHashMap<>();
        users.findAllById(changes.stream()
                        .map(UserStatusChange::getChangedBy)
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList())
                .forEach(author -> authors.put(author.getId(), author.getDisplayName()));
        List<UserDetail.StatusChange> history = changes.stream()
                .map(change -> new UserDetail.StatusChange(
                        change.getFromStatus(),
                        change.getToStatus(),
                        change.getReason(),
                        change.getChangedBy(),
                        change.getChangedBy() == null ? null : authors.get(change.getChangedBy()),
                        change.getChangedAt()))
                .toList();
        return new UserDetail(
                user.getId(),
                user.getDisplayName(),
                user.getPhoneE164(),
                user.getAccountStatus(),
                user.getVerificationStatus(),
                roles,
                user.getPhoneVerifiedAt(),
                user.getCreatedAt(),
                user.getLastLoginAt(),
                sessions.findByUserIdAndRevokedAtIsNullOrderByLastUsedAtDesc(user.getId())
                        .size(),
                user.isInternal() && mfas.existsByUserId(user.getId()),
                history);
    }

    void auditRoles(AdministrationAuditAction action, User user, UUID actorId, List<RoleCode> before, RoleCode role) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("roles", sortedRoles(user).stream().map(Enum::name).toList());
        after.put("role", role.name());
        auditLogger.record(AuditEntry.of(action)
                .actor(actorId)
                .target(TARGET_USER, user.getId())
                .before(Map.of("roles", before.stream().map(Enum::name).toList()))
                .after(after));
    }

    static List<RoleCode> sortedRoles(User user) {
        return user.roleCodes().stream().sorted().toList();
    }

    static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
