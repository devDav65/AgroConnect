package tg.agriconnect.catalog.domain;

import java.util.regex.Pattern;

/** Code stable d'un référentiel : MAJUSCULES, chiffres et soulignés, jamais modifié. */
public final class CatalogCodes {

    public static final String REGEX = "^[A-Z][A-Z0-9_]*$";
    public static final int UNIT_MAX_LENGTH = 32;
    public static final int MAX_LENGTH = 48;

    private static final Pattern PATTERN = Pattern.compile(REGEX);

    private CatalogCodes() {}

    static String require(String code, int maxLength) {
        if (code == null || code.length() > maxLength || !PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("Code invalide");
        }
        return code;
    }
}
