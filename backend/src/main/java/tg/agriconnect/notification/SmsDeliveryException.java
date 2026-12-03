package tg.agriconnect.notification;

/** Échec d'envoi d'un SMS par le fournisseur. */
public class SmsDeliveryException extends RuntimeException {

    public SmsDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
