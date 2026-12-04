package tg.agriconnect.storage.infrastructure;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import tg.agriconnect.storage.application.ObjectStorage;

/** Deux buckets : photos (principal) et pièces d'identité, séparé et à accès restreint (ADR 0012). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

    @Bean(destroyMethod = "close")
    @Primary
    ObjectStorage objectStorage(StorageProperties properties) {
        return new S3ObjectStorage(properties, properties.bucket());
    }

    @Bean(destroyMethod = "close")
    @Qualifier(ObjectStorage.PRIVATE)
    ObjectStorage privateObjectStorage(StorageProperties properties) {
        S3ObjectStorage storage = new S3ObjectStorage(properties, properties.privateBucket());
        if (properties.createPrivateBucket()) {
            storage.createBucketIfMissing();
        }
        if (!properties.privateBucketUploadOrigins().isEmpty()) {
            storage.allowBrowserUploads(properties.privateBucketUploadOrigins());
        }
        return storage;
    }
}
