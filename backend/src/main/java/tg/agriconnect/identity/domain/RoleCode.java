package tg.agriconnect.identity.domain;

import org.springframework.modulith.NamedInterface;

/**
 * Rôles (CLAUDE.md §6), alignés sur le référentiel {@code roles} (migration V4). Un utilisateur
 * peut en avoir plusieurs.
 */
@NamedInterface("codes")
public enum RoleCode {
    PRODUCER(Kind.SELF_ASSIGNABLE),
    BUYER(Kind.SELF_ASSIGNABLE),
    SUPPLIER(Kind.SELF_ASSIGNABLE),
    TRANSPORTER(Kind.SELF_ASSIGNABLE),
    /** Attribué par un admin après vérification (back-office, lot 3). */
    COOPERATIVE_MANAGER(Kind.ADMIN_GRANTED),
    EXPERT(Kind.ADMIN_GRANTED),
    FINANCIAL_PARTNER(Kind.ADMIN_GRANTED),
    /** Rôles internes : équipes AgriConnect, back-office uniquement. */
    SUPER_ADMIN(Kind.INTERNAL),
    ADMIN(Kind.INTERNAL),
    MODERATOR(Kind.INTERNAL),
    SUPPORT(Kind.INTERNAL);

    private enum Kind {
        SELF_ASSIGNABLE,
        ADMIN_GRANTED,
        INTERNAL
    }

    private final Kind kind;

    RoleCode(Kind kind) {
        this.kind = kind;
    }

    /** Peut être choisi par l'utilisateur lui-même à l'inscription. */
    public boolean isSelfAssignable() {
        return kind == Kind.SELF_ASSIGNABLE;
    }

    /** Attribué par un admin depuis le back-office (vérification préalable hors plateforme). */
    public boolean isAdminGranted() {
        return kind == Kind.ADMIN_GRANTED;
    }

    /** Rôle des équipes AgriConnect (connexion par le back-office seulement). */
    public boolean isInternal() {
        return kind == Kind.INTERNAL;
    }
}
