package tg.agriconnect.identity.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tg.agriconnect.common.security.PublicEndpoint;

/** Endpoints du module identity accessibles sans authentification. */
@Configuration(proxyBeanMethods = false)
class IdentityPublicEndpoints {

    @Bean
    PublicEndpoint authPublicEndpoints() {
        return PublicEndpoint.post(
                AuthController.BASE_PATH + "/otp",
                AuthController.BASE_PATH + "/register",
                AuthController.BASE_PATH + "/login",
                AuthController.BASE_PATH + "/refresh",
                AuthController.BASE_PATH + "/password-reset");
    }
}
