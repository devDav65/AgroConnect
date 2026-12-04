package tg.agriconnect.moderation.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tg.agriconnect.common.security.PublicEndpoint;

@Configuration(proxyBeanMethods = false)
class ModerationWebConfig {

    /** Évaluations publiées d'un vendeur ou d'un acheteur : consultables sans compte, comme les annonces. */
    @Bean
    PublicEndpoint ratingsPublicEndpoint() {
        return PublicEndpoint.get(RatingController.USER_RATINGS);
    }
}
