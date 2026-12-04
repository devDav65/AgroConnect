package tg.agriconnect.common.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Traitement asynchrone des événements entre modules ({@code @ApplicationModuleListener}, ADR
 * 0011) : une notification est créée après le commit, sans ralentir ni faire échouer l'action
 * métier ; le registre d'événements la rejoue en cas d'échec.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfig {}
