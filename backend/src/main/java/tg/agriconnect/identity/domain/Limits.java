package tg.agriconnect.identity.domain;

/** Bornes partagées par le domaine et la validation des DTO (cohérentes avec le schéma V3). */
public final class Limits {

    public static final int DISPLAY_NAME_MAX = 100;
    public static final int DEVICE_NAME_MAX = 100;
    public static final int USER_AGENT_MAX = 512;

    private Limits() {}

    /** Coupe {@code value} à {@code max} caractères ; {@code null} reste {@code null}. */
    static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
