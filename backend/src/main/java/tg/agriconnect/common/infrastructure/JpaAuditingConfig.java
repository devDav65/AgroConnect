package tg.agriconnect.common.infrastructure;

import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import tg.agriconnect.common.security.CurrentActor;

/**
 * Active l'audit JPA : {@code created_at}, {@code updated_at} et {@code created_by} (utilisateur
 * authentifié de la requête, vide pour une action anonyme comme l'inscription).
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
class JpaAuditingConfig {

    @Bean
    AuditorAware<UUID> auditorAware() {
        return CurrentActor::id;
    }
}
