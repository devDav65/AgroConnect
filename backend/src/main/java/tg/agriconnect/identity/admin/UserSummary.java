package tg.agriconnect.identity.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.VerificationStatus;

/** Ligne de la liste des utilisateurs : numéro partiellement masqué. */
public record UserSummary(
        UUID id,
        String displayName,
        String maskedPhone,
        List<RoleCode> roles,
        AccountStatus accountStatus,
        VerificationStatus verificationStatus,
        Instant createdAt,
        Instant lastLoginAt) {}
