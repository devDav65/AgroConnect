package tg.agriconnect.common.security;

import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sécurité HTTP de base : API sans état, tout est refusé par défaut sauf {@code /actuator/health}
 * (et la documentation OpenAPI si {@code app.security.expose-api-docs=true}, profil dev). CORS
 * limité aux origines configurées, en-têtes de sécurité (CSP, HSTS, nosniff, frame-ancestors).
 *
 * <p>Authentification par jeton Bearer (JWT, ADR 0003) : le décodeur et la conversion jeton →
 * droits sont fournis par le module identity (bean {@code JwtDecoder} et {@code Converter<Jwt, …>}).
 * Les endpoints publics sont déclarés par les modules ({@link PublicEndpoint}). Contrôle des
 * permissions sur chaque endpoint par {@code @PreAuthorize}.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

    private static final String[] API_DOCS_PATHS = {
        "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
    };

    /** Documentation OpenAPI : chaîne dédiée (CSP compatible Swagger UI), active seulement en dev. */
    @Bean
    @Order(1)
    SecurityFilterChain apiDocsSecurityFilterChain(
            HttpSecurity http, AppSecurityProperties properties, JsonMapper jsonMapper) throws Exception {
        http.securityMatcher(API_DOCS_PATHS)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                + "frame-ancestors 'none'; object-src 'none'; base-uri 'none'")))
                .authorizeHttpRequests(auth -> {
                    if (properties.security().exposeApiDocs()) {
                        auth.anyRequest().permitAll();
                    } else {
                        auth.anyRequest().denyAll();
                    }
                });
        return problemDetailsExceptionHandling(http, jsonMapper).build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JsonMapper jsonMapper,
            List<PublicEndpoint> publicEndpoints,
            Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter)
            throws Exception {
        ProblemDetailsSecurityHandler handler = new ProblemDetailsSecurityHandler(jsonMapper);
        http.csrf(csrf -> csrf.disable()) // API sans état, sans cookie de session : pas de CSRF
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .headers(headers -> headers.contentSecurityPolicy(
                                csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true)
                                .maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
                        .referrerPolicy(
                                referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .oauth2ResourceServer(
                        oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                                .authenticationEntryPoint(handler)
                                .accessDeniedHandler(handler))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                            .permitAll()
                            .requestMatchers("/error")
                            .permitAll();
                    publicEndpoints.forEach(endpoint -> auth.requestMatchers(
                                    endpoint.method(), endpoint.patterns().toArray(String[]::new))
                            .permitAll());
                    // Back-office : jeton admin obligatoire, un jeton utilisateur reçoit 403 (ADR 0005).
                    auth.requestMatchers(AdminApi.PATH_PATTERN).hasAuthority(AdminApi.AUTHORITY);
                    auth.anyRequest().authenticated();
                });
        return problemDetailsExceptionHandling(http, jsonMapper).build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppSecurityProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.cors().allowedOrigins().stream()
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        config.addAllowedMethod(HttpMethod.GET);
        config.addAllowedMethod(HttpMethod.POST);
        config.addAllowedMethod(HttpMethod.PUT);
        config.addAllowedMethod(HttpMethod.PATCH);
        config.addAllowedMethod(HttpMethod.DELETE);
        config.addAllowedHeader("Authorization");
        config.addAllowedHeader("Content-Type");
        config.addAllowedHeader("Idempotency-Key");
        config.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static HttpSecurity problemDetailsExceptionHandling(HttpSecurity http, JsonMapper jsonMapper)
            throws Exception {
        ProblemDetailsSecurityHandler handler = new ProblemDetailsSecurityHandler(jsonMapper);
        return http.exceptionHandling(
                exceptions -> exceptions.authenticationEntryPoint(handler).accessDeniedHandler(handler));
    }
}
