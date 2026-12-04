package tg.agriconnect.identity.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import tg.agriconnect.common.domain.BaseEntity;

/** Utilisateur, identifié par son numéro de téléphone (E.164, Togo). */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    /** Numéro togolais au format E.164 : {@code +228} suivi de 8 chiffres. */
    public static final String TOGO_PHONE_E164_REGEX = "^\\+228\\d{8}$";

    public static final Pattern TOGO_PHONE_E164 = Pattern.compile(TOGO_PHONE_E164_REGEX);

    @Column(name = "phone_e164", nullable = false, updatable = false, length = 16)
    private String phoneE164;

    @Column(name = "display_name", nullable = false, length = Limits.DISPLAY_NAME_MAX)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 16)
    private AccountStatus accountStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 16)
    private VerificationStatus verificationStatus;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** Peu de rôles par utilisateur, toujours utiles (jeton, autorisation) : chargés avec lui. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    private Set<RoleGrant> roles = new HashSet<>();

    protected User() {}

    private User(String phoneE164, String displayName) {
        this.phoneE164 = requireTogoPhone(phoneE164);
        this.displayName = requireDisplayName(displayName);
        this.accountStatus = AccountStatus.ACTIVE;
        this.verificationStatus = VerificationStatus.UNVERIFIED;
    }

    /**
     * Inscription par l'utilisateur lui-même, après vérification du numéro par OTP. Au moins un
     * rôle, uniquement parmi les rôles libres ({@link RoleCode#isSelfAssignable()}).
     */
    public static User selfRegister(String phoneE164, String displayName, Set<RoleCode> roles, Instant now) {
        Objects.requireNonNull(roles, "roles");
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("Au moins un rôle est requis");
        }
        if (!roles.stream().allMatch(RoleCode::isSelfAssignable)) {
            throw new IllegalArgumentException("Rôle non attribuable à l'inscription : " + roles);
        }
        User user = new User(phoneE164, displayName);
        user.phoneVerifiedAt = Objects.requireNonNull(now, "now");
        roles.forEach(role -> user.roles.add(new RoleGrant(role, now, null)));
        return user;
    }

    /**
     * Compte des équipes AgriConnect, créé par le système (premier super-admin) ou plus tard par
     * un admin. Numéro non vérifié par OTP : la connexion passe par le back-office avec MFA (lot 3).
     */
    public static User createInternal(
            String phoneE164, String displayName, RoleCode role, UUID grantedBy, Instant now) {
        if (!role.isInternal()) {
            throw new IllegalArgumentException("Rôle interne attendu : " + role);
        }
        User user = new User(phoneE164, displayName);
        user.roles.add(new RoleGrant(role, Objects.requireNonNull(now, "now"), grantedBy));
        return user;
    }

    public String getPhoneE164() {
        return phoneE164;
    }

    public String getDisplayName() {
        return displayName;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public Instant getPhoneVerifiedAt() {
        return phoneVerifiedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Set<RoleCode> roleCodes() {
        Set<RoleCode> codes = EnumSet.noneOf(RoleCode.class);
        roles.forEach(grant -> codes.add(grant.getRole()));
        return codes;
    }

    public Set<RoleGrant> getRoleGrants() {
        return Set.copyOf(roles);
    }

    public boolean isActive() {
        return accountStatus == AccountStatus.ACTIVE;
    }

    /** Compte des équipes AgriConnect : il se connecte uniquement par le back-office (lot 3). */
    public boolean isInternal() {
        return roles.stream().anyMatch(grant -> grant.getRole().isInternal());
    }

    /**
     * Nouveau statut de vérification (ADR 0012) : l'historique est la table des demandes de
     * vérification du module moderation.
     */
    public void changeVerification(VerificationStatus status) {
        this.verificationStatus = java.util.Objects.requireNonNull(status, "status");
    }

    /** Suspend le compte actif (motif et historique gérés par le service). */
    public void suspend() {
        if (accountStatus != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Seul un compte actif peut être suspendu");
        }
        this.accountStatus = AccountStatus.SUSPENDED;
    }

    /** Réactive un compte suspendu. */
    public void reactivate() {
        if (accountStatus != AccountStatus.SUSPENDED) {
            throw new IllegalStateException("Seul un compte suspendu peut être réactivé");
        }
        this.accountStatus = AccountStatus.ACTIVE;
    }

    public boolean hasRole(RoleCode role) {
        return roles.stream().anyMatch(grant -> grant.getRole() == role);
    }

    /** Retire un rôle. Le compte garde toujours au moins un rôle. */
    public void revokeRole(RoleCode role) {
        if (!hasRole(role)) {
            throw new IllegalArgumentException("Rôle absent : " + role);
        }
        if (roles.size() == 1) {
            throw new IllegalStateException("Un compte garde au moins un rôle");
        }
        roles.removeIf(grant -> grant.getRole() == role);
    }

    /** Remplace le rôle interne d'un compte des équipes AgriConnect (un seul rôle interne à la fois). */
    public void replaceInternalRole(RoleCode role, UUID grantedBy, Instant now) {
        if (!role.isInternal() || !isInternal()) {
            throw new IllegalArgumentException("Rôle interne et compte interne attendus");
        }
        roles.removeIf(grant -> grant.getRole().isInternal());
        roles.add(new RoleGrant(role, Objects.requireNonNull(now, "now"), grantedBy));
    }

    /** Attribue un rôle (sans effet s'il est déjà présent). */
    public void grantRole(RoleCode role, UUID grantedBy, Instant now) {
        roles.add(new RoleGrant(role, now, grantedBy));
    }

    public void rename(String newDisplayName) {
        this.displayName = requireDisplayName(newDisplayName);
    }

    public void recordLogin(Instant now) {
        this.lastLoginAt = Objects.requireNonNull(now, "now");
    }

    private static String requireTogoPhone(String phone) {
        if (phone == null || !TOGO_PHONE_E164.matcher(phone).matches()) {
            throw new IllegalArgumentException("Numéro togolais E.164 attendu (+228XXXXXXXX)");
        }
        return phone;
    }

    private static String requireDisplayName(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > Limits.DISPLAY_NAME_MAX) {
            throw new IllegalArgumentException("Nom affiché : 1 à " + Limits.DISPLAY_NAME_MAX + " caractères");
        }
        return trimmed;
    }
}
