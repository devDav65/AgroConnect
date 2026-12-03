package tg.agriconnect.marketplace.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Besoins ouverts visibles des producteurs, en SQL paramétré. Requête de lecture : comme la
 * recherche d'annonces, elle joint le catalogue (filtre par catégorie) et le statut du compte de
 * l'acheteur (les besoins d'un compte suspendu disparaissent).
 */
@Repository
public class OpenNeedsQuery {

    private final NamedParameterJdbcTemplate jdbc;

    OpenNeedsQuery(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Filters(String categoryCode, String productCode, String regionCode) {}

    public record Result(List<UUID> ids, long total) {}

    public Result find(Filters filters, Instant now, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource("now", Timestamp.from(now));
        List<String> where = new ArrayList<>();
        where.add("r.kind = 'OPEN'");
        where.add("r.status = 'OPEN'");
        where.add("r.expires_at > :now");
        where.add("u.account_status = 'ACTIVE'");
        if (filters.categoryCode() != null) {
            params.addValue("categoryCode", filters.categoryCode());
            where.add("c.code = :categoryCode");
        }
        if (filters.productCode() != null) {
            params.addValue("productCode", filters.productCode());
            where.add("p.code = :productCode");
        }
        if (filters.regionCode() != null) {
            params.addValue("regionCode", filters.regionCode());
            where.add("r.region_code = :regionCode");
        }
        String from = " FROM purchase_requests r"
                + " JOIN products p ON p.id = r.product_id"
                + " JOIN categories c ON c.id = p.category_id"
                + " JOIN users u ON u.id = r.buyer_id"
                + " WHERE " + String.join(" AND ", where);
        Long total = jdbc.queryForObject("SELECT count(*)" + from, params, Long.class);
        params.addValue("limit", limit);
        params.addValue("offset", offset);
        List<UUID> ids = jdbc.query(
                "SELECT r.id" + from + " ORDER BY r.created_at DESC, r.id DESC LIMIT :limit OFFSET :offset",
                params,
                (rs, row) -> rs.getObject("id", UUID.class));
        return new Result(ids, total == null ? 0 : total);
    }
}
