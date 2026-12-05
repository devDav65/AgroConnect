package tg.agriconnect;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Remplace les fournisseurs SMS et push par {@link RecordingSmsSender} et {@link RecordingPushSender}
 * (le profil test n'en active aucun).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestSmsConfiguration {

    @Bean
    RecordingSmsSender recordingSmsSender() {
        return new RecordingSmsSender();
    }

    /** Remplace aussi le fournisseur push (aucun dans le profil test). */
    @Bean
    RecordingPushSender recordingPushSender() {
        return new RecordingPushSender();
    }
}
