package tg.agriconnect.messaging.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.catalog.CatalogLookup;
import tg.agriconnect.catalog.CatalogLookup.ProductRef;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.common.ratelimit.RateLimitPolicy;
import tg.agriconnect.common.ratelimit.RateLimiter;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.marketplace.TradeSupport;
import tg.agriconnect.marketplace.TradeSupport.RequestFacts;
import tg.agriconnect.messaging.application.ConversationView.MessageView;
import tg.agriconnect.messaging.application.ConversationView.Party;
import tg.agriconnect.messaging.application.ConversationView.Role;
import tg.agriconnect.messaging.domain.Conversation;
import tg.agriconnect.messaging.domain.Message;
import tg.agriconnect.messaging.domain.MessagingErrorCode;
import tg.agriconnect.messaging.domain.Participant;
import tg.agriconnect.messaging.infrastructure.ConversationRepository;
import tg.agriconnect.messaging.infrastructure.MessageRepository;
import tg.agriconnect.messaging.infrastructure.ParticipantRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.trade.TradeLookup;

/**
 * Messagerie (ADR 0011) : une conversation par demande d'achat et vendeur, visible de ses deux
 * participants seulement ; tout autre lecteur reçoit {@code 404}.
 */
@Service
public class ConversationService {

    static final RateLimitPolicy MESSAGES_PER_USER = new RateLimitPolicy("message-user", 30, Duration.ofMinutes(1));

    /** Résultat d'une ouverture : conversation, et si elle vient d'être créée. */
    public record Opened(ConversationView conversation, boolean created) {}

    private final ConversationRepository conversations;
    private final ParticipantRepository participants;
    private final MessageRepository messages;
    private final TradeSupport marketplace;
    private final TradeLookup trade;
    private final CatalogLookup catalog;
    private final PublicProfiles profiles;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher events;

    ConversationService(
            ConversationRepository conversations,
            ParticipantRepository participants,
            MessageRepository messages,
            TradeSupport marketplace,
            TradeLookup trade,
            CatalogLookup catalog,
            PublicProfiles profiles,
            RateLimiter rateLimiter,
            ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.participants = participants;
        this.messages = messages;
        this.marketplace = marketplace;
        this.trade = trade;
        this.catalog = catalog;
        this.profiles = profiles;
        this.rateLimiter = rateLimiter;
        this.events = events;
    }

    /**
     * Ouvre (ou retrouve) la conversation d'une demande d'achat : demande ciblée entre l'acheteur et
     * le vendeur de l'annonce ; besoin ouvert entre l'acheteur et un producteur qui y a fait une
     * proposition ({@code sellerId} obligatoire pour l'acheteur).
     */
    @Transactional
    public Opened open(UUID actor, UUID purchaseRequestId, UUID sellerId) {
        RequestFacts request = marketplace.purchaseRequest(actor, purchaseRequestId);
        UUID seller = request.targeted() ? request.sellerId() : (actor.equals(request.buyerId()) ? sellerId : actor);
        if (seller == null || (sellerId != null && !sellerId.equals(seller))) {
            throw sourceInvalid("Vendeur absent ou différent de celui de la demande");
        }
        if (!actor.equals(request.buyerId()) && !actor.equals(seller)) {
            throw sourceInvalid("Ni acheteur ni vendeur de cette demande");
        }
        if (!request.targeted() && !trade.hasNegotiation(request.id(), seller)) {
            throw sourceInvalid("Aucune proposition de ce producteur sur ce besoin");
        }
        var existing = conversations.findByPurchaseRequestIdAndSellerId(request.id(), seller);
        if (existing.isPresent()) {
            return new Opened(toView(existing.get(), actor, true), false);
        }
        Conversation conversation = new Conversation(request.id(), request.buyerId(), seller, request.productId());
        try {
            conversations.saveAndFlush(conversation);
            participants.saveAll(List.of(
                    new Participant(conversation.getId(), request.buyerId()),
                    new Participant(conversation.getId(), seller)));
            participants.flush();
        } catch (DataIntegrityViolationException e) {
            // Ouverture simultanée par l'autre partie : la contrainte d'unicité a tranché.
            throw new BusinessException(MessagingErrorCode.CONVERSATION_SOURCE_INVALID, "Conversation déjà ouverte");
        }
        return new Opened(toView(conversation, actor, true), true);
    }

    @Transactional(readOnly = true)
    public ConversationView view(UUID actor, UUID id) {
        return toView(forParticipant(actor, id), actor, true);
    }

    /** Mes conversations, les plus récemment actives d'abord ; filtre facultatif par demande. */
    @Transactional(readOnly = true)
    public PageResponse<ConversationView> mine(UUID actor, UUID purchaseRequestId, PageQuery query) {
        Page<Conversation> page =
                conversations.findForParticipant(actor, purchaseRequestId, PageRequest.of(query.page(), query.size()));
        return PageResponse.of(toViews(page.getContent(), actor, false), query, page.getTotalElements());
    }

    /** Messages d'une conversation, les plus récents d'abord. */
    @Transactional(readOnly = true)
    public PageResponse<MessageView> messages(UUID actor, UUID id, PageQuery query) {
        Conversation conversation = forParticipant(actor, id);
        Page<Message> page =
                messages.findByConversationIdOrderByCreatedAtDesc(id, PageRequest.of(query.page(), query.size()));
        return PageResponse.of(
                page.getContent().stream()
                        .map(message -> messageView(conversation, message, actor))
                        .toList(),
                query,
                page.getTotalElements());
    }

