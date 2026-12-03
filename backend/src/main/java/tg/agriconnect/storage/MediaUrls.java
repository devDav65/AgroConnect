package tg.agriconnect.storage;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/** URL de lecture signées (courte durée) d'une photo prête. */
public record MediaUrls(UUID id, int width, int height, URI displayUrl, URI thumbnailUrl, Instant expiresAt) {}
