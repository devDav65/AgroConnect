package tg.agriconnect.common.infrastructure;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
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
class OpenApiConfig {}
