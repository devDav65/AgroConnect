package tg.agriconnect.identity.domain;

import org.springframework.modulith.NamedInterface;

/** Statut du compte, distinct du statut de vérification. */
@NamedInterface("codes")
public enum AccountStatus {
    ACTIVE,
    SUSPENDED,
    DELETED
}
