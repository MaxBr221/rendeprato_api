package br.com.rendeprato.api.plan;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WeeklyPlanPantryItemRepository extends JpaRepository<WeeklyPlanPantryItem, Long> {

    @Query("select pi from WeeklyPlanPantryItem pi join fetch pi.food where pi.plan.id = :planId")
    List<WeeklyPlanPantryItem> findAllWithFoodByPlanId(@Param("planId") Long planId);
}
