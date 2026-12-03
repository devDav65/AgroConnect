package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;

/** Mot de passe d'un utilisateur : seule l'empreinte Argon2id est stockée (ADR 0003). */
@Entity
@Table(name = "user_credentials")
public class UserCredential extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    /** Mot de passe temporaire (admin créé par un SUPER_ADMIN) : à changer à la première connexion. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    protected UserCredential() {}

    public UserCredential(UUID userId, String passwordHash, Instant now) {
        this.userId = Objects.requireNonNull(userId, "userId");
        changePassword(passwordHash, now);
    }

    /** Mot de passe temporaire généré par le serveur, à changer à la première connexion (ADR 0005). */
    public static UserCredential temporary(UUID userId, String passwordHash, Instant now) {
        UserCredential credential = new UserCredential(userId, passwordHash, now);
        credential.mustChangePassword = true;
        return credential;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    /** Nouveau mot de passe choisi par l'utilisateur : il n'est plus temporaire. */
    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "passwordHash");
        this.passwordChangedAt = Objects.requireNonNull(now, "now");
        this.mustChangePassword = false;
    }

    /** Nouvelle empreinte du même mot de passe (paramètres de hachage renforcés), sans changer sa date. */
    public void rehash(String newPasswordHash) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "passwordHash");
    }

    /** Pas d'empreinte dans les logs, même par erreur. */
    @Override
    public String toString() {
        return "UserCredential[userId=" + userId + "]";
    }
}
