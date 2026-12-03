package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.security.AdminApi;
import tg.agriconnect.identity.admin.UserStatistics;

/** Compte interne connecté : le back-office adapte son menu à ses permissions. */
@RestController
@RequestMapping("/api/v1/admin/me")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — authentification")
class AdminMeController {

    @Schema(description = "Admin connecté, ses rôles internes et ses permissions (ressource:action)")
    record AdminMe(UUID id, String displayName, List<String> roles, List<String> permissions) {}

    private final UserStatistics statistics;

    AdminMeController(UserStatistics statistics) {
        this.statistics = statistics;
    }

    @GetMapping
    @Operation(summary = "Admin connecté", description = "Accessible à tout jeton admin.")
    AdminMe me(Authentication authentication) {
        UUID id = CurrentAdmin.id();
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .sorted()
                .toList();
        return new AdminMe(
                id,
                statistics.displayNames(List.of(id)).get(id),
                authorities.stream()
                        .filter(a -> a.startsWith("ROLE_"))
                        .map(a -> a.substring(5))
                        .toList(),
                authorities.stream()
                        .filter(a -> !a.startsWith("ROLE_") && !a.equals(AdminApi.AUTHORITY))
                        .toList());
    }
}
