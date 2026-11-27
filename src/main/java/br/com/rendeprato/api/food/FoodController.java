package br.com.rendeprato.api.food;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Comparator;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/foods")
@Tag(name = "Alimentos", description = "Catalogo nutricional e de precos de referencia")
public class FoodController {

    private final FoodRepository foodRepository;

    public FoodController(FoodRepository foodRepository) {
        this.foodRepository = foodRepository;
    }

    @GetMapping
    @Operation(summary = "Lista alimentos ativos com valores nutricionais e preco medio")
    public List<FoodResponse> listFoods(@RequestParam(required = false) FoodCategory category) {
        List<FoodItem> items = category == null
                ? foodRepository.findByActiveTrueOrderByNameAsc()
                : foodRepository.findByActiveTrueAndCategoryOrderByNameAsc(category);
        return items.stream().map(FoodResponse::from).toList();
    }

    @GetMapping("/best-protein-value")
    @Operation(summary = "Ordena alimentos pelo melhor custo-beneficio (gramas de proteina por Real)")
    public List<FoodResponse> bestProteinValue() {
        return foodRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(item -> item.proteinPerReal().signum() > 0)
                .sorted(Comparator.comparing(FoodItem::proteinPerReal).reversed())
                .map(FoodResponse::from)
                .toList();
    }
}
