package tg.agriconnect.messaging.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import tg.agriconnect.messaging.application.ConversationView;
import tg.agriconnect.messaging.application.ConversationView.MessageView;
import tg.agriconnect.messaging.application.ConversationView.Party;
import tg.agriconnect.messaging.application.ConversationView.Role;
import tg.agriconnect.messaging.domain.Message;

final class MessagingDtos {

    private MessagingDtos() {}

    @Schema(
            description = "Conversation d'une demande d'achat. sellerId : obligatoire pour l'acheteur d'un besoin"
                    + " ouvert (producteur qui a fait une proposition), sinon facultatif.")
    record OpenConversationRequest(@NotNull UUID purchaseRequestId, UUID sellerId) {}

    record SendMessageRequest(
            @Schema(description = "Texte, 1 000 caractères au plus. Ne pas y mettre son numéro.")
            @NotBlank
            @Size(max = Message.BODY_MAX_LENGTH)
            String body) {}

    @Schema(description = "Partie : nom affiché seulement, jamais le numéro")
    record PartyDto(UUID id, String displayName, boolean verified) {

        static PartyDto from(Party party) {
            return new PartyDto(party.id(), party.displayName(), party.verified());
        }
    }

    @Schema(
            description = "Message. body absent si supprimé par l'auteur (deleted) ou masqué par la modération"
                    + " (hidden) ; author : BUYER ou SELLER ; mine : écrit par le lecteur")
    record MessageDto(
            UUID id, Role author, boolean mine, String body, boolean deleted, boolean hidden, Instant createdAt) {

        static MessageDto from(MessageView view) {
            return view == null
                    ? null
                    : new MessageDto(
                            view.id(),
                            view.author(),
                            view.mine(),
                            view.body(),
                            view.deleted(),
                            view.hidden(),
                            view.createdAt());
        }
    }

    @Schema(
            description = "Conversation. unreadCount : messages de l'autre partie non lus ; otherLastReadAt :"
                    + " accusé de lecture de l'autre partie (fiche seulement).")
    record ConversationResponse(
            UUID id,
            UUID purchaseRequestId,
            String productCode,
            String categoryCode,
            PartyDto buyer,
            PartyDto seller,
            Role viewerRole,
            MessageDto lastMessage,
            long unreadCount,
            Instant otherLastReadAt,
            Instant lastMessageAt,
            Instant createdAt) {

        static ConversationResponse from(ConversationView view) {
            return new ConversationResponse(
                    view.id(),
                    view.purchaseRequestId(),
                    view.productCode(),
                    view.categoryCode(),
                    PartyDto.from(view.buyer()),
                    PartyDto.from(view.seller()),
                    view.viewerRole(),
                    MessageDto.from(view.lastMessage()),
                    view.unreadCount(),
                    view.otherLastReadAt(),
                    view.lastMessageAt(),
                    view.createdAt());
        }
    }
}
