package br.com.rendeprato.api.food;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserFoodPriceRepository extends JpaRepository<UserFoodPrice, Long> {

    @Query("select ufp from UserFoodPrice ufp join fetch ufp.food f where ufp.user.id = :userId and f.active = true order by f.name asc")
    List<UserFoodPrice> findActiveByUserIdOrderByFoodNameAsc(@Param("userId") Long userId);

    @Query("select new br.com.rendeprato.api.food.UserFoodPriceEntry(ufp.food.id, ufp.priceBrl) from UserFoodPrice ufp where ufp.user.id = :userId and ufp.food.active = true")
    List<UserFoodPriceEntry> findActiveEntriesByUserId(@Param("userId") Long userId);

    @Query("select ufp from UserFoodPrice ufp join fetch ufp.food where ufp.user.id = :userId")
    List<UserFoodPrice> findAllWithFoodByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserFoodPrice ufp where ufp.user.id = :userId and ufp.food.id = :foodId")
    int deleteByUserIdAndFoodId(@Param("userId") Long userId, @Param("foodId") Long foodId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserFoodPrice ufp where ufp.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
