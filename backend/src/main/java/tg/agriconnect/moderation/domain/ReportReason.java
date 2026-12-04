package tg.agriconnect.moderation.domain;

import org.springframework.modulith.NamedInterface;

/** Signalements (ADR 0012) : code partagé avec le back-office. */
@NamedInterface("codes")
public enum ReportReason {
    FRAUD,
    PROHIBITED,
    WRONG_INFO,
    SPAM,
    ABUSE,
    OTHER
}
