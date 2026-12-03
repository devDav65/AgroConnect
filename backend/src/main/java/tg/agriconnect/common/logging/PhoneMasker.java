package tg.agriconnect.common.logging;

/**
 * Masque un numéro de téléphone pour les logs (jamais de numéro complet en clair, CLAUDE.md §5) :
 * {@code +22890123456} → {@code +228 90 •• •• 56}.
 */
public final class PhoneMasker {

    private PhoneMasker() {}

    public static String mask(String phoneE164) {
        if (phoneE164 == null || phoneE164.length() < 8) {
            return "••••";
        }
        if (phoneE164.startsWith("+228") && phoneE164.length() == 12) {
            return "+228 " + phoneE164.substring(4, 6) + " •• •• " + phoneE164.substring(10);
        }
        return phoneE164.substring(0, 4) + " •• " + phoneE164.substring(phoneE164.length() - 2);
    }
}
