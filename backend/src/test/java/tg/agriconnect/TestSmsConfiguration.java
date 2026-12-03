package tg.agriconnect;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Remplace le fournisseur SMS par {@link RecordingSmsSender} (le profil test n'en active aucun). */
@TestConfiguration(proxyBeanMethods = false)
public class TestSmsConfiguration {

    @Bean
    RecordingSmsSender recordingSmsSender() {
        return new RecordingSmsSender();
    }
}
