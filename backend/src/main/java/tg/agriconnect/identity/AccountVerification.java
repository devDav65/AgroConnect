package tg.agriconnect.identity;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.identity.domain.VerificationStatus;
import tg.agriconnect.identity.infrastructure.UserRepository;

/**
 * API publique du statut de vérification d'un compte (ADR 0012), utilisée par le module
 * moderation qui porte les demandes, les pièces et les décisions.
 */
@Service
public class AccountVerification {

    private final UserRepository users;

    AccountVerification(UserRepository users) {
        this.users = users;
    }

    /** Statut actuel ; {@code null} si le compte n'existe pas. */
    @Transactional(readOnly = true)
    public VerificationStatus status(UUID userId) {
        return users.findById(userId).map(user -> user.getVerificationStatus()).orElse(null);
    }

    @Transactional
    public void change(UUID userId, VerificationStatus status) {
        users.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Compte inconnu"))
                .changeVerification(status);
    }
}
