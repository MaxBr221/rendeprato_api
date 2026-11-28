package br.com.rendeprato.api.food;

import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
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

    /**
     * Valida que nao ha foodId repetido no lote e retorna os alimentos ativos correspondentes.
     */
    default Map<Long, FoodItem> requireDistinctActiveByIds(List<Long> foodIds, String duplicateMessagePrefix) {
        Set<Long> uniqueIds = new HashSet<>(foodIds.size());
        for (Long foodId : foodIds) {
            if (!uniqueIds.add(foodId)) {
                throw new BusinessRuleException(duplicateMessagePrefix + foodId);
            }
        }

        Map<Long, FoodItem> activeById = findAllById(uniqueIds).stream()
                .filter(FoodItem::isActive)
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        for (Long foodId : foodIds) {
            if (!activeById.containsKey(foodId)) {
                throw new ResourceNotFoundException(
                        "Alimento compravel nao encontrado ou inativo: " + foodId);
            }
        }
        return activeById;
    }
}
