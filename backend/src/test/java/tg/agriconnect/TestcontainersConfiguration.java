package tg.agriconnect;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Conteneurs de test : mêmes images que infra/docker-compose.yml. Redis exige un mot de passe,
 * comme en dev et en prod (vérifie que tous les clients Redis, dont Bucket4j, s'authentifient).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    static final String POSTGIS_IMAGE = "postgis/postgis:18-3.7-alpine";
    static final String REDIS_IMAGE = "redis:8.8.4-alpine";
    static final String REDIS_PASSWORD = "test-only-redis-password";
    static final int REDIS_PORT = 6379;
    static final String SEAWEEDFS_IMAGE = "chrislusf/seaweedfs:4.55";
    static final int S3_PORT = 8333;
    static final String S3_ACCESS_KEY = "test-only-access";
    static final String S3_SECRET_KEY = "test-only-secret";
    static final String S3_BUCKET = "agriconnect-test";
    static final String S3_PRIVATE_BUCKET = "agriconnect-test-identity";
    /** Origine du web autorisée à envoyer une pièce d'identité au bucket privé (règle CORS). */
    static final String WEB_ORIGIN = "http://localhost:3000";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgisContainer() {
        return new PostgreSQLContainer(DockerImageName.parse(POSTGIS_IMAGE).asCompatibleSubstituteFor("postgres"));
    }

    @Bean
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>(DockerImageName.parse(REDIS_IMAGE))
                .withExposedPorts(REDIS_PORT)
                .withCommand("redis-server", "--requirepass", REDIS_PASSWORD);
    }

    /** Stockage S3 : même lancement que infra/docker-compose.yml (bucket privé créé au démarrage). */
    @Bean
    GenericContainer<?> storageContainer() {
        String config = "{\"identities\":[{\"name\":\"test\",\"credentials\":[{\"accessKey\":\""
                + S3_ACCESS_KEY + "\",\"secretKey\":\"" + S3_SECRET_KEY
                + "\"}],\"actions\":[\"Admin\",\"Read\",\"Write\",\"List\",\"Tagging\"]}]}";
        return new GenericContainer<>(DockerImageName.parse(SEAWEEDFS_IMAGE))
                .withExposedPorts(S3_PORT)
                .withCopyToContainer(Transferable.of(config), "/etc/seaweedfs/s3.json")
                .withCommand(
                        "mini",
                        "-dir=/data",
                        "-s3.config=/etc/seaweedfs/s3.json",
                        "-bucket=" + S3_BUCKET,
                        "-webdav=false",
                        "-admin.ui=false")
                .waitingFor(Wait.forHttp("/healthz").forPort(S3_PORT).forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(2));
    }

    @Bean
    DynamicPropertyRegistrar storageProperties(GenericContainer<?> storageContainer) {
        return registry -> {
            registry.add(
                    "app.storage.endpoint",
                    () -> "http://" + storageContainer.getHost() + ":" + storageContainer.getMappedPort(S3_PORT));
            registry.add("app.storage.access-key", () -> S3_ACCESS_KEY);
            registry.add("app.storage.secret-key", () -> S3_SECRET_KEY);
            registry.add("app.storage.bucket", () -> S3_BUCKET);
            registry.add("app.storage.private-bucket", () -> S3_PRIVATE_BUCKET);
            registry.add("app.storage.create-private-bucket", () -> "true");
            registry.add("app.storage.private-bucket-upload-origins", () -> WEB_ORIGIN);
        };
    }

    /** {@code @ServiceConnection} ne transmet pas de mot de passe pour un conteneur Redis générique. */
    @Bean
    DynamicPropertyRegistrar redisProperties(GenericContainer<?> redisContainer) {
        return registry -> {
            registry.add("spring.data.redis.host", redisContainer::getHost);
            registry.add("spring.data.redis.port", () -> redisContainer.getMappedPort(REDIS_PORT));
            registry.add("spring.data.redis.password", () -> REDIS_PASSWORD);
        };
    }
}
