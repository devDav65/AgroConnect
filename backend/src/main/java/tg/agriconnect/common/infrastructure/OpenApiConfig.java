package tg.agriconnect.common.infrastructure;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/** Métadonnées du contrat OpenAPI (Swagger UI en dev, client TypeScript généré). */
@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info =
                @Info(
                        title = "AgriConnect Togo API",
                        version = "v1",
                        description =
                                "API REST d'AgriConnect Togo. Erreurs au format RFC 9457 avec un champ `code` métier."))
@SecurityScheme(
        name = OpenApiConfig.BEARER,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Access token (15 min) obtenu par /api/v1/auth/login, /register ou /refresh.")
public class OpenApiConfig {

    /** Nom du schéma de sécurité, à référencer par {@code @SecurityRequirement(name = BEARER)}. */
    public static final String BEARER = "bearerAuth";
}
