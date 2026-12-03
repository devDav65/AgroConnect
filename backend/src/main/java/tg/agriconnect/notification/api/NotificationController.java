package tg.agriconnect.notification.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.notification.application.NotificationService;
import tg.agriconnect.notification.application.NotificationView;

/** Notifications in-app de l'utilisateur connecté (ADR 0011). */
@RestController
@RequestMapping("/api/v1/me/notifications")
@Tag(name = "Notifications", description = "Notifications in-app : demandes, offres, commandes, messages")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@PreAuthorize("hasAuthority('profile:read')")
class NotificationController {

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Schema(
            description = "Notification. Le texte est composé par le client selon type ; subjectType et subjectId"
                    + " désignent l'écran à ouvrir ; occurrences : messages regroupés d'une conversation.")
    record NotificationResponse(
            UUID id,
            NotificationType type,
            NotificationSubject subjectType,
            UUID subjectId,
            String productCode,
            String actorName,
            int occurrences,
            boolean read,
            Instant createdAt,
            Instant updatedAt) {

        static NotificationResponse from(NotificationView v) {
            return new NotificationResponse(
                    v.id(),
                    v.type(),
                    v.subjectType(),
                    v.subjectId(),
                    v.productCode(),
                    v.actorName(),
                    v.occurrences(),
                    v.read(),
                    v.createdAt(),
                    v.updatedAt());
        }
    }

    record UnreadCount(long count) {}

    record MarkedRead(int count) {}

    @GetMapping
    @Operation(summary = "Mes notifications, les plus récentes d'abord")
    PageResponse<NotificationResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @Valid @ParameterObject PageQuery page) {
        return notifications.mine(userId(jwt), unreadOnly, page).map(NotificationResponse::from);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Nombre de notifications non lues (pastille)")
    UnreadCount unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(notifications.unreadCount(userId(jwt)));
    }

    @PostMapping("/{id}/read")
    @Operation(summary = "Marquer une notification comme lue")
    NotificationResponse read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return NotificationResponse.from(notifications.markRead(userId(jwt), id));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Tout marquer comme lu")
    MarkedRead readAll(@AuthenticationPrincipal Jwt jwt) {
        return new MarkedRead(notifications.markAllRead(userId(jwt)));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
