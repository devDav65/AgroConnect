package tg.agriconnect.notification;

/**
 * Port d'envoi de SMS. Implémentations choisies par {@code app.sms.provider} ({@code SMS_PROVIDER}) :
 * {@code console} en dev (message écrit dans les logs, interdit en prod).
 *
 * <p>TODO(verify) : aucun fournisseur SMS réel n'est encore choisi (contrat, URL, tarifs à
 * vérifier). Tant qu'il n'existe pas, le profil {@code prod} ne démarre pas, faute d'implémentation.
 */
public interface SmsSender {

    /**
     * Envoie {@code message} au numéro {@code phoneE164} (format E.164).
     *
     * @throws SmsDeliveryException si le fournisseur refuse ou ne répond pas
     */
    void send(String phoneE164, String message);
}
