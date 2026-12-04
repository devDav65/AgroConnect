package tg.agriconnect.trade;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.trade.infrastructure.NegotiationRepository;

/** API publique du module trade pour les autres modules (messagerie, ADR 0011). */
@Service
public class TradeLookup {

    private final NegotiationRepository negotiations;

    TradeLookup(NegotiationRepository negotiations) {
        this.negotiations = negotiations;
    }

    /** {@code sellerId} a ouvert (ou reçu) une négociation sur cette demande d'achat. */
    @Transactional(readOnly = true)
    public boolean hasNegotiation(UUID purchaseRequestId, UUID sellerId) {
        return negotiations.existsByPurchaseRequestIdAndSellerId(purchaseRequestId, sellerId);
    }
}
