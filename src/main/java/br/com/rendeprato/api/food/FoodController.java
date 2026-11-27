package br.com.rendeprato.api.food;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/foods")
@Tag(name = "Alimentos", description = "Catalogo de Alimentos Compraveis com valores nutricionais e precos de referencia")
public class FoodController {

    private final FoodRepository foodRepository;

    public FoodController(FoodRepository foodRepository) {
        this.foodRepository = foodRepository;
    }

    @GetMapping
    @Operation(summary = "Lista Alimentos Compraveis ativos com filtro opcional por categoria, busca por nome e exclusao por tags")
    public List<FoodResponse> listFoods(
            @RequestParam(required = false) FoodCategory category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> excludedTags) {
        boolean hasQuery = q != null && !q.isBlank();
        List<FoodItem> items;

        if (!hasQuery) {
            items = category == null
                    ? foodRepository.findByActiveTrueOrderByNameAsc()
                    : foodRepository.findByActiveTrueAndCategoryOrderByNameAsc(category);
        } else {
            String likePattern = FoodSearchSupport.toContainsLikePattern(q);
            items = category == null
                    ? foodRepository.searchActive(likePattern)
                    : foodRepository.searchActiveByCategory(category, likePattern);
        }

        return FoodItem.excludeRestricted(items, excludedTags).stream()
                .map(FoodResponse::from)
                .toList();
    }

    @GetMapping("/best-protein-value")
    @Operation(summary = "Ordena Alimentos Compraveis pelo melhor custo-beneficio (Proteina por Real)")
    public List<FoodResponse> bestProteinValue(
            @RequestParam(required = false) @Min(value = 1, message = "O limite deve ser no minimo 1") Integer limit) {
        Stream<FoodResponse> ranked = foodRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.proteinPerReal().signum() > 0)
                .sorted(Comparator.comparing(FoodItem::proteinPerReal).reversed()
                        .thenComparing(FoodItem::getName))
                .map(FoodResponse::from);

        if (limit != null) {
            ranked = ranked.limit(limit);
        }
        return ranked.toList();
    }
}
