package tg.agriconnect.notification.application;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.PushSessions;
import tg.agriconnect.notification.domain.PushDevice;
import tg.agriconnect.notification.infrastructure.PushDeviceRepository;

/**
 * Envoi d'un push après la notification in-app (ADR 0013, décisions 3, 7 et 8) : seulement pour les
 * types retenus et les sessions actives ; les jetons refusés et les appareils de sessions révoquées
 * sont oubliés. Ne lève jamais : un push manqué n'annule pas la notification in-app.
 */
@Component
class PushDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    private final Optional<PushSender> sender;
    private final PushDeviceRepository devices;
    private final PushSessions sessions;
    private final TransactionTemplate transactions;

    PushDispatcher(
            Optional<PushSender> sender,
            PushDeviceRepository devices,
            PushSessions sessions,
            PlatformTransactionManager transactionManager) {
        this.sender = sender;
        this.devices = devices;
        this.sessions = sessions;
        // Appelé après le commit de l'écouteur : chaque accès à la base a sa propre transaction.
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void deliver(NotificationRequested event) {
        if (sender.isEmpty() || !PushTexts.pushed(event.type())) {
            return;
        }
        try {
            List<String> tokens = activeTokens(event.recipientId());
            if (tokens.isEmpty()) {
                return;
            }
            PushSender.PushMessage message = PushTexts.of(event).orElseThrow();
            Set<String> rejected = sender.get().send(message, tokens);
            if (!rejected.isEmpty()) {
                transactions.executeWithoutResult(status -> devices.deleteByTokenIn(rejected));
            }
        } catch (RuntimeException failure) {
            log.warn(
                    "Push non envoyé ({} pour {}) : {}",
                    event.type(),
                    event.recipientId(),
                    failure.getClass().getSimpleName());
        }
    }

    /** Jetons des sessions actives ; les appareils des autres sessions sont supprimés. */
    private List<String> activeTokens(UUID recipientId) {
        return transactions.execute(status -> {
            List<PushDevice> all = devices.findByUserId(recipientId);
            if (all.isEmpty()) {
                return List.of();
            }
            Set<UUID> active =
                    sessions.active(all.stream().map(PushDevice::getSessionId).toList());
            Set<UUID> ended = all.stream()
                    .map(PushDevice::getSessionId)
                    .filter(id -> !active.contains(id))
                    .collect(Collectors.toSet());
            if (!ended.isEmpty()) {
                devices.deleteBySessionIdIn(ended);
            }
            return all.stream()
                    .filter(device -> active.contains(device.getSessionId()))
                    .map(PushDevice::getToken)
                    .toList();
        });
    }
}
