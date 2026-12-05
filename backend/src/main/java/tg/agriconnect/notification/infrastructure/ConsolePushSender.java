package tg.agriconnect.notification.infrastructure;

import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import tg.agriconnect.notification.application.PushSender;

/**
 * Push de développement (ADR 0013) : écrit dans les logs le titre, le texte et le nombre
 * d'appareils, jamais les jetons. Refusé en {@code prod}.
 */
@Component
@ConditionalOnProperty(name = "app.push.provider", havingValue = "console")
class ConsolePushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(ConsolePushSender.class);

    ConsolePushSender(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("PUSH_PROVIDER=console est interdit en prod");
        }
        log.warn("Fournisseur push « console » actif : les push sont écrits dans les logs (dev uniquement)");
    }

    @Override
    public Set<String> send(PushMessage message, List<String> tokens) {
        log.info(
                "[Push console] {} appareil(s) : « {} » — « {} » {}",
                tokens.size(),
                message.title(),
                message.body(),
                message.data());
        return Set.of();
    }
}
