package tg.agriconnect.moderation.domain;

import org.springframework.modulith.NamedInterface;

/** Litiges (ADR 0012) : code partagé avec le back-office. */
@NamedInterface("codes")
public enum DisputeStatus {
    OPEN,
    RESOLVED,
    REJECTED
}
