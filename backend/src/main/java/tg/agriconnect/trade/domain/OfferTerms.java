package tg.agriconnect.trade.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Contenu d'une offre : quantité (unité de l'annonce), prix par unité, date et note facultatives. */
public record OfferTerms(BigDecimal quantity, long unitPriceXof, LocalDate deliveryDate, String note) {

    public static final int NOTE_MAX_LENGTH = 300;

    public OfferTerms {
        Objects.requireNonNull(quantity, "quantity");
        if (quantity.signum() <= 0 || unitPriceXof <= 0) {
            throw new IllegalArgumentException("Quantité et prix strictement positifs");
        }
        note = note == null || note.isBlank() ? null : note.strip();
    }
}
