package tg.agriconnect.messaging;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.messaging.domain.Message;
import tg.agriconnect.messaging.domain.MessagingErrorCode;
import tg.agriconnect.messaging.infrastructure.ConversationRepository;
import tg.agriconnect.messaging.infrastructure.MessageRepository;

/**
 * API publique de la messagerie pour la modération (ADR 0012) : message signalable par l'autre
 * participant, contexte (le message et les 5 précédents), masquage.
 */
@Service
public class MessageModeration {

    public static final int CONTEXT_SIZE = 5;

    /** Message tel que l'équipe le voit : texte d'origine, même supprimé ou masqué. */
    public record ContextMessage(
            UUID id,
            UUID authorId,
            String body,
            boolean deleted,
            boolean hidden,
            Instant createdAt,
            boolean reported) {}

    private final MessageRepository messages;
    private final ConversationRepository conversations;

    MessageModeration(MessageRepository messages, ConversationRepository conversations) {
        this.messages = messages;
        this.conversations = conversations;
    }

    /**
     * Auteur d'un message que {@code reporter} peut signaler : participant de la conversation,
     * message ni supprimé ni masqué ({@code 404 MESSAGE_NOT_FOUND} sinon).
     */
    @Transactional(readOnly = true)
    public UUID authorFor(UUID reporter, UUID messageId) {
        Message message = messages.findById(messageId)
                .filter(found -> !found.isDeleted() && !found.isHidden())
                .filter(found -> conversations
                        .findById(found.getConversationId())
                        .map(conversation -> conversation.isParticipant(reporter))
                        .orElse(false))
                .orElseThrow(MessageModeration::notFound);
        return message.getAuthorId();
    }

    /** Le message et les {@value #CONTEXT_SIZE} précédents de la conversation, du plus ancien au plus récent. */
    @Transactional(readOnly = true)
    public List<ContextMessage> context(UUID messageId) {
        Optional<Message> found = messages.findById(messageId);
        if (found.isEmpty()) {
            return List.of();
        }
        Message reported = found.get();
        List<Message> previous = new ArrayList<>(messages.findByConversationIdAndCreatedAtBeforeOrderByCreatedAtDesc(
                reported.getConversationId(), reported.getCreatedAt(), PageRequest.of(0, CONTEXT_SIZE)));
        Collections.reverse(previous);
        List<ContextMessage> context = new ArrayList<>();
        previous.forEach(message -> context.add(toContext(message, false)));
        context.add(toContext(reported, true));
        return context;
    }

    /** Masque le message (texte retiré pour les participants) ; sans effet s'il l'est déjà. */
    @Transactional
    public void hide(UUID messageId) {
        Message message = messages.findById(messageId).orElseThrow(MessageModeration::notFound);
        message.hide(Instant.now());
        messages.saveAndFlush(message);
    }

    private static ContextMessage toContext(Message message, boolean reported) {
        return new ContextMessage(
                message.getId(),
                message.getAuthorId(),
                message.originalBody(),
                message.isDeleted(),
                message.isHidden(),
                message.getCreatedAt(),
                reported);
    }

    private static BusinessException notFound() {
        return new BusinessException(MessagingErrorCode.MESSAGE_NOT_FOUND, "Message introuvable");
    }
}
