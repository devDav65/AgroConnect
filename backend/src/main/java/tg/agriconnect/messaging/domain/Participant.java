package tg.agriconnect.messaging.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Participant d'une conversation ; {@code lastReadAt} = accusé de lecture. */
@Entity
@Table(name = "conversation_participants")
public class Participant {

    @Embeddable
    public record Key(
            @Column(name = "conversation_id", nullable = false)
            UUID conversationId,

            @Column(name = "user_id", nullable = false) UUID userId)
            implements Serializable {}

    @EmbeddedId
    private Key key;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    protected Participant() {}

    public Participant(UUID conversationId, UUID userId) {
        this.key = new Key(conversationId, userId);
    }

    public Key getKey() {
        return key;
    }

    public Instant getLastReadAt() {
        return lastReadAt;
    }
}
