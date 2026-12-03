package tg.agriconnect.messaging.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tg.agriconnect.common.idempotency.IdempotentEndpoint;

@Configuration(proxyBeanMethods = false)
class MessagingWebConfig {

    @Bean
    IdempotentEndpoint messageIdempotency() {
        return IdempotentEndpoint.post(MessagingController.MESSAGES);
    }
}
