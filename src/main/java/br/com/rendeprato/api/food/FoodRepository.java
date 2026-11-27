package br.com.rendeprato.api.food;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FoodRepository extends JpaRepository<FoodItem, Long> {

    List<FoodItem> findByActiveTrueOrderByNameAsc();

    List<FoodItem> findByActiveTrueAndCategoryOrderByNameAsc(FoodCategory category);

    @Query("SELECT f FROM FoodItem f WHERE f.active = true AND LOWER(f.name) LIKE :likePattern ESCAPE '\\' ORDER BY f.name ASC")
    List<FoodItem> searchActive(@Param("likePattern") String likePattern);

    @Query("SELECT f FROM FoodItem f WHERE f.active = true AND f.category = :category AND LOWER(f.name) LIKE :likePattern ESCAPE '\\' ORDER BY f.name ASC")
    List<FoodItem> searchActiveByCategory(
            @Param("category") FoodCategory category,
            @Param("likePattern") String likePattern);
}
