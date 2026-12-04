package tg.agriconnect.storage.infrastructure;

import java.net.URI;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Stockage S3.
 *
 * @param endpoint URL vue par le backend (ex. {@code http://localhost:8333})
 * @param publicEndpoint URL vue par les clients, utilisée dans les URL pré-signées (un téléphone
 *     sur le Wi-Fi ne voit pas {@code localhost}) ; par défaut {@code endpoint}
 * @param privateBucket bucket séparé des pièces d'identité (ADR 0012), jamais celui des photos
 * @param createPrivateBucket crée {@code privateBucket} au démarrage s'il manque (dev et tests)
 * @param privateBucketUploadOrigins origines web autorisées (règle CORS, méthode PUT seulement) à
 *     envoyer une pièce d'identité directement au bucket privé ; posée au démarrage en dev, vide
 *     sinon (en prod, le bucket est provisionné à part)
 */
@ConfigurationProperties("app.storage")
record StorageProperties(
        URI endpoint,
        URI publicEndpoint,
        String region,
        String accessKey,
        String secretKey,
        String bucket,
        String privateBucket,
        boolean createPrivateBucket,
        List<String> privateBucketUploadOrigins) {

    StorageProperties {
        privateBucketUploadOrigins = privateBucketUploadOrigins == null
                ? List.of()
                : privateBucketUploadOrigins.stream()
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .toList();
        if (publicEndpoint == null || publicEndpoint.toString().isBlank()) {
            publicEndpoint = endpoint;
        }
        if (privateBucket == null || privateBucket.isBlank() || privateBucket.equals(bucket)) {
            throw new IllegalStateException("app.storage.private-bucket : bucket distinct de celui des photos requis");
        }
    }
}
