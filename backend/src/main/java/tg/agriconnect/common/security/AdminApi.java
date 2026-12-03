package tg.agriconnect.common.security;

/**
 * API du back-office ({@code /api/v1/admin/**}) : réservée aux jetons admin (audience distincte)
 * d'un compte interne, qui portent l'autorité {@link #AUTHORITY} (ADR 0005). Les endpoints de
 * connexion admin restent publics ({@link PublicEndpoint}).
 */
public final class AdminApi {

    public static final String PATH_PATTERN = "/api/v1/admin/**";
    public static final String AUTHORITY = "ADMIN_API";

    private AdminApi() {}
}
