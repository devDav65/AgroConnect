package tg.agriconnect.catalog.infrastructure;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import tg.agriconnect.catalog.domain.Unit;

public interface UnitRepository extends JpaRepository<Unit, String> {

    List<Unit> findAllByOrderBySortOrderAscCodeAsc();

    List<Unit> findByActiveTrueOrderBySortOrderAscCodeAsc();
}
