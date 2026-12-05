package tg.agriconnect.notification.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tg.agriconnect.notification.NotificationRequested;

/**
 * Écoute les demandes de notification des modules métier, après le commit de leur transaction
 * (asynchrone, transaction propre). En cas d'échec, l'événement reste dans le registre et sera
 * rejoué ; un push manqué, lui, ne l'est pas.
 */
@Component
class NotificationListener {

    private final NotificationService notifications;
    private final PushDispatcher push;

    NotificationListener(NotificationService notifications, PushDispatcher push) {
        this.notifications = notifications;
        this.push = push;
    }

    /** Notification in-app d'abord (elle fait foi), puis push éventuel (ADR 0013, décision 8). */
    @ApplicationModuleListener
    void on(NotificationRequested event) {
        notifications.record(event);
        // Après le commit : l'appel au service de push ne retient pas la transaction.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                push.deliver(event);
            }
        });
    }
}
