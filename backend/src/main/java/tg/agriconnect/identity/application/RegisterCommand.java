package tg.agriconnect.identity.application;

import java.util.Set;
import java.util.UUID;
import tg.agriconnect.identity.domain.RoleCode;

/** Inscription : numéro vérifié par {@code otp}, mot de passe, profil, rôles et CGU acceptées. */
public record RegisterCommand(
        String phoneE164,
        String otp,
        String password,
        String displayName,
        Set<RoleCode> roles,
        UUID deviceId,
        String deviceName) {

    @Override
    public String toString() {
        return "RegisterCommand[roles=" + roles + "]";
    }
}
