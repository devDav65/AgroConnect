package tg.agriconnect.notification.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.notification.PushPlatform;
import tg.agriconnect.notification.domain.PushDevice;
import tg.agriconnect.notification.infrastructure.PushDeviceRepository;

/**
 * Appareils qui reçoivent les push (ADR 0013, décision 6) : un par session ; un jeton déjà
 * enregistré par une autre session lui est retiré. Purge des appareils muets depuis 60 jours.
 */
@Service
public class PushDeviceService {

    static final Duration INACTIVITY = Duration.ofDays(60);

    private static final Logger log = LoggerFactory.getLogger(PushDeviceService.class);

    private final PushDeviceRepository devices;

    PushDeviceService(PushDeviceRepository devices) {
        this.devices = devices;
    }

    /** Enregistre (ou rafraîchit) l'appareil de la session {@code sessionId}. */
    @Transactional
    public void register(UUID userId, UUID sessionId, PushPlatform platform, String token) {
        Instant now = Instant.now();
        devices.findByToken(token)
                .filter(other -> !other.getSessionId().equals(sessionId))
                .ifPresent(other -> {
                    devices.delete(other);
                    devices.flush();
                });
        PushDevice device = devices.findBySessionId(sessionId)
                .filter(found -> found.getUserId().equals(userId))
                .orElse(null);
        if (device == null) {
            devices.saveAndFlush(new PushDevice(userId, sessionId, platform, token, now));
        } else {
            device.update(platform, token, now);
            devices.saveAndFlush(device);
        }
    }

    /** Retire l'appareil de la session (sans effet s'il n'y en a pas). */
    @Transactional
    public void unregister(UUID userId, UUID sessionId) {
        devices.deleteByUserIdAndSessionId(userId, sessionId);
    }

    /** Purge quotidienne des appareils qui ne se sont pas manifestés depuis 60 jours. */
    @Scheduled(initialDelayString = "PT6M", fixedDelayString = "PT24H")
    @Transactional
    public int purge() {
        int deleted = devices.deleteLastSeenBefore(Instant.now().minus(INACTIVITY));
        if (deleted > 0) {
            log.info("Appareils push inactifs purgés : {}", deleted);
        }
        return deleted;
    }
}
