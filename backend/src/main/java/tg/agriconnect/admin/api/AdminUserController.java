package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.admin.api.AdminDtos.ReasonRequest;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.admin.UserAdministration;
import tg.agriconnect.identity.admin.UserDetail;
import tg.agriconnect.identity.admin.UserSearchCriteria;
import tg.agriconnect.identity.admin.UserSummary;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;
import tg.agriconnect.identity.domain.VerificationStatus;

/** Gestion des comptes utilisateurs depuis le back-office (comptes internes exclus). */
@RestController
@RequestMapping("/api/v1/admin/users")
@Validated
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — utilisateurs", description = "Recherche, fiche, suspension, réactivation, rôles")
class AdminUserController {

    private final UserAdministration users;

    AdminUserController(UserAdministration users) {
        this.users = users;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('user:read')")
    @Operation(
            summary = "Rechercher des utilisateurs",
            description = "Numéros partiellement masqués. Tri : createdAt (défaut, décroissant), displayName, "
                    + "lastLoginAt.")
    PageResponse<UserSummary> search(
            @Parameter(description = "Nom (contient) ou chiffres du numéro")
                    @RequestParam(required = false)
                    @Size(max = 100)
                    String q,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) VerificationStatus verification,
            @Valid @ParameterObject PageQuery page) {
        return users.search(new UserSearchCriteria(q, role, status, verification), page);
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('user:read')")
    @Operation(summary = "Fiche d'un utilisateur", description = "Numéro complet, rôles, historique des statuts.")
    UserDetail get(@PathVariable UUID userId) {
        return users.get(userId);
    }

    @PostMapping("/{userId}/suspension")
    @PreAuthorize("hasAuthority('user:suspend')")
    @Operation(summary = "Suspendre un compte", description = "Motif obligatoire ; toutes ses sessions sont révoquées.")
    UserDetail suspend(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
        return users.suspend(userId, request.reason(), CurrentAdmin.id());
    }

    @PostMapping("/{userId}/reactivation")
    @PreAuthorize("hasAuthority('user:suspend')")
    @Operation(summary = "Réactiver un compte suspendu", description = "Motif obligatoire.")
    UserDetail reactivate(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
        return users.reactivate(userId, request.reason(), CurrentAdmin.id());
    }

    @PutMapping("/{userId}/roles/{role}")
    @PreAuthorize("hasAuthority('user:manage-roles')")
    @Operation(
            summary = "Ajouter un rôle",
            description =
                    "Rôles utilisateurs seulement (libres ou attribués par un admin). Sans effet s'il est présent.")
    UserDetail grantRole(@PathVariable UUID userId, @PathVariable RoleCode role) {
        return users.grantRole(userId, role, CurrentAdmin.id());
    }

    @DeleteMapping("/{userId}/roles/{role}")
    @PreAuthorize("hasAuthority('user:manage-roles')")
    @Operation(summary = "Retirer un rôle", description = "Le dernier rôle d'un compte ne se retire pas.")
    UserDetail revokeRole(@PathVariable UUID userId, @PathVariable RoleCode role) {
        return users.revokeRole(userId, role, CurrentAdmin.id());
    }
}
