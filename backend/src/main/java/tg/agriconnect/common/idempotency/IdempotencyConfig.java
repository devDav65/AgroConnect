package tg.agriconnect.common.idempotency;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class IdempotencyConfig {

    /** Après la chaîne Spring Security (ordre -100) : l'utilisateur est déjà authentifié. */
    static final int ORDER = 0;

    @Bean
    FilterRegistrationBean<IdempotencyFilter> idempotencyFilter(
            StringRedisTemplate redis, JsonMapper jsonMapper, ObjectProvider<IdempotentEndpoint> endpoints) {
        FilterRegistrationBean<IdempotencyFilter> registration = new FilterRegistrationBean<>(new IdempotencyFilter(
                redis, jsonMapper, endpoints.orderedStream().toList()));
        registration.setOrder(ORDER);
        registration.setName("idempotencyFilter");
        return registration;
    }
}
