package tg.agriconnect.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Premier super-admin créé au démarrage ({@code BOOTSTRAP_ADMIN_PHONE}, {@code
 * BOOTSTRAP_ADMIN_PASSWORD}). Numéro vide = rien n'est créé.
 */
@ConfigurationProperties(prefix = "app.bootstrap.admin")
public record BootstrapAdminProperties(
        @DefaultValue("") String phone,
        @DefaultValue("") String password,
        @DefaultValue("Super-administrateur") String displayName) {

    @Override
    public String toString() {
        return "BootstrapAdminProperties[displayName=" + displayName + "]";
    }
}
