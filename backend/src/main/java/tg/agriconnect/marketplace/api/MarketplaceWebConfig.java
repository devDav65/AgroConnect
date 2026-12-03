package tg.agriconnect.marketplace.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tg.agriconnect.common.idempotency.IdempotentEndpoint;
import tg.agriconnect.common.security.PublicEndpoint;

@Configuration(proxyBeanMethods = false)
class MarketplaceWebConfig {

    /** Recherche et fiche d'une annonce publiée : sans compte (ADR 0007). */
    @Bean
    PublicEndpoint listingsPublicEndpoint() {
        return PublicEndpoint.get(ListingController.LISTINGS, ListingController.LISTINGS + "/{id}");
    }

    @Bean
    IdempotentEndpoint listingCreationIdempotency() {
        return IdempotentEndpoint.post(ListingController.LISTINGS);
    }

    @Bean
    IdempotentEndpoint purchaseRequestCreationIdempotency() {
        return IdempotentEndpoint.post(PurchaseRequestController.REQUESTS);
    }
}
