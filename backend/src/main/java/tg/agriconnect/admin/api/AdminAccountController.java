package tg.agriconnect.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tg.agriconnect.admin.api.AdminDtos.AdminRoleRequest;
import tg.agriconnect.admin.api.AdminDtos.CreateAdminRequest;
import tg.agriconnect.admin.api.AdminDtos.ReasonRequest;
import tg.agriconnect.common.infrastructure.OpenApiConfig;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.admin.AdminAccounts;
import tg.agriconnect.identity.admin.CreatedAdmin;
import tg.agriconnect.identity.admin.UserDetail;
import tg.agriconnect.identity.admin.UserSearchCriteria;
import tg.agriconnect.identity.admin.UserSummary;
import tg.agriconnect.identity.domain.AccountStatus;
import tg.agriconnect.identity.domain.RoleCode;

/** Comptes internes du back-office : réservé aux SUPER_ADMIN ({@code admin-user:manage}). */
@RestController
@RequestMapping("/api/v1/admin/admins")
@Validated
@PreAuthorize("hasAuthority('admin-user:manage')")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Tag(name = "Back-office — administrateurs", description = "Comptes internes (SUPER_ADMIN uniquement)")
class AdminAccountController {

    private final AdminAccounts admins;

    AdminAccountController(AdminAccounts admins) {
        this.admins = admins;
    }

    @GetMapping
    @Operation(summary = "Lister les comptes internes", description = "Numéros partiellement masqués.")
    PageResponse<UserSummary> search(
            @Parameter(description = "Nom (contient) ou chiffres du numéro")
                    @RequestParam(required = false)
                    @Size(max = 100)
                    String q,
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) AccountStatus status,
            @Valid @ParameterObject PageQuery page) {
        return admins.search(new UserSearchCriteria(q, role, status, null), page);
    }

    @GetMapping("/{adminId}")
    @Operation(summary = "Fiche d'un compte interne")
    UserDetail get(@PathVariable UUID adminId) {
        return admins.get(adminId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Créer un compte interne",
            description = "Renvoie un mot de passe temporaire, affiché une seule fois, à transmettre hors plateforme. "
                    + "Il est à changer à la première connexion, avant l'enrôlement MFA.")
    CreatedAdmin create(@Valid @RequestBody CreateAdminRequest request) {
        return admins.create(request.phone(), request.displayName(), request.role(), CurrentAdmin.id());
    }

    @PostMapping("/{adminId}/deactivation")
    @Operation(
            summary = "Désactiver un compte interne",
            description = "Motif obligatoire ; sessions révoquées. Ni soi-même, ni le dernier SUPER_ADMIN actif.")
    UserDetail deactivate(@PathVariable UUID adminId, @Valid @RequestBody ReasonRequest request) {
        return admins.deactivate(adminId, request.reason(), CurrentAdmin.id());
    }

    @PostMapping("/{adminId}/reactivation")
    @Operation(summary = "Réactiver un compte interne", description = "Motif obligatoire.")
    UserDetail reactivate(@PathVariable UUID adminId, @Valid @RequestBody ReasonRequest request) {
        return admins.reactivate(adminId, request.reason(), CurrentAdmin.id());
    }

    @PutMapping("/{adminId}/role")
    @Operation(
            summary = "Changer le rôle interne",
            description = "Sessions révoquées. Ni soi-même, ni le dernier SUPER_ADMIN actif.")
    UserDetail changeRole(@PathVariable UUID adminId, @Valid @RequestBody AdminRoleRequest request) {
        return admins.changeRole(adminId, request.role(), CurrentAdmin.id());
    }

    @PostMapping("/{adminId}/mfa-reset")
    @Operation(
            summary = "Réinitialiser la MFA",
            description = "Application d'authentification perdue : secret et codes de secours supprimés, sessions "
                    + "révoquées. Nouvel enrôlement à la prochaine connexion.")
    UserDetail resetMfa(@PathVariable UUID adminId) {
        return admins.resetMfa(adminId, CurrentAdmin.id());
    }
}
