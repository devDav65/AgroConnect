package tg.agriconnect.common.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration de sécurité HTTP.
 *
 * @param cors origines autorisées (vide = aucune requête cross-origin acceptée)
 * @param security options de sécurité ({@code exposeApiDocs} : documentation OpenAPI publique, dev
 *     uniquement)
 */
@ConfigurationProperties(prefix = "app")
public record AppSecurityProperties(
        @DefaultValue Cors cors, @DefaultValue Security security) {

    public record Cors(@DefaultValue List<String> allowedOrigins) {}

    public record Security(@DefaultValue("false") boolean exposeApiDocs) {}
}
