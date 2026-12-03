package tg.agriconnect.storage.application;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.storage.MediaUrls;
import tg.agriconnect.storage.domain.Media;
import tg.agriconnect.storage.domain.MediaStatus;
import tg.agriconnect.storage.domain.StorageErrorCode;
import tg.agriconnect.storage.infrastructure.MediaRepository;

/** Envoi et traitement des photos (ADR 0007). */
@Service
public class MediaService {

    public static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(5);
    public static final Duration READ_URL_TTL = Duration.ofMinutes(15);
    /** Envois non confirmés supprimés après ce délai. */
    static final Duration PENDING_RETENTION = Duration.ofHours(24);

    static final RateLimitPolicy UPLOADS_PER_USER = new RateLimitPolicy("media-upload-user", 60, Duration.ofHours(1));

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final MediaRepository mediaRepository;
    private final ObjectStorage storage;
    private final RateLimiter rateLimiter;

    MediaService(MediaRepository mediaRepository, ObjectStorage storage, RateLimiter rateLimiter) {
        this.mediaRepository = mediaRepository;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
    }

    /** URL d'envoi : le client fait un {@code PUT} avec exactement ce type et cette taille. */
    public record Upload(Media media, URI uploadUrl, Instant expiresAt) {}

    @Transactional
    public Upload startUpload(UUID ownerId, String contentType, long sizeBytes) {
        rateLimiter.consume(UPLOADS_PER_USER, ownerId.toString());
        Media media = mediaRepository.save(new Media(ownerId, contentType, sizeBytes));
        URI url = storage.presignPut(media.uploadKey(), contentType, sizeBytes, UPLOAD_URL_TTL);
        return new Upload(media, url, Instant.now().plus(UPLOAD_URL_TTL).truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * Vérifie le fichier envoyé (taille, type réel), le réencode sans métadonnées et supprime
     * l'original. Idempotent : un média déjà prêt est renvoyé tel quel.
     */
    @Transactional
    public Media confirm(UUID ownerId, UUID mediaId) {
        Media media = owned(ownerId, mediaId);
        if (media.isReady()) {
            return media;
        }
        byte[] data = storage.read(media.uploadKey(), Media.MAX_SIZE_BYTES)
                .orElseThrow(() -> new BusinessException(StorageErrorCode.MEDIA_NOT_UPLOADED, "Fichier non envoyé"));
        ImageProcessor.Processed processed;
        try {
            if (data.length > Media.MAX_SIZE_BYTES) {
                throw new BusinessException(StorageErrorCode.MEDIA_TOO_LARGE, "8 Mo au plus");
            }
            processed = ImageProcessor.process(data);
        } catch (BusinessException rejected) {
            // Fichier refusé : supprimé, le client peut envoyer un autre fichier sur une nouvelle URL.
            storage.delete(media.uploadKey());
            throw rejected;
        }
        storage.write(media.displayKey(), processed.display(), "image/jpeg");
        storage.write(media.thumbnailKey(), processed.thumbnail(), "image/jpeg");
        storage.delete(media.uploadKey());
        media.markReady(
                processed.width(),
                processed.height(),
                processed.display().length,
                processed.thumbnail().length,
                Instant.now());
        return media;
    }

    @Transactional(readOnly = true)
    public MediaUrls urlsOf(UUID ownerId, UUID mediaId) {
        Media media = owned(ownerId, mediaId);
        if (!media.isReady()) {
            throw new BusinessException(StorageErrorCode.MEDIA_NOT_READY, "Photo pas encore confirmée");
        }
        return toUrls(media);
    }

    @Transactional(readOnly = true)
    public void requireReadyAndOwned(UUID ownerId, Collection<UUID> mediaIds) {
        Map<UUID, Media> found = mediaRepository.findByIdIn(new HashSet<>(mediaIds)).stream()
                .collect(Collectors.toMap(Media::getId, Function.identity()));
        for (UUID id : mediaIds) {
            Media media = found.get(id);
            if (media == null || !media.getOwnerId().equals(ownerId)) {
                throw new BusinessException(StorageErrorCode.MEDIA_NOT_FOUND, "Photo introuvable");
            }
            if (!media.isReady()) {
                throw new BusinessException(StorageErrorCode.MEDIA_NOT_READY, "Photo pas encore confirmée");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<MediaUrls> urls(List<UUID> mediaIds) {
        Map<UUID, MediaUrls> byId = urlsById(mediaIds);
        return mediaIds.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, MediaUrls> urlsById(Collection<UUID> mediaIds) {
        if (mediaIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, MediaUrls> result = new LinkedHashMap<>();
        for (Media media : mediaRepository.findByIdIn(new HashSet<>(mediaIds))) {
            if (media.isReady()) {
                result.put(media.getId(), toUrls(media));
            }
        }
        return result;
    }

    /** Supprime les envois jamais confirmés (objet et ligne). */
    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT1H")
    @Transactional
    public void purgeAbandonedUploads() {
        Instant before = Instant.now().minus(PENDING_RETENTION);
        List<Media> abandoned = mediaRepository.findTop200ByStatusAndCreatedAtBefore(MediaStatus.PENDING, before);
        for (Media media : abandoned) {
            storage.delete(media.uploadKey());
        }
        mediaRepository.deleteAll(abandoned);
        if (!abandoned.isEmpty()) {
            log.info("Envois de photos abandonnés supprimés : {}", abandoned.size());
        }
    }

    private Media owned(UUID ownerId, UUID mediaId) {
        return mediaRepository
                .findById(mediaId)
                .filter(media -> media.getOwnerId().equals(ownerId))
                .orElseThrow(() -> new BusinessException(StorageErrorCode.MEDIA_NOT_FOUND, "Photo introuvable"));
    }

    private MediaUrls toUrls(Media media) {
        return new MediaUrls(
                media.getId(),
                media.getWidth(),
                media.getHeight(),
                storage.presignGet(media.displayKey(), READ_URL_TTL),
                storage.presignGet(media.thumbnailKey(), READ_URL_TTL),
                Instant.now().plus(READ_URL_TTL).truncatedTo(ChronoUnit.SECONDS));
    }
}
