package tg.agriconnect.identity.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.VerificationStatus;

/** Fiche d'un compte pour le back-office (numéro complet, rôles, historique des statuts). */
public record UserDetail(
        UUID id,
        String displayName,
        String phone,
        AccountStatus accountStatus,
        VerificationStatus verificationStatus,
        List<Role> roles,
        Instant phoneVerifiedAt,
        Instant createdAt,
        Instant lastLoginAt,
        int activeSessions,
        boolean mfaEnrolled,
        List<StatusChange> statusHistory) {

    /** Rôle attribué ; {@code grantedBy} {@code null} = choisi à l'inscription ou par le système. */
    public record Role(RoleCode role, Instant grantedAt, UUID grantedBy) {}

    /** {@code changedByName} : nom affiché actuel de l'auteur du changement. */
    public record StatusChange(
            AccountStatus fromStatus,
            AccountStatus toStatus,
            String reason,
            UUID changedBy,
            String changedByName,
            Instant changedAt) {}
}
