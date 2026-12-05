package tg.agriconnect.notification.application;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Port d'envoi des push (ADR 0013, D1-A). Implémentations choisies par {@code app.push.provider}
 * ({@code PUSH_PROVIDER}) : {@code console} (dev) ou {@code fcm}. Sans fournisseur, aucun push.
 */
public interface PushSender {

    /**
     * Envoie {@code message} aux jetons {@code tokens} ; renvoie les jetons refusés définitivement
     * (appareil désinscrit ou jeton invalide), à oublier. Une panne du service lève une exception.
     */
    Set<String> send(PushMessage message, List<String> tokens);

    /**
     * Push à afficher : texte générique (ADR 0013, D4-A) ; {@code data} ne contient que le type et
     * le sujet ; {@code tag} regroupe sur le téléphone les push d'un même sujet.
     */
    record PushMessage(String title, String body, Map<String, String> data, String tag) {}
}
