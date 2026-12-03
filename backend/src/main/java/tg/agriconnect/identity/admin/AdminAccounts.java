package tg.agriconnect.identity.admin;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.infrastructure.AdminBackupCodeRepository;
import tg.agriconnect.identity.infrastructure.AdminMfaRepository;
import tg.agriconnect.identity.infrastructure.UserAdminQueries;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;

/**
 * Comptes internes (équipes AgriConnect), gérés par un SUPER_ADMIN : création avec mot de passe
 * temporaire, désactivation, réactivation, rôle interne, réinitialisation de la MFA. Un admin
 * n'agit jamais ainsi sur son propre compte, et le back-office garde toujours un SUPER_ADMIN actif.
 */
@Service
public class AdminAccounts {

    private static final char[] PASSWORD_ALPHABET =
            "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789".toCharArray();
    private static final int TEMPORARY_PASSWORD_LENGTH = 16;

    private final UserAdministration administration;
    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final AdminMfaRepository mfas;
    private final AdminBackupCodeRepository backupCodes;
    private final UserAdminQueries queries;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogger auditLogger;
    private final SecureRandom random = new SecureRandom();

    AdminAccounts(
            UserAdministration administration,
            UserRepository users,
            UserCredentialRepository credentials,
            AdminMfaRepository mfas,
            AdminBackupCodeRepository backupCodes,
            UserAdminQueries queries,
            AccountService accountService,
            PasswordEncoder passwordEncoder,
            AuditLogger auditLogger) {
        this.administration = administration;
        this.users = users;
        this.credentials = credentials;
        this.mfas = mfas;
        this.backupCodes = backupCodes;
        this.queries = queries;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
        this.auditLogger = auditLogger;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummary> search(UserSearchCriteria criteria, PageQuery page) {
        return administration.searchAccounts(criteria, page, true);
    }

    @Transactional(readOnly = true)
    public UserDetail get(UUID adminId) {
        return administration.detail(administration.requireUser(adminId, true));
    }

    @Transactional
    public CreatedAdmin create(String phoneE164, String displayName, RoleCode role, UUID actorId) {
        if (!role.isInternal()) {
            throw new BusinessException(IdentityErrorCode.ROLE_NOT_ASSIGNABLE, "Rôle interne attendu");
        }
        if (users.existsByPhoneE164(phoneE164)) {
            throw new BusinessException(IdentityErrorCode.PHONE_ALREADY_USED, "Numéro déjà utilisé par un compte");
        }
        Instant now = UserAdministration.now();
        User admin = users.save(User.createInternal(phoneE164, displayName, role, actorId, now));
        String temporaryPassword = temporaryPassword();
        credentials.save(UserCredential.temporary(admin.getId(), passwordEncoder.encode(temporaryPassword), now));
        auditLogger.record(AuditEntry.of(AdministrationAuditAction.ADMIN_ACCOUNT_CREATED)
                .actor(actorId)
                .target(UserAdministration.TARGET_USER, admin.getId())
                .after(Map.of("role", role.name(), "phone", PhoneMasker.mask(phoneE164))));
        return new CreatedAdmin(administration.detail(admin), temporaryPassword);
    }

    @Transactional
    public UserDetail deactivate(UUID adminId, String reason, UUID actorId) {
        User admin = administration.requireUser(adminId, true);
        rejectSelf(admin, actorId);
        if (admin.hasRole(RoleCode.SUPER_ADMIN)) {
            requireAnotherActiveSuperAdmin(admin);
        }
        administration.changeStatus(
                admin, AccountStatus.SUSPENDED, reason, actorId, AdministrationAuditAction.ADMIN_ACCOUNT_DEACTIVATED);
        return administration.detail(admin);
    }

    @Transactional
    public UserDetail reactivate(UUID adminId, String reason, UUID actorId) {
        User admin = administration.requireUser(adminId, true);
        administration.changeStatus(
                admin, AccountStatus.ACTIVE, reason, actorId, AdministrationAuditAction.ADMIN_ACCOUNT_REACTIVATED);
        return administration.detail(admin);
    }

    /** Remplace le rôle interne ; les sessions du compte sont révoquées (nouveaux droits). */
    @Transactional
    public UserDetail changeRole(UUID adminId, RoleCode role, UUID actorId) {
        if (!role.isInternal()) {
            throw new BusinessException(IdentityErrorCode.ROLE_NOT_ASSIGNABLE, "Rôle interne attendu");
        }
        User admin = administration.requireUser(adminId, true);
        rejectSelf(admin, actorId);
        if (admin.hasRole(role)) {
            return administration.detail(admin);
        }
        if (admin.hasRole(RoleCode.SUPER_ADMIN) && admin.isActive()) {
            requireAnotherActiveSuperAdmin(admin);
        }
        List<RoleCode> before = UserAdministration.sortedRoles(admin);
        Instant now = UserAdministration.now();
        admin.replaceInternalRole(role, actorId, now);
        accountService.revokeSessions(admin.getId(), null, SessionRevocationReason.ROLE_CHANGED, now);
        administration.auditRoles(AdministrationAuditAction.ADMIN_ROLE_CHANGED, admin, actorId, before, role);
        return administration.detail(admin);
    }

    /**
     * Réinitialise la MFA (application perdue) : secret et codes de secours supprimés, sessions
     * révoquées. Le compte enrôle une nouvelle application à sa prochaine connexion.
     */
    @Transactional
    public UserDetail resetMfa(UUID adminId, UUID actorId) {
        User admin = administration.requireUser(adminId, true);
        rejectSelf(admin, actorId);
        boolean enrolled = mfas.existsByUserId(admin.getId());
        mfas.deleteByUserId(admin.getId());
        backupCodes.deleteByUserId(admin.getId());
        int revoked = accountService.revokeSessions(
                admin.getId(), null, SessionRevocationReason.MFA_RESET, UserAdministration.now());
        auditLogger.record(AuditEntry.of(AdministrationAuditAction.ADMIN_MFA_RESET)
                .actor(actorId)
                .target(UserAdministration.TARGET_USER, admin.getId())
                .before(Map.of("mfaEnrolled", enrolled))
                .after(Map.of("mfaEnrolled", false, "revokedSessions", revoked)));
        return administration.detail(admin);
    }

    private static void rejectSelf(User admin, UUID actorId) {
        if (admin.getId().equals(actorId)) {
            throw new BusinessException(
                    IdentityErrorCode.CANNOT_TARGET_SELF, "Action impossible sur son propre compte");
        }
    }

    private void requireAnotherActiveSuperAdmin(User admin) {
        List<UUID> active = queries.lockActiveSuperAdmins();
        if (active.stream().noneMatch(id -> !id.equals(admin.getId()))) {
            throw new BusinessException(
                    IdentityErrorCode.LAST_SUPER_ADMIN, "Le back-office doit garder au moins un SUPER_ADMIN actif");
        }
    }

    private String temporaryPassword() {
        char[] password = new char[TEMPORARY_PASSWORD_LENGTH];
        for (int i = 0; i < password.length; i++) {
            password[i] = PASSWORD_ALPHABET[random.nextInt(PASSWORD_ALPHABET.length)];
        }
        return new String(password);
    }
}
