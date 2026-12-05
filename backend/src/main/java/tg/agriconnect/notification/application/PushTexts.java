package tg.agriconnect.notification.application;

import java.util.Map;
import java.util.Optional;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationType;

/**
 * Textes des push, en français (ADR 0013, D3-A et D4-A) : seulement les types retenus, sans contenu
 * de message, montant, quantité ni numéro. Le nom affiché de l'autre partie est le seul détail.
 */
final class PushTexts {

    /** Titre et texte ; {@code %s} est remplacé par le nom de l'autre partie. */
    private record Text(String title, String body) {}

    private static final Map<NotificationType, Text> TEXTS = Map.ofEntries(
            Map.entry(NotificationType.MESSAGE_RECEIVED, new Text("Nouveau message", "%s vous a écrit.")),
            Map.entry(NotificationType.OFFER_RECEIVED, new Text("Nouvelle offre", "%s vous a fait une offre.")),
            Map.entry(
                    NotificationType.ORDER_DELIVERED,
                    new Text("Commande livrée", "%s indique avoir livré la commande.")),
            Map.entry(NotificationType.ORDER_RECEIVED, new Text("Commande reçue", "%s a confirmé la réception.")),
            Map.entry(
                    NotificationType.PAYMENT_DECLARED,
                    new Text("Paiement déclaré", "%s déclare avoir payé. Confirmez quand vous l'avez reçu.")),
            Map.entry(
                    NotificationType.PAYMENT_CONFIRMED,
                    new Text("Paiement confirmé", "%s a confirmé avoir reçu le paiement.")),
            Map.entry(NotificationType.ORDER_CANCELLED, new Text("Commande annulée", "%s a annulé la commande.")),
            Map.entry(
                    NotificationType.VERIFICATION_APPROVED,
                    new Text("Identité vérifiée", "Le badge « Vérifié » apparaît sur votre profil.")),
            Map.entry(
                    NotificationType.VERIFICATION_REJECTED,
                    new Text("Vérification refusée", "Ouvrez AgriConnect pour voir le motif.")),
            Map.entry(
                    NotificationType.DISPUTE_OPENED,
                    new Text("Litige ouvert", "Un litige a été ouvert sur une de vos commandes.")),
            Map.entry(
                    NotificationType.DISPUTE_CLOSED, new Text("Litige clos", "Un litige vous concernant a été clos.")));

    private static final String UNKNOWN_ACTOR = "Votre contact";

    private PushTexts() {}

    /** Push d'un événement, ou vide si son type reste seulement in-app. */
    static Optional<PushSender.PushMessage> of(NotificationRequested event) {
        Text text = TEXTS.get(event.type());
        if (text == null) {
            return Optional.empty();
        }
        String actor = event.actorName() == null || event.actorName().isBlank()
                ? UNKNOWN_ACTOR
                : event.actorName().strip();
        return Optional.of(new PushSender.PushMessage(
                text.title(),
                text.body().contains("%s") ? text.body().formatted(actor) : text.body(),
                Map.of(
                        "type", event.type().name(),
                        "subjectType", event.subjectType().name(),
                        "subjectId", event.subjectId().toString()),
                event.subjectId().toString()));
    }

    static boolean pushed(NotificationType type) {
        return TEXTS.containsKey(type);
    }
}
