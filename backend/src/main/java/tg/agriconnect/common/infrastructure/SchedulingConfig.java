package tg.agriconnect.common.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Tâches planifiées (purge des envois de photos abandonnés, expiration des annonces). Chaque
 * tâche est idempotente : elle peut tourner sur plusieurs instances sans dommage.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {}
