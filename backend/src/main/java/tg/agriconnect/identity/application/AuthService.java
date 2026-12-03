package tg.agriconnect.identity.application;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.crypto.Hashes;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.Consent;
import tg.agriconnect.identity.domain.ConsentType;
import tg.agriconnect.identity.domain.OtpPurpose;
import tg.agriconnect.identity.domain.RefreshToken;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.SessionRevocationReason;
import tg.agriconnect.identity.domain.SessionType;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.UserCredential;
import tg.agriconnect.identity.domain.UserSession;
import tg.agriconnect.identity.infrastructure.ConsentRepository;
import tg.agriconnect.identity.infrastructure.RefreshTokenRepository;
import tg.agriconnect.identity.infrastructure.UserCredentialRepository;
import tg.agriconnect.identity.infrastructure.UserRepository;
import tg.agriconnect.identity.infrastructure.UserSessionRepository;

/** Inscription, connexion, rafraîchissement des jetons et déconnexion (ADR 0003). */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String TARGET_USER = "USER";
    private static final String TARGET_SESSION = "SESSION";

    private final UserRepository users;
    private final UserCredentialRepository credentials;
    private final UserSessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final ConsentRepository consents;
    private final OtpService otpService;
    private final PasswordPolicy passwordPolicy;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditLogger auditLogger;
    private final AuthProperties properties;
    private final AccountService accountService;
    private final RateLimiter rateLimiter;

    /** Empreinte factice : la vérification d'un numéro inconnu coûte autant qu'un vrai mot de passe. */
    private final String dummyPasswordHash;

    AuthService(
            UserRepository users,
            UserCredentialRepository credentials,
            UserSessionRepository sessions,
            RefreshTokenRepository refreshTokens,
            ConsentRepository consents,
            OtpService otpService,
            PasswordPolicy passwordPolicy,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            AuditLogger auditLogger,
            AuthProperties properties,
            AccountService accountService,
            RateLimiter rateLimiter) {
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.consents = consents;
        this.otpService = otpService;
        this.passwordPolicy = passwordPolicy;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.auditLogger = auditLogger;
        this.properties = properties;
        this.accountService = accountService;
        this.rateLimiter = rateLimiter;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Inscription. Les contrôles qui ne consomment pas l'OTP (rôles, mot de passe) passent avant
     * sa vérification : une erreur de saisie ne fait pas perdre le code.
     */
    @Transactional
    public AuthTokens register(RegisterCommand command, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.REGISTER_PER_IP, client.ipAddress());
        if (command.roles().isEmpty() || !command.roles().stream().allMatch(RoleCode::isSelfAssignable)) {
            throw new BusinessException(
                    IdentityErrorCode.ROLE_NOT_SELF_ASSIGNABLE, "Rôles non attribuables : " + command.roles());
        }
        passwordPolicy.check(command.password(), command.phoneE164());
        otpService.verify(command.phoneE164(), OtpPurpose.SIGNUP, command.otp());

        Instant now = now();
        User user;
        try {
            user = users.saveAndFlush(
                    User.selfRegister(command.phoneE164(), command.displayName(), command.roles(), now));
        } catch (DataIntegrityViolationException alreadyRegistered) {
            throw new BusinessException(IdentityErrorCode.PHONE_ALREADY_REGISTERED, "Numéro déjà inscrit");
        }
        credentials.save(new UserCredential(user.getId(), passwordEncoder.encode(command.password()), now));
        consents.save(new Consent(
                user.getId(), ConsentType.TERMS_OF_SERVICE, properties.termsVersion(), client.ipAddress(), now));
        user.recordLogin(now);
        AuthTokens tokens = openSession(user, command.deviceId(), command.deviceName(), client, now);

        auditLogger.record(AuditEntry.of(IdentityAuditAction.USER_REGISTERED)
                .actor(user.getId())
                .target(TARGET_USER, user.getId())
                .after(Map.of(
                        "roles",
                                user.roleCodes().stream()
                                        .map(Enum::name)
                                        .sorted()
                                        .toList(),
                        "termsVersion", properties.termsVersion(),
                        "sessionId", tokens.sessionId().toString())));
        log.info("Nouvel utilisateur {} ({})", user.getId(), PhoneMasker.mask(user.getPhoneE164()));
        return tokens;
    }

    /**
     * Connexion par numéro et mot de passe. Numéro inconnu et mot de passe faux donnent la même
     * erreur, au même coût. Un compte interne (back-office, lot 3) ne se connecte pas ici.
     */
    @Transactional
    public AuthTokens login(String phoneE164, String password, UUID deviceId, String deviceName, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.LOGIN_PER_IP, client.ipAddress());
        rateLimiter.consume(AuthRateLimits.LOGIN_PER_PHONE, phoneE164);
        Optional<User> found = users.findByPhoneE164(phoneE164);
        Optional<UserCredential> credential = found.flatMap(user -> credentials.findByUserId(user.getId()));
        boolean passwordMatches = passwordEncoder.matches(
                password, credential.map(UserCredential::getPasswordHash).orElse(dummyPasswordHash));

        if (found.isEmpty() || credential.isEmpty() || !passwordMatches) {
            auditLoginProblem(IdentityAuditAction.LOGIN_FAILED, found, phoneE164, "BAD_CREDENTIALS");
            throw invalidCredentials();
        }
        User user = found.get();
        if (user.isInternal() || user.getAccountStatus() == AccountStatus.DELETED) {
            auditLoginProblem(
                    IdentityAuditAction.LOGIN_REFUSED,
                    found,
                    phoneE164,
                    user.isInternal() ? "INTERNAL_ACCOUNT" : "DELETED");
            throw invalidCredentials();
        }
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            auditLoginProblem(IdentityAuditAction.LOGIN_REFUSED, found, phoneE164, "SUSPENDED");
            throw new BusinessException(IdentityErrorCode.ACCOUNT_SUSPENDED, "Compte suspendu");
        }

        if (passwordEncoder.upgradeEncoding(credential.get().getPasswordHash())) {
            credential.get().rehash(passwordEncoder.encode(password));
        }
        Instant now = now();
        user.recordLogin(now);
        AuthTokens tokens = openSession(user, deviceId, deviceName, client, now);
        auditLogger.record(AuditEntry.of(IdentityAuditAction.LOGIN_SUCCEEDED)
                .actor(user.getId())
                .target(TARGET_SESSION, tokens.sessionId()));
        return tokens;
    }

    /**
     * Rotation : le refresh token présenté est consommé et remplacé (ADR 0003). S'il a déjà été
     * consommé, c'est une réutilisation (vol probable) et toute la session est révoquée, sauf rejeu
     * toléré pendant la période de grâce par le même appareil (ADR 0004).
     *
     * <p>{@code noRollbackFor} : les révocations faites avant de lever l'erreur doivent persister.
     *
     * @param deviceId identifiant d'appareil déclaré par le client, {@code null} = règle stricte
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AuthTokens refresh(String rawRefreshToken, UUID deviceId, ClientInfo client) {
        return refresh(rawRefreshToken, deviceId, client, SessionType.USER);
    }

    /**
     * Rotation pour un type de session donné : un refresh token d'une session utilisateur n'est
     * jamais accepté par le back-office, ni l'inverse (ADR 0005). Une session admin expire aussi
     * après sa durée absolue ou une inactivité trop longue.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AuthTokens refresh(String rawRefreshToken, UUID deviceId, ClientInfo client, SessionType expectedType) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.REFRESH_PER_IP, client.ipAddress());
        Instant now = now();
        RefreshToken token = refreshTokens
                .findByTokenHash(Hashes.sha256Hex(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        UserSession session = sessions.findById(token.getSessionId()).orElseThrow(AuthService::invalidRefreshToken);
        if (!session.isActive() || session.getSessionType() != expectedType) {
            throw invalidRefreshToken();
        }
        if (session.isExpired(now, session.isAdmin() ? properties.adminSessionIdleTimeout() : null)) {
            throw invalidRefreshToken();
        }
        if (token.isUsed() || token.isRevoked()) {
            Optional<RefreshToken> toleratedSuccessor = graceReplaySuccessor(token, session, deviceId, now);
            if (toleratedSuccessor.isEmpty()) {
                throw tokenReused(token, session, now);
            }
            User user = activeUserOf(session, now);
            toleratedSuccessor.get().revoke(now);
            session.touch(client.ipAddress(), now);
            IssuedTokens issued = issueTokens(user, session, now);
            token.rechainTo(issued.refreshToken());
            long delayMs = Duration.between(token.getUsedAt(), now).toMillis();
            auditLogger.record(AuditEntry.of(IdentityAuditAction.REFRESH_TOKEN_GRACE_REPLAYED)
                    .actor(session.getUserId())
                    .target(TARGET_SESSION, session.getId())
                    .after(Map.of("delayMs", delayMs)));
            log.info("Rejeu toléré d'un refresh token ({} ms) : session {}", delayMs, session.getId());
            return issued.tokens();
        }
        if (token.isExpired(now)) {
            throw invalidRefreshToken();
        }
        User user = activeUserOf(session, now);
        session.touch(client.ipAddress(), now);
        IssuedTokens issued = issueTokens(user, session, now);
        token.exchangeFor(issued.refreshToken(), now);
        return issued.tokens();
    }

    /**
     * Successeur à révoquer si le rejeu de {@code token} est toléré (ADR 0004) : jeton échangé
     * (pas révoqué) depuis la période de grâce au plus, même appareil, successeur encore inutilisé.
     */
    private Optional<RefreshToken> graceReplaySuccessor(
            RefreshToken token, UserSession session, UUID deviceId, Instant now) {
        if (token.isRevoked()
                || !token.isWithinGracePeriod(now, properties.refreshGracePeriod())
                || !session.isSameDevice(deviceId)
                || token.getReplacedById() == null) {
            return Optional.empty();
        }
        return refreshTokens.findById(token.getReplacedById()).filter(successor -> successor.isUsable(now));
    }

    private BusinessException tokenReused(RefreshToken token, UserSession session, Instant now) {
        session.revoke(SessionRevocationReason.TOKEN_REUSE, now);
        Map<String, Object> details = new LinkedHashMap<>();
        if (token.getUsedAt() != null) {
            details.put("tokenUsedAt", token.getUsedAt().toString());
        }
        if (token.getRevokedAt() != null) {
            details.put("tokenRevokedAt", token.getRevokedAt().toString());
        }
        auditLogger.record(AuditEntry.of(IdentityAuditAction.REFRESH_TOKEN_REUSED)
                .actor(session.getUserId())
                .target(TARGET_SESSION, session.getId())
                .after(details));
        log.warn("Réutilisation d'un refresh token : session {} révoquée", session.getId());
        return new BusinessException(IdentityErrorCode.REFRESH_TOKEN_REUSED, "Refresh token déjà utilisé");
    }

    /**
     * Titulaire de la session, s'il peut encore l'utiliser (actif, et interne si et seulement si la
     * session est une session du back-office) ; sinon la session est révoquée.
     */
    private User activeUserOf(UserSession session, Instant now) {
        User user = users.findById(session.getUserId()).orElseThrow(AuthService::invalidRefreshToken);
        if (!user.isActive() || user.isInternal() != session.isAdmin()) {
            session.revoke(SessionRevocationReason.ACCOUNT_SUSPENDED, now);
            throw user.getAccountStatus() == AccountStatus.SUSPENDED
                    ? new BusinessException(IdentityErrorCode.ACCOUNT_SUSPENDED, "Compte suspendu")
                    : invalidRefreshToken();
        }
        return user;
    }

    /**
     * Mot de passe oublié : nouveau mot de passe après vérification d'un OTP {@code
     * PASSWORD_RESET}. Toutes les sessions sont révoquées ; l'utilisateur se reconnecte ensuite.
     *
     * <p>Aucun code n'est envoyé pour un numéro inconnu, suspendu ou interne : la vérification de
     * l'OTP échoue alors avec {@code OTP_EXPIRED}, comme pour un code expiré (anti-énumération).
     */
    @Transactional
    public void resetPassword(String phoneE164, String otp, String newPassword, ClientInfo client) {
        AuthRateLimits.consumeForIp(rateLimiter, AuthRateLimits.RESET_PER_IP, client.ipAddress());
        rateLimiter.consume(AuthRateLimits.RESET_PER_PHONE, phoneE164);
        passwordPolicy.check(newPassword, phoneE164);
        otpService.verify(phoneE164, OtpPurpose.PASSWORD_RESET, otp);
        User user = users.findByPhoneE164(phoneE164)
                .filter(u -> u.isActive() && !u.isInternal())
                .orElseThrow(() -> new BusinessException(IdentityErrorCode.OTP_EXPIRED, "Aucun code en cours"));
        UserCredential credential = credentials
                .findByUserId(user.getId())
                .orElseThrow(() -> new BusinessException(IdentityErrorCode.OTP_EXPIRED, "Aucun code en cours"));

        Instant now = now();
        credential.changePassword(passwordEncoder.encode(newPassword), now);
        int revoked = accountService.revokeSessions(user.getId(), null, SessionRevocationReason.PASSWORD_RESET, now);
        auditLogger.record(AuditEntry.of(IdentityAuditAction.PASSWORD_RESET)
                .actor(user.getId())
                .target(TARGET_USER, user.getId())
                .after(Map.of("revokedSessions", revoked)));
    }

    /** Déconnexion de la session courante (sans effet si elle est déjà révoquée). */
    @Transactional
    public void logout(UUID userId, UUID sessionId) {
        sessions.findByIdAndUserId(sessionId, userId)
                .filter(UserSession::isActive)
                .ifPresent(session -> {
                    session.revoke(SessionRevocationReason.LOGOUT, now());
                    auditLogger.record(AuditEntry.of(IdentityAuditAction.LOGOUT)
                            .actor(userId)
                            .target(TARGET_SESSION, sessionId));
                });
    }

    private AuthTokens openSession(User user, UUID deviceId, String deviceName, ClientInfo client, Instant now) {
        UserSession session = sessions.save(
                UserSession.open(user.getId(), deviceId, deviceName, client.userAgent(), client.ipAddress(), now));
        return issueTokens(user, session, now).tokens();
    }

    /** Jetons renvoyés au client et refresh token enregistré (pour le chaînage de la rotation). */
    private record IssuedTokens(AuthTokens tokens, RefreshToken refreshToken) {}

    /** Ouvre une session du back-office (après MFA) et émet ses jetons (ADR 0005). */
    AuthTokens openAdminSession(User user, ClientInfo client, Instant now) {
        UserSession session = sessions.save(UserSession.openAdmin(
                user.getId(), client.userAgent(), client.ipAddress(), properties.adminSessionAbsoluteTtl(), now));
        return issueTokens(user, session, now).tokens();
    }

    private IssuedTokens issueTokens(User user, UserSession session, Instant now) {
        TokenService.NewRefreshToken refresh = tokenService.newRefreshToken(now);
        RefreshToken stored =
                refreshTokens.save(new RefreshToken(session.getId(), refresh.hash(), refresh.expiresAt()));
        TokenService.IssuedToken access = tokenService.issueAccessToken(user, session, now);
        return new IssuedTokens(
                new AuthTokens(
                        user.getId(),
                        session.getId(),
                        access.value(),
                        access.expiresAt(),
                        refresh.value(),
                        refresh.expiresAt()),
                stored);
    }

    private void auditLoginProblem(IdentityAuditAction action, Optional<User> user, String phoneE164, String reason) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reason", reason);
        details.put("phone", PhoneMasker.mask(phoneE164));
        AuditEntry entry = AuditEntry.of(action).after(details);
        auditLogger.record(user.map(u -> entry.target(TARGET_USER, u.getId())).orElse(entry));
    }

    /** Précision de PostgreSQL ({@code timestamptz} : microsecondes). */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(IdentityErrorCode.INVALID_CREDENTIALS, "Identifiants invalides");
    }

    private static BusinessException invalidRefreshToken() {
        return new BusinessException(IdentityErrorCode.INVALID_REFRESH_TOKEN, "Refresh token invalide");
    }
}
