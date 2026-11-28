package tg.agriconnect.common.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Active l'audit JPA ({@code created_at}, {@code updated_at}). Un {@code AuditorAware} fournira
 * {@code created_by} au lot 2, quand l'authentification existera.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing
class JpaAuditingConfig {}
