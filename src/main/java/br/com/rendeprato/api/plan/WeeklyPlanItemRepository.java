package br.com.rendeprato.api.plan;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WeeklyPlanItemRepository extends JpaRepository<WeeklyPlanItem, Long> {

    @Query("select i from WeeklyPlanItem i join fetch i.food where i.plan.id = :planId")
    List<WeeklyPlanItem> findAllWithFoodByPlanId(@Param("planId") Long planId);

    @Query("select i from WeeklyPlanItem i join fetch i.food where i.plan.id in :planIds")
    List<WeeklyPlanItem> findAllWithFoodByPlanIdIn(@Param("planIds") Collection<Long> planIds);
}
