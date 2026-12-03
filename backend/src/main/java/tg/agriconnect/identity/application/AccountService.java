package tg.agriconnect.identity.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.domain.SessionRevocationReason;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.identity.infrastructure.UserSessionRepository;

/**
 * Compte de l'utilisateur connecté : profil, mot de passe, sessions. Chaque méthode reçoit
 * l'identifiant issu du jeton, jamais du client : un utilisateur n'agit que sur son propre compte.
 */
@Service
public class AccountService {

    private static final String TARGET_SESSION = "SESSION";
    private static final String TARGET_USER = "USER";

    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final UserSessionRepository sessions;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogger auditLogger;
    private final RateLimiter rateLimiter;

    AccountService(
            UserRepository users,
            UserCredentialRepository credentials,
            UserSessionRepository sessions,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            AuditLogger auditLogger,
            RateLimiter rateLimiter) {
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.auditLogger = auditLogger;
        this.rateLimiter = rateLimiter;
    }

    @Transactional(readOnly = true)
    public User profile(UUID userId) {
        return requireUser(userId);
    }

    /** Modifie le nom affiché ; {@code null} = inchangé. */
    @Transactional
    public User updateProfile(UUID userId, String displayName) {
        User user = requireUser(userId);
        if (displayName != null) {
            user.rename(displayName);
        }
        return user;
    }

    /**
     * Change le mot de passe après vérification de l'actuel. Les autres sessions sont révoquées
     * (un éventuel intrus est déconnecté) ; la session courante est conservée.
     */
    @Transactional
    public void changePassword(UUID userId, UUID currentSessionId, String currentPassword, String newPassword) {
        rateLimiter.consume(AuthRateLimits.CHANGE_PASSWORD_PER_USER, userId.toString());
        User user = requireUser(userId);
        UserCredential credential = credentials.findByUserId(userId).orElseThrow(() -> userNotFound(userId));
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, credential.getPasswordHash())) {
            throw new BusinessException(IdentityErrorCode.CURRENT_PASSWORD_INVALID, "Mot de passe actuel incorrect");
        }
        passwordPolicy.check(newPassword, user.getPhoneE164());

        Instant now = now();
        credential.changePassword(passwordEncoder.encode(newPassword), now);
        int revoked = revokeSessions(userId, currentSessionId, SessionRevocationReason.PASSWORD_CHANGED, now);
        auditLogger.record(AuditEntry.of(IdentityAuditAction.PASSWORD_CHANGED)
                .actor(userId)
                .target(TARGET_USER, userId)
                .after(Map.of("revokedSessions", revoked)));
    }

    /** Sessions actives, la plus récemment utilisée d'abord. */
    @Transactional(readOnly = true)
    public List<UserSession> activeSessions(UUID userId) {
        return sessions.findByUserIdAndRevokedAtIsNullOrderByLastUsedAtDesc(userId);
    }

    /**
     * Révoque une de ses sessions (ex. téléphone perdu). Session d'un autre utilisateur → {@code
     * SESSION_NOT_FOUND}, comme si elle n'existait pas. Déjà révoquée → sans effet.
     */
    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        UserSession session = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new BusinessException(IdentityErrorCode.SESSION_NOT_FOUND, "Session introuvable"));
        if (session.isActive()) {
            session.revoke(SessionRevocationReason.REVOKED_BY_USER, now());
            auditLogger.record(AuditEntry.of(IdentityAuditAction.SESSION_REVOKED)
                    .actor(userId)
                    .target(TARGET_SESSION, sessionId));
        }
    }

    /**
     * Révoque toutes les sessions actives de l'utilisateur, sauf {@code keptSessionId} ({@code
     * null} = toutes). Renvoie le nombre de sessions révoquées.
     */
    public int revokeSessions(UUID userId, UUID keptSessionId, SessionRevocationReason reason, Instant now) {
        int count = 0;
        for (UserSession session : sessions.findByUserIdAndRevokedAtIsNullOrderByLastUsedAtDesc(userId)) {
            if (!session.getId().equals(keptSessionId)) {
                session.revoke(reason, now);
                count++;
            }
        }
        return count;
    }

    private User requireUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> userNotFound(userId));
    }

    private static BusinessException userNotFound(UUID userId) {
        return new BusinessException(IdentityErrorCode.USER_NOT_FOUND, "Utilisateur introuvable : " + userId);
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
