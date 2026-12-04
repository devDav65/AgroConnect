package tg.agriconnect.moderation.admin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.audit.AuditEntry;
import tg.agriconnect.common.audit.AuditLogger;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.moderation.DisputeView;
import tg.agriconnect.moderation.application.DisputeService;
import tg.agriconnect.moderation.application.ModerationAuditAction;
import tg.agriconnect.moderation.domain.Dispute;
import tg.agriconnect.moderation.domain.DisputeStatus;
import tg.agriconnect.moderation.infrastructure.DisputeRepository;
import tg.agriconnect.trade.TradeLookup;
import tg.agriconnect.trade.TradeLookup.OrderFacts;

/** Médiation des litiges par le support (ADR 0012, décision 6) ; clôtures journalisées. */
@Service
public class DisputeManagement {

    /** Litige et commande concernée (montant total, statut, date de fin). */
    public record DisputeDetail(DisputeView dispute, OrderFacts order) {}

    private final DisputeRepository disputes;
    private final DisputeService service;
    private final TradeLookup trade;
    private final AuditLogger audit;

    DisputeManagement(DisputeRepository disputes, DisputeService service, TradeLookup trade, AuditLogger audit) {
        this.disputes = disputes;
        this.service = service;
        this.trade = trade;
        this.audit = audit;
    }

    /** File : ouverts les plus anciens d'abord, sinon les plus récents d'abord. */
    @Transactional(readOnly = true)
    public PageResponse<DisputeView> list(DisputeStatus status, PageQuery query) {
        Sort sort = status == DisputeStatus.OPEN
                ? Sort.by(Sort.Direction.ASC, "createdAt")
                : Sort.by(Sort.Direction.DESC, "createdAt");
        Page<Dispute> page = disputes.search(status, PageRequest.of(query.page(), query.size(), sort));
        return PageResponse.of(service.views(page.getContent(), null), query, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public DisputeDetail get(UUID id) {
        return detail(service.find(id));
    }

    /** Clôture : {@code RESOLVED} ou {@code REJECTED}, avec une conclusion montrée aux deux parties. */
    @Transactional
    public DisputeDetail close(UUID id, DisputeStatus outcome, String conclusion, UUID agent) {
        Dispute dispute = service.close(id, outcome, conclusion, agent);
        audit.record(AuditEntry.of(
                        outcome == DisputeStatus.RESOLVED
                                ? ModerationAuditAction.DISPUTE_RESOLVED
                                : ModerationAuditAction.DISPUTE_REJECTED)
                .actor(agent)
                .target("DISPUTE", dispute.getId())
                .before(Map.of("status", DisputeStatus.OPEN.name()))
                .after(Map.of(
                        "status",
                        outcome.name(),
                        "orderId",
                        dispute.getOrderId().toString(),
                        "conclusion",
                        dispute.getConclusion())));
        return detail(dispute);
    }

    private DisputeDetail detail(Dispute dispute) {
        List<DisputeView> view = service.views(List.of(dispute), null);
        return new DisputeDetail(
                view.getFirst(), trade.order(dispute.getOrderId()).orElse(null));
    }
}