    @Transactional
    public MessageView send(UUID actor, UUID id, String body) {
        rateLimiter.consume(MESSAGES_PER_USER, actor.toString());
        Conversation conversation = forParticipant(actor, id);
        Message message = messages.saveAndFlush(new Message(id, actor, body));
        conversations.touch(id, message.getCreatedAt());
        participants.markRead(id, actor, message.getCreatedAt());
        ProductRef product =
                catalog.productsById(Set.of(conversation.getProductId())).get(conversation.getProductId());
        PublicProfile author = profiles.of(Set.of(actor)).get(actor);
        events.publishEvent(new NotificationRequested(
                conversation.otherParty(actor),
                NotificationType.MESSAGE_RECEIVED,
                NotificationSubject.CONVERSATION,
                id,
                product != null ? product.code() : null,
                author != null ? author.displayName() : null));
        return messageView(conversation, message, actor);
    }

    /** Accusé de lecture jusqu'au dernier message. */
    @Transactional
    public void markRead(UUID actor, UUID id) {
        forParticipant(actor, id);
        Instant last = messages.lastAt(id);
        if (last != null) {
            participants.markRead(id, actor, last);
        }
    }

    /** Suppression logique par l'auteur ; autre participant → {@code 403}, tiers → {@code 404}. */
    @Transactional
    public MessageView delete(UUID actor, UUID messageId) {
        Message message = messages.findById(messageId)
                .orElseThrow(() -> new BusinessException(MessagingErrorCode.MESSAGE_NOT_FOUND, "Message introuvable"));
        Conversation conversation = conversations
                .findById(message.getConversationId())
                .filter(found -> found.isParticipant(actor))
                .orElseThrow(() -> new BusinessException(MessagingErrorCode.MESSAGE_NOT_FOUND, "Message introuvable"));
        message.delete(actor, Instant.now());
        messages.saveAndFlush(message);
        return messageView(conversation, message, actor);
    }

    Conversation forParticipant(UUID actor, UUID id) {
        return conversations
                .findById(id)
                .filter(found -> found.isParticipant(actor))
                .orElseThrow(() ->
                        new BusinessException(MessagingErrorCode.CONVERSATION_NOT_FOUND, "Conversation introuvable"));
    }

    private ConversationView toView(Conversation conversation, UUID viewer, boolean detail) {
        return toViews(List.of(conversation), viewer, detail).getFirst();
    }

    /** Vues de plusieurs conversations : une requête par source, pas de N+1. */
    private List<ConversationView> toViews(List<Conversation> page, UUID viewer, boolean detail) {
        if (page.isEmpty()) {
            return List.of();
        }
        Set<UUID> ids = page.stream().map(Conversation::getId).collect(Collectors.toSet());
        Map<UUID, ProductRef> products = catalog.productsById(
                page.stream().map(Conversation::getProductId).collect(Collectors.toSet()));
        Map<UUID, PublicProfile> people = profiles.of(page.stream()
                .flatMap(c -> java.util.stream.Stream.of(c.getBuyerId(), c.getSellerId()))
                .collect(Collectors.toSet()));
        Map<UUID, Message> last = messages.findLastOf(ids).stream()
                .collect(Collectors.toMap(
                        Message::getConversationId, m -> m, (a, b) -> a.getId().compareTo(b.getId()) > 0 ? a : b));
        Map<UUID, Long> unread = messages.countUnread(viewer, ids).stream()
                .collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));
        Map<UUID, Instant> otherRead = detail
                ? page.stream()
                        .flatMap(c -> participants.findForUser(c.otherParty(viewer), Set.of(c.getId())).stream())
                        .filter(p -> p.getLastReadAt() != null)
                        .collect(Collectors.toMap(p -> p.getKey().conversationId(), Participant::getLastReadAt))
                : Map.of();
        return page.stream()
                .map(c -> {
                    ProductRef product = products.get(c.getProductId());
                    Message lastMessage = last.get(c.getId());
                    return new ConversationView(
                            c.getId(),
                            c.getPurchaseRequestId(),
                            product != null ? product.code() : null,
                            product != null ? product.categoryCode() : null,
                            party(c.getBuyerId(), people),
                            party(c.getSellerId(), people),
                            role(c, viewer),
                            lastMessage == null ? null : messageView(c, lastMessage, viewer),
                            unread.getOrDefault(c.getId(), 0L),
                            otherRead.get(c.getId()),
                            c.getLastMessageAt(),
                            c.getCreatedAt());
                })
                .toList();
    }

    private static MessageView messageView(Conversation conversation, Message message, UUID viewer) {
        return new MessageView(
                message.getId(),
                role(conversation, message.getAuthorId()),
                Objects.equals(message.getAuthorId(), viewer),
                message.getBody(),
                message.isDeleted(),
                message.isHidden(),
                message.getCreatedAt());
    }

    private static Role role(Conversation conversation, UUID userId) {
        return conversation.getBuyerId().equals(userId) ? Role.BUYER : Role.SELLER;
    }

    private static Party party(UUID id, Map<UUID, PublicProfile> people) {
        PublicProfile profile = people.get(id);
        return new Party(id, profile != null ? profile.displayName() : null, profile != null && profile.verified());
    }

    private static BusinessException sourceInvalid(String message) {
        return new BusinessException(MessagingErrorCode.CONVERSATION_SOURCE_INVALID, message);
    }
}
