package br.com.rendeprato.api.planner;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserPantryItemRepository extends JpaRepository<UserPantryItem, Long> {

    @Query("select upi from UserPantryItem upi join fetch upi.food f where upi.user.id = :userId and f.active = true order by f.name asc")
    List<UserPantryItem> findActiveByUserIdOrderByFoodNameAsc(@Param("userId") Long userId);

    @Query("select new br.com.rendeprato.api.planner.UserPantryEntry(upi.food.id, upi.availableGrams) from UserPantryItem upi where upi.user.id = :userId and upi.food.active = true")
    List<UserPantryEntry> findActiveEntriesByUserId(@Param("userId") Long userId);

    @Query("select upi from UserPantryItem upi join fetch upi.food where upi.user.id = :userId")
    List<UserPantryItem> findAllWithFoodByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserPantryItem upi where upi.user.id = :userId and upi.food.id = :foodId")
    int deleteByUserIdAndFoodId(@Param("userId") Long userId, @Param("foodId") Long foodId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserPantryItem upi where upi.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
