package tg.agriconnect.marketplace.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tg.agriconnect.common.error.BusinessException;
import tg.agriconnect.common.error.CommonErrorCode;
import tg.agriconnect.common.pagination.PageQuery;
import tg.agriconnect.common.pagination.PageResponse;
import tg.agriconnect.marketplace.domain.Listing;
import tg.agriconnect.marketplace.infrastructure.ListingRepository;
import tg.agriconnect.marketplace.infrastructure.ListingSearchQuery;

/** Recherche publique des annonces publiées (ADR 0007 : distance arrondie au km). */
@Service
public class ListingSearchService {

    private final ListingSearchQuery query;
    private final ListingRepository listings;
    private final ListingService listingService;

    ListingSearchService(ListingSearchQuery query, ListingRepository listings, ListingService listingService) {
        this.query = query;
        this.listings = listings;
        this.listingService = listingService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingView> search(ListingSearchCriteria criteria, PageQuery page, UUID viewer) {
        Sort sort = page.sortOr(ListingSearchQuery.SORTS, Sort.by(Sort.Direction.DESC, "l.published_at"));
        boolean byDistance = sort.stream().anyMatch(order -> order.getProperty().equals("distance_m"));
        if ((byDistance || criteria.radiusKm() != null) && criteria.near() == null) {
            throw new BusinessException(
                    CommonErrorCode.VALIDATION_FAILED,
                    "Position requise pour le rayon ou le tri par distance",
                    Map.of("field", "latitude"));
        }
        ListingSearchQuery.Result result = query.search(criteria, sort, page.size(), page.offset());
        List<UUID> ids = result.hits().stream().map(ListingSearchQuery.Hit::id).toList();
        Map<UUID, Listing> byId =
                listings.findAllById(ids).stream().collect(Collectors.toMap(Listing::getId, Function.identity()));
        Map<UUID, Integer> distancesKm = new HashMap<>();
        for (ListingSearchQuery.Hit hit : result.hits()) {
            if (hit.distanceMeters() != null) {
                distancesKm.put(hit.id(), (int) Math.round(hit.distanceMeters() / 1000.0));
            }
        }
        List<Listing> ordered =
                ids.stream().map(byId::get).filter(Objects::nonNull).toList();
        return PageResponse.of(listingService.toViews(ordered, viewer, distancesKm), page, result.total());
    }
}
