package br.com.rendeprato.api.food;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodRepository extends JpaRepository<FoodItem, Long> {

    List<FoodItem> findByActiveTrueOrderByNameAsc();

    List<FoodItem> findByActiveTrueAndCategoryOrderByNameAsc(FoodCategory category);
}
