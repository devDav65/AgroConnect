package tg.agriconnect.identity.admin;

/**
 * Compte interne créé, avec son mot de passe temporaire : renvoyé une seule fois, à transmettre
 * hors plateforme, à changer à la première connexion (ADR 0005).
 */
public record CreatedAdmin(UserDetail admin, String temporaryPassword) {

    @Override
    public String toString() {
        return "CreatedAdmin[id=" + admin.id() + "]";
    }
}
