package tg.agriconnect.identity.application;

import java.time.Duration;

/**
 * Textes des SMS du module identity. En français seulement ; TODO(verify) : traductions ewe et
 * kabyè validées par des locuteurs (aucune traduction inventée, CLAUDE.md §4.6).
 *
 * <p>Sans accents exprès : un seul caractère hors de l'alphabet GSM 7 bits (ê, î, ô, ç…) fait
 * passer le SMS en UCS-2, soit 70 caractères par SMS au lieu de 160 (coût et découpage).
 */
final class SmsMessages {

    private SmsMessages() {}

    static String otp(String code, Duration ttl) {
        return "AgriConnect : votre code est " + code + ". Il expire dans " + ttl.toMinutes()
                + " min. Ne le donnez a personne, meme a un agent AgriConnect.";
    }

    /** Envoyé à la place d'un code quand le numéro a déjà un compte (sans révéler l'existence à l'API). */
    static String alreadyRegistered() {
        return "AgriConnect : ce numero a deja un compte. Connectez-vous ou utilisez \"Mot de passe oublie\".";
    }
}
