package tg.agriconnect.moderation.application;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.identity.PublicProfiles;
import tg.agriconnect.identity.PublicProfiles.PublicProfile;
import tg.agriconnect.moderation.DisputeView;
import tg.agriconnect.moderation.domain.Dispute;
import tg.agriconnect.moderation.domain.DisputeStatus;
import tg.agriconnect.moderation.domain.ModerationErrorCode;
import tg.agriconnect.moderation.infrastructure.DisputeRepository;
import tg.agriconnect.notification.NotificationRequested;
import tg.agriconnect.notification.NotificationSubject;
import tg.agriconnect.notification.NotificationType;
import tg.agriconnect.trade.TradeLookup;
import tg.agriconnect.trade.TradeLookup.OrderFacts;

/**
 * Litiges (ADR 0012, décision 6) : ouverts par une partie d'une commande non annulée, jusqu'à 30
 * jours après sa fin ; médiation par le support, clos avec une conclusion.
 */
@Service
public class DisputeService {

    public static final Duration WINDOW = Duration.ofDays(30);

    private final DisputeRepository disputes;
    private final TradeLookup trade;
    private final PublicProfiles profiles;
    private final ApplicationEventPublisher events;

    DisputeService(
            DisputeRepository disputes, TradeLookup trade, PublicProfiles profiles, ApplicationEventPublisher events) {
        this.disputes = disputes;
        this.trade = trade;
        this.profiles = profiles;
        this.events = events;
    }

    /**
     * @throws BusinessException {@code 404 ORDER_NOT_FOUND} (pas partie), {@code DISPUTE_NOT_ALLOWED},
     *     {@code DISPUTE_ALREADY_OPEN}
     */
    @Transactional
    public DisputeView open(UUID user, UUID orderId, String description) {
        OrderFacts order = trade.orderFor(user, orderId);
        if (order.cancelled()
                || (order.endedAt() != null
                        && Instant.now().isAfter(order.endedAt().plus(WINDOW)))) {
            throw new BusinessException(
                    ModerationErrorCode.DISPUTE_NOT_ALLOWED, "Litige impossible sur cette commande");
        }
        if (disputes.existsByOrderIdAndStatus(orderId, DisputeStatus.OPEN)) {
            throw alreadyOpen();
        }
        Dispute dispute = new Dispute(orderId, user, order.otherParty(user), description);
        try {
            disputes.saveAndFlush(dispute);
        } catch (DataIntegrityViolationException e) {
            throw alreadyOpen();
        }
        notify(dispute.getAgainstId(), NotificationType.DISPUTE_OPENED, dispute);
        return view(dispute, user);
    }

    @Transactional(readOnly = true)
    public PageResponse<DisputeView> mine(UUID user, PageQuery query) {
        Page<Dispute> page = disputes.findForParty(
                user, PageRequest.of(query.page(), query.size(), Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(views(page.getContent(), user), query, page.getTotalElements());
    }

    /** Litige dont le lecteur est partie ({@code 404 DISPUTE_NOT_FOUND} sinon). */
    @Transactional(readOnly = true)
    public DisputeView get(UUID user, UUID id) {
        Dispute dispute =
                disputes.findById(id).filter(found -> found.isParty(user)).orElseThrow(DisputeService::notFound);
        return view(dispute, user);
    }

    // --- Support (back-office) -------------------------------------------------------------------

    public Dispute find(UUID id) {
        return disputes.findById(id).orElseThrow(DisputeService::notFound);
    }

    @Transactional
    public Dispute close(UUID id, DisputeStatus outcome, String conclusion, UUID agent) {
        Dispute dispute = find(id);
        dispute.close(outcome, conclusion, agent, Instant.now());
        disputes.saveAndFlush(dispute);
        notify(dispute.getOpenedBy(), NotificationType.DISPUTE_CLOSED, dispute);
        notify(dispute.getAgainstId(), NotificationType.DISPUTE_CLOSED, dispute);
        return dispute;
    }

    public List<DisputeView> views(List<Dispute> page, UUID viewer) {
        Set<UUID> ids = new HashSet<>();
        page.forEach(d -> {
            ids.add(d.getOpenedBy());
            ids.add(d.getAgainstId());
        });
        Map<UUID, PublicProfile> people = profiles.of(ids);
        return page.stream()
                .map(d -> new DisputeView(
                        d.getId(),
                        d.getOrderId(),
                        person(people, d.getOpenedBy()),
                        person(people, d.getAgainstId()),
                        d.getDescription(),
                        d.getStatus(),
                        d.getConclusion(),
                        d.getCreatedAt(),
                        d.getClosedAt(),
                        d.getOpenedBy().equals(viewer)))
                .toList();
    }

    private DisputeView view(Dispute dispute, UUID viewer) {
        return views(List.of(dispute), viewer).getFirst();
    }

    private void notify(UUID recipient, NotificationType type, Dispute dispute) {
        events.publishEvent(
                new NotificationRequested(recipient, type, NotificationSubject.DISPUTE, dispute.getId(), null, null));
    }

    private static DisputeView.Person person(Map<UUID, PublicProfile> people, UUID id) {
        PublicProfile profile = people.get(id);
        return new DisputeView.Person(id, profile != null ? profile.displayName() : null);
    }

    private static BusinessException notFound() {
        return new BusinessException(ModerationErrorCode.DISPUTE_NOT_FOUND, "Litige introuvable");
    }

    private static BusinessException alreadyOpen() {
        return new BusinessException(ModerationErrorCode.DISPUTE_ALREADY_OPEN, "Un litige est déjà ouvert");
    }
}
