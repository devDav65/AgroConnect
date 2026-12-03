package tg.agriconnect.identity.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.AdminBackupCode;
import tg.agriconnect.identity.domain.AdminMfa;
import tg.agriconnect.identity.domain.SessionType;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.infrastructure.AdminBackupCodeRepository;
import tg.agriconnect.identity.infrastructure.AdminMfaRepository;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;

/**
 * Connexion au back-office (ADR 0005) : mot de passe, puis remplacement du mot de passe temporaire
 * s'il y a lieu, puis enrôlement ou vérification de la MFA TOTP. Aucun jeton de session n'est émis
 * avant la MFA ; chaque étape franchie remplace le défi par un nouveau.
 */
@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
    private static final String TARGET_USER = "USER";
    private static final String TARGET_SESSION = "SESSION";

    /** Étape suivante et défi à présenter (valeur opaque, valable quelques minutes). */
    public record AdminLoginResult(AdminLoginStep nextStep, String challengeToken, Instant challengeExpiresAt) {}

    /** Secret à saisir dans l'application d'authentification (URI pour le QR code, Base32). */
    public record MfaEnrollment(String otpauthUri, String secret) {}

    /** Session ouverte après l'enrôlement, avec les codes de secours (affichés une seule fois). */
    public record EnrolledSession(AuthTokens tokens, List<String> backupCodes) {}

    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final AdminMfaRepository mfas;
    private final AdminBackupCodeRepository backupCodes;
    private final AdminChallengeStore challenges;
    private final MfaSecretCipher cipher;
    private final MfaProperties mfaProperties;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuthService authService;
    private final AuditLogger auditLogger;
    private final RateLimiter rateLimiter;
    private final String dummyPasswordHash;

    AdminAuthService(
            UserRepository users,
            UserCredentialRepository credentials,
            AdminMfaRepository mfas,
            AdminBackupCodeRepository backupCodes,
            AdminChallengeStore challenges,
            MfaSecretCipher cipher,
            MfaProperties mfaProperties,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            AuthService authService,
            AuditLogger auditLogger,
            RateLimiter rateLimiter) {
        this.users = users;
        this.credentials = credentials;
        this.mfas = mfas;
        this.backupCodes = backupCodes;
        this.challenges = challenges;
        this.cipher = cipher;
        this.mfaProperties = mfaProperties;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.authService = authService;
        this.auditLogger = auditLogger;
        this.rateLimiter = rateLimiter;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Première étape : numéro et mot de passe. Numéro inconnu, mot de passe faux et compte non
     * interne donnent la même erreur, au même coût.
     */
    @Transactional(readOnly = true)
    public AdminLoginResult login(String phoneE164, String password, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.ADMIN_LOGIN_PER_IP, client.ipAddress());
        rateLimiter.consume(AuthRateLimits.ADMIN_LOGIN_PER_PHONE, phoneE164);
        Optional<User> found = users.findByPhoneE164(phoneE164);
        Optional<UserCredential> credential = found.flatMap(user -> credentials.findByUserId(user.getId()));
        boolean passwordMatches = passwordEncoder.matches(
                password, credential.map(UserCredential::getPasswordHash).orElse(dummyPasswordHash));

        if (found.isEmpty()
                || credential.isEmpty()
                || !passwordMatches
                || !found.get().isInternal()) {
            String reason = found.isPresent() && passwordMatches ? "NOT_INTERNAL" : "BAD_CREDENTIALS";
            auditProblem(IdentityAuditAction.ADMIN_LOGIN_FAILED, found, phoneE164, reason);
            throw new BusinessException(IdentityErrorCode.INVALID_CREDENTIALS, "Identifiants invalides");
        }
        User user = found.get();
        if (user.getAccountStatus() == AccountStatus.DELETED) {
            auditProblem(IdentityAuditAction.ADMIN_LOGIN_REFUSED, found, phoneE164, "DELETED");
            throw new BusinessException(IdentityErrorCode.INVALID_CREDENTIALS, "Identifiants invalides");
        }
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            auditProblem(IdentityAuditAction.ADMIN_LOGIN_REFUSED, found, phoneE164, "SUSPENDED");
            throw new BusinessException(IdentityErrorCode.ACCOUNT_SUSPENDED, "Compte suspendu");
        }
        AdminLoginStep next =
                credential.get().isMustChangePassword() ? AdminLoginStep.CHANGE_PASSWORD : nextMfaStep(user.getId());
        return challenge(user.getId(), next);
    }

    /** Remplacement du mot de passe temporaire (première connexion d'un admin créé par un SUPER_ADMIN). */
    @Transactional
    public AdminLoginResult replaceTemporaryPassword(String challengeToken, String newPassword, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.ADMIN_STEP_PER_IP, client.ipAddress());
        AdminChallengeStore.Challenge challenge = challenges.require(challengeToken, AdminLoginStep.CHANGE_PASSWORD);
        User user = activeInternalUser(challenge.userId());
        UserCredential credential = credentials
                .findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Compte interne sans mot de passe"));
        passwordPolicy.check(newPassword, user.getPhoneE164());
        if (passwordEncoder.matches(newPassword, credential.getPasswordHash())) {
            throw new BusinessException(
                    IdentityErrorCode.PASSWORD_UNCHANGED,
                    "Choisir un mot de passe différent du mot de passe temporaire");
        }
        challenges.consume(challenge);
        credential.changePassword(passwordEncoder.encode(newPassword), now());
        auditLogger.record(AuditEntry.of(IdentityAuditAction.ADMIN_TEMPORARY_PASSWORD_REPLACED)
                .actor(user.getId())
                .target(TARGET_USER, user.getId()));
        return challenge(user.getId(), nextMfaStep(user.getId()));
    }

    /** Nouveau secret TOTP (remplace celui d'un appel précédent sur le même défi). */
    public MfaEnrollment startEnrollment(String challengeToken, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.ADMIN_STEP_PER_IP, client.ipAddress());
        AdminChallengeStore.Challenge challenge = challenges.require(challengeToken, AdminLoginStep.ENROLL_MFA);
        User user = activeInternalUser(challenge.userId());
        byte[] secret = Totp.newSecret();
        challenges.attachPendingSecret(challenge, cipher.encrypt(secret, user.getId()));
        return new MfaEnrollment(
                Totp.otpauthUri(mfaProperties.issuer(), user.getDisplayName(), secret), Totp.base32(secret));
    }

    /** Premier code de l'application : la MFA est enregistrée et la session ouverte. */
    @Transactional
    public EnrolledSession confirmEnrollment(String challengeToken, String code, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.ADMIN_STEP_PER_IP, client.ipAddress());
        AdminChallengeStore.Challenge challenge = challenges.require(challengeToken, AdminLoginStep.ENROLL_MFA);
        if (challenge.pendingSecret() == null) {
            throw new BusinessException(
                    IdentityErrorCode.ADMIN_CHALLENGE_INVALID, "Enrôlement non commencé : recommencer");
        }
        User user = activeInternalUser(challenge.userId());
        Instant now = now();
        byte[] secret = cipher.decrypt(challenge.pendingSecret(), user.getId());
        OptionalLong step = Totp.matchingStep(secret, code, now, s -> true);
        if (step.isEmpty()) {
            throw codeInvalid(challenge, user);
        }
        challenges.consume(challenge);
        if (mfas.existsByUserId(user.getId())) {
            throw new BusinessException(IdentityErrorCode.ADMIN_CHALLENGE_INVALID, "MFA déjà enrôlée : recommencer");
        }
        mfas.save(new AdminMfa(user.getId(), challenge.pendingSecret(), step.getAsLong(), now));
        List<String> codes = BackupCodes.generate();
        codes.forEach(c ->
                backupCodes.save(new AdminBackupCode(user.getId(), passwordEncoder.encode(BackupCodes.normalize(c)))));
        auditLogger.record(AuditEntry.of(IdentityAuditAction.ADMIN_MFA_ENROLLED)
                .actor(user.getId())
                .target(TARGET_USER, user.getId())
                .after(Map.of("backupCodes", codes.size())));
        return new EnrolledSession(openSession(user, client, now, "TOTP_ENROLLMENT"), codes);
    }

    /** Code TOTP (ou code de secours) d'un admin déjà enrôlé : la session est ouverte. */
    @Transactional
    public AuthTokens verifyMfa(String challengeToken, String code, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.ADMIN_STEP_PER_IP, client.ipAddress());
        AdminChallengeStore.Challenge challenge = challenges.require(challengeToken, AdminLoginStep.VERIFY_MFA);
        User user = activeInternalUser(challenge.userId());
        AdminMfa mfa = mfas.findByUserId(user.getId())
                .orElseThrow(() -> new BusinessException(
                        IdentityErrorCode.ADMIN_CHALLENGE_INVALID, "MFA réinitialisée : recommencer"));
        Instant now = now();

        if (BackupCodes.looksLikeBackupCode(code)) {
            String normalized = BackupCodes.normalize(code);
            Optional<AdminBackupCode> match = backupCodes.findByUserIdAndUsedAtIsNull(user.getId()).stream()
                    .filter(candidate -> passwordEncoder.matches(normalized, candidate.getCodeHash()))
                    .findFirst();
            if (match.isEmpty()) {
                throw codeInvalid(challenge, user);
            }
            challenges.consume(challenge);
            match.get().markUsed(now);
            auditLogger.record(AuditEntry.of(IdentityAuditAction.ADMIN_BACKUP_CODE_USED)
                    .actor(user.getId())
                    .target(TARGET_USER, user.getId())
                    .after(Map.of("remaining", backupCodes.countByUserIdAndUsedAtIsNull(user.getId()) - 1)));
            return openSession(user, client, now, "BACKUP_CODE");
        }

        byte[] secret = cipher.decrypt(mfa.getSecretCiphertext(), user.getId());
        OptionalLong step = Totp.matchingStep(secret, code, now, mfa::acceptsStep);
        if (step.isEmpty()) {
            throw codeInvalid(challenge, user);
        }
        challenges.consume(challenge);
        mfa.recordUsedStep(step.getAsLong());
        return openSession(user, client, now, "TOTP");
    }

    /** Rotation du refresh token d'une session admin (refusé pour une session utilisateur). */
    public AuthTokens refresh(String rawRefreshToken, ClientInfo client) {
        return authService.refresh(rawRefreshToken, null, client, SessionType.ADMIN);
    }

    private AuthTokens openSession(User user, ClientInfo client, Instant now, String method) {
        user.recordLogin(now);
        AuthTokens tokens = authService.openAdminSession(user, client, now);
        auditLogger.record(AuditEntry.of(IdentityAuditAction.ADMIN_LOGIN_SUCCEEDED)
                .actor(user.getId())
                .target(TARGET_SESSION, tokens.sessionId())
                .after(Map.of("method", method)));
        log.info("Connexion au back-office : {} ({})", user.getId(), method);
        return tokens;
    }

    private AdminLoginStep nextMfaStep(UUID userId) {
        return mfas.existsByUserId(userId) ? AdminLoginStep.VERIFY_MFA : AdminLoginStep.ENROLL_MFA;
    }

    private AdminLoginResult challenge(UUID userId, AdminLoginStep step) {
        AdminChallengeStore.Issued issued = challenges.create(userId, step, now());
        return new AdminLoginResult(step, issued.token(), issued.expiresAt());
    }

    /** Le compte peut avoir été suspendu ou rétrogradé depuis le début de la connexion. */
    private User activeInternalUser(UUID userId) {
        return users.findById(userId)
                .filter(user -> user.isActive() && user.isInternal())
                .orElseThrow(() -> new BusinessException(
                        IdentityErrorCode.ADMIN_CHALLENGE_INVALID, "Connexion expirée ou invalide : recommencer"));
    }

    private BusinessException codeInvalid(AdminChallengeStore.Challenge challenge, User user) {
        int remaining = challenges.recordFailure(challenge);
        auditLogger.record(AuditEntry.of(IdentityAuditAction.ADMIN_MFA_FAILED)
                .actor(user.getId())
                .target(TARGET_USER, user.getId())
                .after(Map.of("step", challenge.step().name(), "remainingAttempts", remaining)));
        return new BusinessException(
                IdentityErrorCode.MFA_CODE_INVALID, "Code incorrect", Map.of("remainingAttempts", remaining));
    }

    private void auditProblem(IdentityAuditAction action, Optional<User> user, String phoneE164, String reason) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reason", reason);
        details.put("phone", PhoneMasker.mask(phoneE164));
        AuditEntry entry = AuditEntry.of(action).after(details);
        auditLogger.record(user.map(u -> entry.target(TARGET_USER, u.getId())).orElse(entry));
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
