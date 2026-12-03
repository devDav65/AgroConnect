package tg.agriconnect.marketplace.infrastructure;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tg.agriconnect.marketplace.application.ListingSearchCriteria;

/**
 * Requête de recherche publique, en SQL paramétré (PostGIS et pg_trgm ne s'expriment pas en
 * JPQL). Les fragments SQL sont fixes ; les valeurs du client ne passent que par des paramètres,
 * et le tri par une liste blanche.
 *
 * <p>Requête de lecture : elle joint les tables du catalogue (noms et catégories des produits)
 * et le statut du compte du vendeur (les annonces d'un compte suspendu disparaissent).
 */
@Repository
public class ListingSearchQuery {

    /** Champs de tri de l'API → expression SQL. */
    public static final java.util.Map<String, String> SORTS =
            java.util.Map.of("publishedAt", "l.published_at", "priceXof", "l.price_xof", "distance", "distance_m");

    private static final String DOCUMENT = "f_unaccent(lower(concat_ws(' ', p.name_fr, p.name_ee, p.name_kbp,"
            + " c.name_fr, c.name_ee, c.name_kbp, l.description, l.locality)))";

    private final NamedParameterJdbcTemplate jdbc;

    ListingSearchQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Résultat : identifiant et distance en mètres (absente sans position ou sans point). */
    public record Hit(UUID id, Double distanceMeters) {}

    public record Result(List<Hit> hits, long total) {}

    public Result search(ListingSearchCriteria criteria, Sort sort, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> where = new ArrayList<>();
        where.add("l.status = 'PUBLISHED'");
        where.add("l.deleted_at IS NULL");
        where.add("u.account_status = 'ACTIVE'");
        String distance = "NULL::double precision";
        if (criteria.near() != null) {
            params.addValue("lat", criteria.near().latitude());
            params.addValue("lng", criteria.near().longitude());
            distance = "ST_Distance(l.location, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography)";
            if (criteria.radiusKm() != null) {
                params.addValue("radiusMeters", criteria.radiusKm() * 1000.0);
                where.add("ST_DWithin(l.location, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,"
                        + " :radiusMeters)");
            }
        }
        if (criteria.text() != null) {
            params.addValue("text", criteria.text());
            params.addValue("like", "%" + escapeLike(criteria.text()) + "%");
            where.add("(" + DOCUMENT + " LIKE f_unaccent(lower(:like)) ESCAPE '\\'" + " OR f_unaccent(lower(:text)) <% "
                    + DOCUMENT + ")");
        }
        if (criteria.categoryCode() != null) {
            params.addValue("categoryCode", criteria.categoryCode());
            where.add("c.code = :categoryCode");
        }
        if (criteria.productCode() != null) {
            params.addValue("productCode", criteria.productCode());
            where.add("p.code = :productCode");
        }
        if (criteria.regionCode() != null) {
            params.addValue("regionCode", criteria.regionCode());
            where.add("l.region_code = :regionCode");
        }
        if (criteria.minPriceXof() != null) {
            params.addValue("minPrice", criteria.minPriceXof());
            where.add("l.price_xof >= :minPrice");
        }
        if (criteria.maxPriceXof() != null) {
            params.addValue("maxPrice", criteria.maxPriceXof());
            where.add("l.price_xof <= :maxPrice");
        }
        if (criteria.minQuantityKg() != null) {
            params.addValue("minQuantityKg", criteria.minQuantityKg());
            where.add("l.quantity_base >= :minQuantityKg");
        }
        if (criteria.availableBy() != null) {
            params.addValue("availableBy", criteria.availableBy());
            where.add("l.available_from <= :availableBy");
        }

        String from = " FROM listings l"
                + " JOIN products p ON p.id = l.product_id"
                + " JOIN categories c ON c.id = p.category_id"
                + " JOIN users u ON u.id = l.seller_id"
                + " WHERE " + String.join(" AND ", where);

        Long total = jdbc.queryForObject("SELECT count(*)" + from, params, Long.class);
        params.addValue("limit", limit);
        params.addValue("offset", offset);
        String sql = "SELECT l.id, " + distance + " AS distance_m" + from + " ORDER BY " + orderBy(sort)
                + " LIMIT :limit OFFSET :offset";
        List<Hit> hits = jdbc.query(
                sql, params, (rs, row) -> new Hit(rs.getObject("id", UUID.class), (Double) rs.getObject("distance_m")));
        return new Result(hits, total == null ? 0 : total);
    }

    /** {@code sort} ne contient que des expressions de {@link #SORTS} (PageQuery.sortOr). */
    private static String orderBy(Sort sort) {
        List<String> parts = new ArrayList<>();
        for (Sort.Order order : sort) {
            if (!SORTS.containsValue(order.getProperty())) {
                throw new IllegalArgumentException("Tri non autorisé");
            }
            parts.add(order.getProperty() + (order.isAscending() ? " ASC" : " DESC") + " NULLS LAST");
        }
        parts.add("l.id DESC");
        return String.join(", ", parts);
    }

    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
