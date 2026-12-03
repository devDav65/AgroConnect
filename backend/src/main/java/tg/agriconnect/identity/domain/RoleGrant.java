package tg.agriconnect.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Attribution d'un rôle à un utilisateur (ligne de {@code user_roles}). Égalité par rôle. */
@Embeddable
public class RoleGrant {

    @Enumerated(EnumType.STRING)
    @Column(name = "role_code", nullable = false, length = 32)
    private RoleCode role;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    /** {@code null} : rôle choisi par l'utilisateur à l'inscription, ou attribué au démarrage. */
    @Column(name = "granted_by")
    private UUID grantedBy;

    protected RoleGrant() {}

    RoleGrant(RoleCode role, Instant grantedAt, UUID grantedBy) {
        this.role = Objects.requireNonNull(role, "role");
        this.grantedAt = Objects.requireNonNull(grantedAt, "grantedAt");
        this.grantedBy = grantedBy;
    }

    public RoleCode getRole() {
        return role;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public UUID getGrantedBy() {
        return grantedBy;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof RoleGrant other && role == other.role;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(role);
    }
}
