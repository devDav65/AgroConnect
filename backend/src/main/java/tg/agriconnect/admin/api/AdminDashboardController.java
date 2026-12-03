package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.identity.admin.UserStatistics;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;

/** Tableau de bord provisoire du back-office ({@code dashboard:read}). */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — tableau de bord", description = "Statistiques provisoires des comptes")
class AdminDashboardController {

    @Schema(description = "Comptes non internes par rôle et par statut")
    record DashboardStats(
            long totalUsers,
            List<RoleCount> byRole,
            List<StatusCount> byStatus,

            @Schema(description = "Toujours false pour l'instant : la région des comptes arrive avec le référentiel")
            boolean regionAvailable) {}

    record RoleCount(RoleCode role, long count) {}

    record StatusCount(AccountStatus status, long count) {}

    private final UserStatistics statistics;

    AdminDashboardController(UserStatistics statistics) {
        this.statistics = statistics;
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('dashboard:read')")
    @Operation(
            summary = "Statistiques des comptes",
            description = "Un compte à plusieurs rôles compte dans chacun ; comptes internes exclus.")
    DashboardStats stats() {
        UserStatistics.UserCounts counts = statistics.counts();
        return new DashboardStats(
                counts.total(),
                counts.byRole().entrySet().stream()
                        .map(e -> new RoleCount(e.getKey(), e.getValue()))
                        .toList(),
                counts.byStatus().entrySet().stream()
                        .map(e -> new StatusCount(e.getKey(), e.getValue()))
                        .toList(),
                false);
    }
}
