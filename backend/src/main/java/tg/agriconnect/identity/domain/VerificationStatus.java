package tg.agriconnect.identity.domain;

import org.springframework.modulith.NamedInterface;

/** Vérification de l'utilisateur par l'équipe AgriConnect (lot 10), distincte du statut du compte. */
@NamedInterface("codes")
public enum VerificationStatus {
    UNVERIFIED,
    PENDING,
    VERIFIED,
    REJECTED
}
