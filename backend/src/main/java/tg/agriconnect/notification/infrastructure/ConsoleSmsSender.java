package tg.agriconnect.notification.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import tg.agriconnect.common.logging.PhoneMasker;
import tg.agriconnect.notification.SmsSender;

/**
 * Fournisseur SMS de développement : écrit le message (donc l'OTP) dans les logs au lieu de
 * l'envoyer. Refuse de démarrer en profil {@code prod} (CLAUDE.md §5).
 */
@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "console")
class ConsoleSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(ConsoleSmsSender.class);

    ConsoleSmsSender(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "SMS_PROVIDER=console est interdit en prod : il écrirait les codes OTP dans les logs");
        }
        log.warn("Fournisseur SMS « console » actif : les SMS (et les OTP) sont écrits dans les logs (dev uniquement)");
    }

    @Override
    public void send(String phoneE164, String message) {
        log.info("[SMS console] à {} : {}", PhoneMasker.mask(phoneE164), message);
    }
}
