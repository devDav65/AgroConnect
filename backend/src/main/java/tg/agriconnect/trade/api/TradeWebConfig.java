package tg.agriconnect.trade.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tg.agriconnect.common.idempotency.IdempotentEndpoint;

@Configuration(proxyBeanMethods = false)
class TradeWebConfig {

    @Bean
    IdempotentEndpoint offerIdempotency() {
        return IdempotentEndpoint.post(NegotiationController.NEGOTIATIONS, NegotiationController.OFFERS);
    }
}
