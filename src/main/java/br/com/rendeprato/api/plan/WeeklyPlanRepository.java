package br.com.rendeprato.api.plan;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WeeklyPlanRepository extends JpaRepository<WeeklyPlan, Long> {

    @Query("select p from WeeklyPlan p where p.user.id = :userId order by p.createdAt desc, p.id desc")
    List<WeeklyPlan> findByUserIdOrderByRecent(@Param("userId") Long userId);

    @Query("select p from WeeklyPlan p where p.id = :planId and p.user.id = :userId")
    Optional<WeeklyPlan> findByIdAndUserId(@Param("planId") Long planId, @Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from WeeklyPlan p where p.id = :planId and p.user.id = :userId")
    Optional<WeeklyPlan> findByIdAndUserIdForUpdate(@Param("planId") Long planId, @Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from WeeklyPlan p where p.id = :planId and p.user.id = :userId")
    int deleteByIdAndUserId(@Param("planId") Long planId, @Param("userId") Long userId);
}
