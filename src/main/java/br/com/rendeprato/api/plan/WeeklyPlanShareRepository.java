package br.com.rendeprato.api.plan;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeeklyPlanShareRepository extends JpaRepository<WeeklyPlanShare, Long> {

    Optional<WeeklyPlanShare> findByPlanId(Long planId);

    @EntityGraph(attributePaths = "plan")
    Optional<WeeklyPlanShare> findByShareToken(String shareToken);

    void deleteByPlanId(Long planId);
}
