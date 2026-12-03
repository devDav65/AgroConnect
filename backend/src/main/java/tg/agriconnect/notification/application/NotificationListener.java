package tg.agriconnect.notification.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import tg.agriconnect.notification.NotificationRequested;

/**
 * Écoute les demandes de notification des modules métier, après le commit de leur transaction
 * (asynchrone, transaction propre). En cas d'échec, l'événement reste dans le registre et sera
 * rejoué.
 */
@Component
class NotificationListener {

    private final NotificationService notifications;

    NotificationListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @ApplicationModuleListener
    void on(NotificationRequested event) {
        notifications.record(event);
    }
}
