package tg.agriconnect.messaging.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.idempotency.IdempotencyFilter;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.messaging.api.MessagingDtos.ConversationResponse;
import tg.agriconnect.messaging.api.MessagingDtos.MessageDto;
import tg.agriconnect.messaging.api.MessagingDtos.OpenConversationRequest;
import tg.agriconnect.messaging.api.MessagingDtos.SendMessageRequest;
import tg.agriconnect.messaging.application.ConversationService;

/** Messagerie liée aux demandes d'achat (ADR 0011). */
@RestController
@Tag(name = "Messagerie", description = "Conversations entre l'acheteur et le vendeur d'une demande d'achat")
@SecurityRequirement(name = OpenApiConfig.BEARER)
class MessagingController {

    static final String CONVERSATIONS = "/api/v1/conversations";
    static final String MESSAGES = CONVERSATIONS + "/{id}/messages";

    private final ConversationService conversations;

    MessagingController(ConversationService conversations) {
        this.conversations = conversations;
    }

    @PostMapping(CONVERSATIONS)
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Ouvrir la conversation d'une demande d'achat (201), ou la retrouver (200)")
    ResponseEntity<ConversationResponse> open(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenConversationRequest body) {
        var opened = conversations.open(userId(jwt), body.purchaseRequestId(), body.sellerId());
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ConversationResponse.from(opened.conversation()));
    }

    @GetMapping(CONVERSATIONS + "/{id}")
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Lire une conversation (participants seulement)")
    ConversationResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ConversationResponse.from(conversations.view(userId(jwt), id));
    }

    @GetMapping(MESSAGES)
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Messages d'une conversation, les plus récents d'abord")
    PageResponse<MessageDto> messages(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @ParameterObject PageQuery page) {
        return conversations.messages(userId(jwt), id, page).map(MessageDto::from);
    }

    @PostMapping(MESSAGES)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Envoyer un message (Idempotency-Key recommandé ; 30 par minute)")
    @Parameter(name = IdempotencyFilter.HEADER, in = ParameterIn.HEADER, description = "Clé unique par message")
    MessageDto send(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody SendMessageRequest body) {
        return MessageDto.from(conversations.send(userId(jwt), id, body.body()));
    }

    @PostMapping(CONVERSATIONS + "/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Marquer la conversation comme lue jusqu'au dernier message")
    void read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        conversations.markRead(userId(jwt), id);
    }

    @DeleteMapping("/api/v1/messages/{id}")
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Supprimer son message (il reste « Message supprimé »)")
    MessageDto delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return MessageDto.from(conversations.delete(userId(jwt), id));
    }

    @GetMapping("/api/v1/me/conversations")
    @PreAuthorize("hasAuthority('message:write')")
    @Operation(summary = "Mes conversations, les plus récemment actives d'abord")
    PageResponse<ConversationResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID purchaseRequestId,
            @Valid @ParameterObject PageQuery page) {
        return conversations.mine(userId(jwt), purchaseRequestId, page).map(ConversationResponse::from);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
