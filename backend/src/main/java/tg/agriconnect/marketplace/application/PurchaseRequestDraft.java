package tg.agriconnect.marketplace.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Demande d'achat saisie par l'acheteur. {@code listingId} présent : demande ciblée (le produit est
 * celui de l'annonce, {@code productCode} est ignoré) ; absent : besoin ouvert ({@code productCode}
 * et {@code regionCode} obligatoires).
 */
public record PurchaseRequestDraft(
        UUID listingId,
        String productCode,
        BigDecimal quantity,
        String unitCode,
        Long proposedPriceXof,
        LocalDate neededBy,
        String regionCode,
        String message) {}
