package tg.agriconnect.storage;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tg.agriconnect.storage.application.MediaService;

/**
 * API publique du module pour les modules qui attachent des photos (annonces) : vérification de
 * propriété et URL de lecture.
 */
@Service
public class MediaAttachments {

    private final MediaService mediaService;

    MediaAttachments(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    /**
     * Vérifie que chaque média existe, appartient à {@code ownerId} et est prêt.
     *
     * @throws tg.agriconnect.common.error.BusinessException {@code MEDIA_NOT_FOUND} (absent ou
     *     appartenant à un autre) ou {@code MEDIA_NOT_READY}
     */
    public void requireReadyAndOwned(UUID ownerId, Collection<UUID> mediaIds) {
        mediaService.requireReadyAndOwned(ownerId, mediaIds);
    }

    /** URL signées des médias prêts, dans l'ordre demandé (les absents sont ignorés). */
    public List<MediaUrls> urls(List<UUID> mediaIds) {
        return mediaService.urls(mediaIds);
    }

    /** URL signées pour plusieurs listes de médias (une seule requête en base). */
    public Map<UUID, MediaUrls> urlsById(Collection<UUID> mediaIds) {
        return mediaService.urlsById(mediaIds);
    }
}
