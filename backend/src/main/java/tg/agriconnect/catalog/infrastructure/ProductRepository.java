package tg.agriconnect.catalog.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tg.agriconnect.catalog.domain.Product;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    List<Product> findAllByOrderBySortOrderAscCodeAsc();

    List<Product> findByCategoryIdOrderBySortOrderAscCodeAsc(UUID categoryId);

    List<Product> findByActiveTrueOrderBySortOrderAscCodeAsc();

    boolean existsByCode(String code);

    Optional<Product> findByCode(String code);

    long countByCategoryId(UUID categoryId);

    /** Nombre de produits (actifs ou non) par catégorie. */
    @Query("select p.categoryId as categoryId, count(p) as total from Product p group by p.categoryId")
    List<CategoryCount> countByCategory();

    interface CategoryCount {
        UUID getCategoryId();

        long getTotal();
    }
}
