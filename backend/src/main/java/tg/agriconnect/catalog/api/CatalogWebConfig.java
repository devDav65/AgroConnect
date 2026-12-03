package tg.agriconnect.catalog.api;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;
import tg.agriconnect.common.security.PublicEndpoint;

/** Lecture publique du catalogue et ETag calculé sur le corps de la réponse (304 si identique). */
@Configuration(proxyBeanMethods = false)
class CatalogWebConfig {

    @Bean
    PublicEndpoint catalogPublicEndpoint() {
        return PublicEndpoint.get(CatalogController.PATH);
    }

    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> catalogEtagFilter() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration =
                new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        registration.addUrlPatterns(CatalogController.PATH);
        registration.setName("catalogEtagFilter");
        return registration;
    }
}
