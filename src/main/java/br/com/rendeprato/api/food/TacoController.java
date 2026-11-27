package br.com.rendeprato.api.food;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/taco")
@Tag(name = "Referencia TACO", description = "Base oficial completa da Tabela TACO 4a edicao (NEPA/UNICAMP)")
public class TacoController {

    private final TacoFoodRepository tacoFoodRepository;

    public TacoController(TacoFoodRepository tacoFoodRepository) {
        this.tacoFoodRepository = tacoFoodRepository;
    }

    @GetMapping
    @Operation(summary = "Consulta paginada dos 597 registros oficiais da Referencia TACO (NEPA/UNICAMP)")
    public TacoPageResponse listTacoFoods(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "A pagina deve ser maior ou igual a 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "O tamanho da pagina deve ser no minimo 1")
            @Max(value = 100, message = "O tamanho maximo da pagina e 100") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "tacoCode"));
        String likePattern = FoodSearchSupport.toContainsLikePattern(q);

        Page<TacoFood> result = (category == null || category.isBlank())
                ? tacoFoodRepository.searchAll(likePattern, pageable)
                : tacoFoodRepository.searchByCategory(category.trim(), likePattern, pageable);

        return TacoPageResponse.from(result);
    }
}
