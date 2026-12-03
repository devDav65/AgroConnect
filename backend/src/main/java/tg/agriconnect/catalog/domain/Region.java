package tg.agriconnect.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** Région administrative du Togo : données officielles, insérées par migration, lecture seule. */
@Entity
@Immutable
@Table(name = "regions")
public class Region {

    @Id
    @Column(name = "code", length = CatalogCodes.UNIT_MAX_LENGTH)
    private String code;

    @Embedded
    private Names names;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected Region() {}

    public String getCode() {
        return code;
    }

    public Names getNames() {
        return names;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
