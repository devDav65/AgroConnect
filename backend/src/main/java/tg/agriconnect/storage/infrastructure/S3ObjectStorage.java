package tg.agriconnect.storage.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import tg.agriconnect.storage.application.ObjectStorage;

/**
 * Implémentation S3 (accès par chemin, compatible SeaweedFS et fournisseurs S3), une instance par
 * bucket : photos (bean principal) et pièces d'identité ({@link StorageConfig}).
 */
class S3ObjectStorage implements ObjectStorage, AutoCloseable {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    S3ObjectStorage(StorageProperties properties, String bucket) {
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        Region region = Region.of(properties.region());
        this.bucket = bucket;
        this.client = S3Client.builder()
                .endpointOverride(properties.endpoint())
                .region(region)
                .credentialsProvider(credentials)
                .forcePathStyle(true)
                // Sommes de contrôle seulement quand l'API les exige (compatibilité S3 hors AWS).
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .build();
        this.presigner = S3Presigner.builder()
                .endpointOverride(properties.publicEndpoint())
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(
                        S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @Override
    public URI presignPut(String key, String contentType, long contentLength, Duration ttl) {
        try {
            return presigner
                    .presignPutObject(r -> r.signatureDuration(ttl)
                            .putObjectRequest(o -> o.bucket(bucket)
                                    .key(key)
                                    .contentType(contentType)
                                    .contentLength(contentLength)))
                    .url()
                    .toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public URI presignGet(String key, Duration ttl) {
        return presignGet(ttl, o -> o.bucket(bucket).key(key));
    }

    @Override
    public URI presignGetNoStore(String key, Duration ttl) {
        return presignGet(ttl, o -> o.bucket(bucket).key(key).responseCacheControl("no-store"));
    }

    private URI presignGet(Duration ttl, Consumer<GetObjectRequest.Builder> request) {
        try {
            return presigner
                    .presignGetObject(r -> r.signatureDuration(ttl).getObjectRequest(request))
                    .url()
                    .toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Optional<byte[]> read(String key, long maxBytes) {
        try (InputStream input = client.getObject(r -> r.bucket(bucket).key(key))) {
            return Optional.of(input.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1)));
        } catch (NoSuchKeyException missing) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void write(String key, byte[] content, String contentType) {
        client.putObject(r -> r.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(content));
    }

    @Override
    public void delete(String key) {
        client.deleteObject(r -> r.bucket(bucket).key(key));
    }

    /** Crée le bucket s'il n'existe pas (dev et tests ; en prod, il est provisionné à part). */
    void createBucketIfMissing() {
        try {
            client.headBucket(r -> r.bucket(bucket));
        } catch (NoSuchBucketException missing) {
            client.createBucket(r -> r.bucket(bucket));
        } catch (S3Exception e) {
            if (e.statusCode() != 404) {
                throw e;
            }
            client.createBucket(r -> r.bucket(bucket));
        }
    }

    /**
     * Règle CORS du bucket : seules {@code origins} peuvent y envoyer un fichier (PUT par URL
     * pré-signée, en-tête Content-Type). Remplace toute règle existante.
     */
    void allowBrowserUploads(List<String> origins) {
        client.putBucketCors(r -> r.bucket(bucket)
                .corsConfiguration(c -> c.corsRules(CORSRule.builder()
                        .allowedOrigins(origins)
                        .allowedMethods("PUT")
                        .allowedHeaders("content-type")
                        .maxAgeSeconds(600)
                        .build())));
    }

    @Override
    public void close() {
        presigner.close();
        client.close();
    }
}
