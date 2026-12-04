package tg.agriconnect.storage;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.storage.application.ImageProcessor;
import tg.agriconnect.storage.application.ObjectStorage;
import tg.agriconnect.storage.domain.Media;
import tg.agriconnect.storage.domain.PrivateDocument;
import tg.agriconnect.storage.domain.StorageErrorCode;
import tg.agriconnect.storage.infrastructure.PrivateDocumentRepository;

/**
 * API publique des documents privés (pièces d'identité, ADR 0012) : bucket séparé, envoi par URL
 * pré-signée, réencodage sans métadonnées, lecture par URL signée de 5 minutes, suppression.
 */
@Service
public class PrivateDocuments {

    public static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(5);
    public static final Duration READ_URL_TTL = Duration.ofMinutes(5);
    static final Duration PENDING_RETENTION = Duration.ofHours(24);
    static final RateLimitPolicy UPLOADS_PER_USER = new RateLimitPolicy("identity-upload-user", 10, Duration.ofDays(1));

    private static final Logger log = LoggerFactory.getLogger(PrivateDocuments.class);

    /** URL d'envoi : {@code PUT} avec exactement ces en-têtes. */
    public record Upload(UUID documentId, URI uploadUrl, Map<String, String> headers, Instant expiresAt) {}

    private final PrivateDocumentRepository documents;
    private final ObjectStorage storage;
    private final RateLimiter rateLimiter;

    PrivateDocuments(
            PrivateDocumentRepository documents,
            @Qualifier(ObjectStorage.PRIVATE) ObjectStorage storage,
            RateLimiter rateLimiter) {
        this.documents = documents;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
    }

    @Transactional
    public Upload startUpload(UUID ownerId, String contentType, long sizeBytes) {
        rateLimiter.consume(UPLOADS_PER_USER, ownerId.toString());
        PrivateDocument document = documents.save(new PrivateDocument(ownerId, contentType, sizeBytes));
        URI url = storage.presignPut(document.uploadKey(), contentType, sizeBytes, UPLOAD_URL_TTL);
        return new Upload(
                document.getId(),
                url,
                Map.of("Content-Type", contentType, "Content-Length", Long.toString(sizeBytes)),
                Instant.now().plus(UPLOAD_URL_TTL).truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * Vérifie le fichier envoyé (taille, type réel), le réencode sans métadonnées (EXIF, GPS) et
     * supprime l'original. Idempotent pour un document déjà prêt.
     *
     * @throws BusinessException {@code MEDIA_NOT_FOUND} (absent ou d'un autre), {@code
     *     MEDIA_NOT_UPLOADED}, {@code MEDIA_TOO_LARGE}, {@code MEDIA_INVALID_IMAGE}
     */
    @Transactional
    public void confirm(UUID ownerId, UUID documentId) {
        PrivateDocument document = documents
                .findById(documentId)
                .filter(found -> found.getOwnerId().equals(ownerId))
                .filter(found -> found.getStatus() != PrivateDocument.Status.PURGED)
                .orElseThrow(() -> new BusinessException(StorageErrorCode.MEDIA_NOT_FOUND, "Document introuvable"));
        if (document.getStatus() == PrivateDocument.Status.READY) {
            return;
        }
        byte[] data = storage.read(document.uploadKey(), Media.MAX_SIZE_BYTES)
                .orElseThrow(() -> new BusinessException(StorageErrorCode.MEDIA_NOT_UPLOADED, "Fichier non envoyé"));
        ImageProcessor.Processed processed;
        try {
            if (data.length > Media.MAX_SIZE_BYTES) {
                throw new BusinessException(StorageErrorCode.MEDIA_TOO_LARGE, "8 Mo au plus");
            }
            processed = ImageProcessor.process(data);
        } catch (BusinessException rejected) {
            storage.delete(document.uploadKey());
            throw rejected;
        }
        storage.write(document.documentKey(), processed.display(), "image/jpeg");
        storage.delete(document.uploadKey());
        document.markReady(processed.width(), processed.height(), Instant.now());
        documents.save(document);
    }

    /** URL de lecture de 5 minutes, sans cache navigateur ; {@code null} si le document n'est pas prêt (ou purgé). */
    @Transactional(readOnly = true)
    public URI readUrl(UUID documentId) {
        return documents
                .findById(documentId)
                .filter(document -> document.getStatus() == PrivateDocument.Status.READY)
                .map(document -> storage.presignGetNoStore(document.documentKey(), READ_URL_TTL))
                .orElse(null);
    }

    /** Supprime les objets des documents ; la ligne reste (statut {@code PURGED}). */
    @Transactional
    public void purge(List<UUID> documentIds) {
        Instant now = Instant.now();
        for (PrivateDocument document : documents.findAllById(documentIds)) {
            if (document.getStatus() != PrivateDocument.Status.PURGED) {
                storage.delete(document.documentKey());
                storage.delete(document.uploadKey());
                document.markPurged(now);
            }
        }
    }

    /** Supprime les envois jamais confirmés. */
    @Scheduled(initialDelayString = "PT12M", fixedDelayString = "PT1H")
    @Transactional
    public void purgeAbandonedUploads() {
        List<PrivateDocument> abandoned = documents.findTop200ByStatusAndCreatedAtBefore(
                PrivateDocument.Status.PENDING, Instant.now().minus(PENDING_RETENTION));
        Instant now = Instant.now();
        for (PrivateDocument document : abandoned) {
            storage.delete(document.uploadKey());
            document.markPurged(now);
        }
        if (!abandoned.isEmpty()) {
            log.info("Envois de documents privés abandonnés supprimés : {}", abandoned.size());
        }
    }
}
