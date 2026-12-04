package tg.agriconnect.messaging.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.common.domain.BaseEntity;
import tg.agriconnect.common.domain.UuidV7;
import tg.agriconnect.common.error.BusinessException;

/** Message texte, non modifiable ; supprimé logiquement par son auteur (ADR 0011). */
@Entity
@Table(name = "messages")
public class Message extends BaseEntity {

    public static final int BODY_MAX_LENGTH = 1000;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "body", nullable = false, length = BODY_MAX_LENGTH, updatable = false)
    private String body;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "hidden_at")
    private Instant hiddenAt;

    protected Message() {}

    public Message(UUID conversationId, UUID authorId, String body) {
        super(UuidV7.randomUuid());
        String text = body == null ? "" : body.strip();
        if (text.isEmpty() || text.length() > BODY_MAX_LENGTH) {
            throw new IllegalArgumentException("Message vide ou trop long");
        }
        this.conversationId = conversationId;
        this.authorId = authorId;
        this.body = text;
    }

    /** Suppression logique par l'auteur ; sans effet si déjà supprimé. */
    public void delete(UUID actor, Instant now) {
        if (!authorId.equals(actor)) {
            throw new BusinessException(MessagingErrorCode.MESSAGE_NOT_ALLOWED, "Message d'un autre participant");
        }
        if (deletedAt == null) {
            deletedAt = now;
        }
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Masqué par la modération (ADR 0012) ; sans effet si déjà masqué. */
    public void hide(Instant now) {
        if (hiddenAt == null) {
            hiddenAt = now;
        }
    }

    public boolean isHidden() {
        return hiddenAt != null;
    }

    /** Texte d'origine, pour l'équipe de modération seulement (consultation journalisée). */
    public String originalBody() {
        return body;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    /** Texte ; {@code null} une fois supprimé ou masqué. */
    public String getBody() {
        return deletedAt == null && hiddenAt == null ? body : null;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
