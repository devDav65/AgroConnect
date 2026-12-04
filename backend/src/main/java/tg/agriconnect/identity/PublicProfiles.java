package tg.agriconnect.identity;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.identity.application.IdentityErrorCode;
import tg.agriconnect.identity.domain.User;
import tg.agriconnect.identity.domain.VerificationStatus;
import tg.agriconnect.identity.infrastructure.UserRepository;

/**
 * API publique de l'identité pour l'affichage d'un utilisateur à d'autres (vendeur d'une annonce)
 * : jamais le numéro de téléphone.
 */
@Service
public class PublicProfiles {

    private final UserRepository users;

    PublicProfiles(UserRepository users) {
        this.users = users;
    }

    /** {@code active} : compte actif (ni suspendu ni supprimé). */
    public record PublicProfile(UUID id, String displayName, boolean verified, boolean active) {}

    @Transactional(readOnly = true)
    public Map<UUID, PublicProfile> of(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return users.findAllById(userIds).stream()
                .map(PublicProfiles::toProfile)
                .collect(Collectors.toMap(PublicProfile::id, Function.identity()));
    }

    /**
     * Compte utilisateur existant (pas un compte interne), par exemple pour un signalement.
     *
     * @throws BusinessException {@code 404 USER_NOT_FOUND}
     */
    @Transactional(readOnly = true)
    public PublicProfile requireUserAccount(UUID userId) {
        return users.findById(userId)
                .filter(user -> !user.isInternal())
                .map(PublicProfiles::toProfile)
                .orElseThrow(() -> new BusinessException(IdentityErrorCode.USER_NOT_FOUND, "Utilisateur introuvable"));
    }

    private static PublicProfile toProfile(User user) {
        return new PublicProfile(
                user.getId(),
                user.getDisplayName(),
                user.getVerificationStatus() == VerificationStatus.VERIFIED,
                user.isActive());
    }
}
