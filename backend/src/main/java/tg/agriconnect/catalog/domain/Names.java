package tg.agriconnect.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import tg.agriconnect.catalog.LocalizedText;

/** Libellés stockés dans les colonnes {@code name_fr}, {@code name_ee}, {@code name_kbp}. */
@Embeddable
public record Names(
        @Column(name = "name_fr", nullable = false, length = LocalizedText.MAX_LENGTH)
        String fr,

        @Column(name = "name_ee", length = LocalizedText.MAX_LENGTH)
        String ee,

        @Column(name = "name_kbp", length = LocalizedText.MAX_LENGTH)
        String kbp) {

    /** Libellés nettoyés (espaces retirés, traduction vide → absente) ; français obligatoire. */
    public static Names of(LocalizedText text) {
        String fr = clean(text.fr());
        if (fr == null || fr.length() > LocalizedText.MAX_LENGTH) {
            throw new IllegalArgumentException("Libellé français obligatoire (80 caractères au plus)");
        }
        return new Names(fr, cleanOptional(text.ee()), cleanOptional(text.kbp()));
    }

    public LocalizedText toText() {
        return new LocalizedText(fr, ee, kbp);
    }

    private static String cleanOptional(String value) {
        String cleaned = clean(value);
        if (cleaned != null && cleaned.length() > LocalizedText.MAX_LENGTH) {
            throw new IllegalArgumentException("Libellé trop long");
        }
        return cleaned;
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip().replaceAll("\\s+", " ");
        return trimmed.isEmpty() ? null : trimmed;
    }
}
