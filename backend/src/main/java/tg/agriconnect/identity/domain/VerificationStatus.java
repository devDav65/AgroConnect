package tg.agriconnect.identity.domain;

/** Vérification de l'utilisateur par l'équipe AgriConnect (lot 10), distincte du statut du compte. */
public enum VerificationStatus {
    UNVERIFIED,
    PENDING,
    VERIFIED,
    REJECTED
}
