package br.com.rendeprato.api.billing;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillingMonthlyUsageRepository extends JpaRepository<BillingMonthlyUsage, Long> {

    Optional<BillingMonthlyUsage> findByUserIdAndYearMonth(Long userId, String yearMonth);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM BillingMonthlyUsage u WHERE u.user.id = :userId AND u.yearMonth = :yearMonth")
    Optional<BillingMonthlyUsage> findByUserIdAndYearMonthForUpdate(
            @Param("userId") Long userId,
            @Param("yearMonth") String yearMonth);
}
