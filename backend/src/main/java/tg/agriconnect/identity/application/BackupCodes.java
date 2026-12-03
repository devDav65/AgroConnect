package tg.agriconnect.identity.application;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Codes de secours de la MFA (ADR 0005) : 10 codes de 10 caractères (50 bits), affichés sous la
 * forme {@code XXXXX-XXXXX}. Alphabet sans caractères ambigus (pas de 0/O, 1/I/L).
 */
final class BackupCodes {

    static final int COUNT = 10;
    static final int LENGTH = 10;
    private static final char[] ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private BackupCodes() {}

    /** Nouveaux codes, au format affiché. */
    static List<String> generate() {
        List<String> codes = new ArrayList<>(COUNT);
        for (int i = 0; i < COUNT; i++) {
            StringBuilder code = new StringBuilder(LENGTH + 1);
            for (int c = 0; c < LENGTH; c++) {
                if (c == LENGTH / 2) {
                    code.append('-');
                }
                code.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
            }
            codes.add(code.toString());
        }
        return codes;
    }

    /** Forme canonique hachée et comparée : sans tiret ni espace, en majuscules. */
    static String normalize(String code) {
        return code == null ? "" : code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    /** Une saisie qui a la forme d'un code de secours (et pas d'un code TOTP à 6 chiffres). */
    static boolean looksLikeBackupCode(String input) {
        return normalize(input).length() == LENGTH;
    }
}
