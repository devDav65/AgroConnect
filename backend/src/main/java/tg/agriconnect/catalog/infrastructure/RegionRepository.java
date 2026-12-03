package tg.agriconnect.catalog.infrastructure;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.catalog.domain.Region;

public interface RegionRepository extends JpaRepository<Region, String> {

    List<Region> findAllByOrderBySortOrderAscCodeAsc();
}
