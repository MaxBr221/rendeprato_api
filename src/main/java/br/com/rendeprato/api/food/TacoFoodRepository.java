package br.com.rendeprato.api.food;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TacoFoodRepository extends JpaRepository<TacoFood, Integer> {

    @Query("SELECT t FROM TacoFood t WHERE LOWER(t.description) LIKE :likePattern ESCAPE '\\'")
    Page<TacoFood> searchAll(@Param("likePattern") String likePattern, Pageable pageable);

    @Query("SELECT t FROM TacoFood t WHERE LOWER(t.tacoCategory) = LOWER(:category) AND LOWER(t.description) LIKE :likePattern ESCAPE '\\'")
    Page<TacoFood> searchByCategory(
            @Param("category") String category,
            @Param("likePattern") String likePattern,
            Pageable pageable);
}
