package tg.agriconnect.storage.infrastructure;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Stockage S3.
 *
 * @param endpoint URL vue par le backend (ex. {@code http://localhost:8333})
 * @param publicEndpoint URL vue par les clients, utilisée dans les URL pré-signées (un téléphone
 *     sur le Wi-Fi ne voit pas {@code localhost}) ; par défaut {@code endpoint}
 */
@ConfigurationProperties("app.storage")
record StorageProperties(
        URI endpoint, URI publicEndpoint, String region, String accessKey, String secretKey, String bucket) {

    StorageProperties {
        if (publicEndpoint == null || publicEndpoint.toString().isBlank()) {
            publicEndpoint = endpoint;
        }
    }
}
