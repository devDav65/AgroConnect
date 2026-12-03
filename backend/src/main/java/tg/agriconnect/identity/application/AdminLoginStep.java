package tg.agriconnect.identity.application;

/** Étape suivante de la connexion au back-office (ADR 0005). */
public enum AdminLoginStep {
    /** Mot de passe temporaire : le remplacer avant tout. */
    CHANGE_PASSWORD,
    /** Pas encore de MFA : enrôler une application d'authentification. */
    ENROLL_MFA,
    /** Saisir le code de l'application d'authentification (ou un code de secours). */
    VERIFY_MFA
}
