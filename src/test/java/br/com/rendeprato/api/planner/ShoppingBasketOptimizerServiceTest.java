package br.com.rendeprato.api.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.MarketSection;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ShoppingBasketOptimizerServiceTest {

    private FoodRepository foodRepository;
    private ShoppingBasketOptimizerService service;

    @BeforeEach
    void setUp() {
        foodRepository = mock(FoodRepository.class);
        service = new ShoppingBasketOptimizerService(foodRepository);
    }

    @Test
    void shouldRespectWeeklyBudgetAndExcludeRestrictedTags() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(sampleCatalog());

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("100.00"),
                GoalType.HIPERTROFIA,
                100,
                List.of("lactose", "carne"),
                null);

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("100.00"));
        assertThat(response.remainingBudgetBrl()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(response.shoppingList())
                .extracting(ShoppingBasketItemResponse::name)
                .doesNotContain("Peito de frango", "Leite desnatado");
        assertThat(response.estimatedDailyProteinGrams()).isPositive();
    }

    @Test
    void shouldApplyCustomPricesOverDefaultCatalogPrices() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(sampleCatalog());

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("80.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                70,
                List.of(),
                Map.of(1L, new BigDecimal("15.00")));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("80.00"));
        assertThat(response.shoppingList())
                .filteredOn(item -> item.foodId().equals(1L))
                .allSatisfy(item -> assertThat(item.unitPriceBrl()).isEqualByComparingTo("15.00"));
    }

    @Test
    void shouldRejectNegativeCustomPrice() {
        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("80.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                70,
                List.of(),
                Map.of(1L, new BigDecimal("0.00")));

        assertThatThrownBy(() -> service.simulate(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("maior que zero");
    }

    @Test
    void shouldExcludeNutritionalRestrictionTagsWhileMeetingBudgetAndProteinGoal() {
        List<FoodItem> restrictedCatalog = nutritionalRestrictionCatalog();
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(restrictedCatalog);

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("100.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                80,
                List.of("alto_sodio", "alto_indice_glicemico", "acucar_adicionado"),
                null);

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("100.00"));
        assertThat(response.estimatedDailyProteinGrams()).isPositive();
        assertThat(response.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .doesNotContain(1L, 3L, 5L)
                .contains(2L, 4L);
    }

    @Test
    void shouldIncludeEducationalWarningWhenCombinedRestrictionsNarrowCatalog() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("100.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                80,
                List.of("alto_sodio", "alto_indice_glicemico", "acucar_adicionado"),
                null);

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.notes())
                .anyMatch(note -> note.contains("restricoes combinadas") && note.contains("nutricionista"));
    }

    @Test
    void shouldThrowBusinessRuleExceptionWhenCombinedRestrictionsExcludeAllFoods() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(
                food(1L, "Sardinha em lata drenada", FoodCategory.PROTEINA, MarketSection.MERCEARIA,
                        "285", "15.9", "0", "24.0", "0", "lata 125g", 125, "5.90", "peixe,alto_sodio"),
                food(2L, "Macarrao comum", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "371", "10.0", "77.9", "1.3", "2.9", "500g", 500, "4.49", "gluten,alto_indice_glicemico")));

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("100.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                80,
                List.of("alto_sodio", "alto_indice_glicemico"),
                null);

        assertThatThrownBy(() -> service.simulate(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Nenhum alimento ativo atende aos filtros");
    }

    private List<FoodItem> nutritionalRestrictionCatalog() {
        return List.of(
                food(1L, "Sardinha em lata drenada", FoodCategory.PROTEINA, MarketSection.MERCEARIA,
                        "285", "15.9", "0", "24.0", "0", "lata 125g", 125, "5.90", "peixe,alto_sodio"),
                food(2L, "Peito de frango sem pele", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "119", "21.5", "0", "3.0", "0", "1 kg", 1000, "21.90", "carne"),
                food(3L, "Arroz branco tipo 1 cru", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "358", "7.2", "78.8", "0.3", "1.6", "1 kg", 1000, "6.49", "alto_indice_glicemico"),
                food(4L, "Arroz integral cru", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "360", "7.3", "77.5", "1.9", "4.8", "1 kg", 1000, "7.99", ""),
                food(5L, "Bebida achocolatada", FoodCategory.PROTEINA, MarketSection.LATICINIOS,
                        "83", "2.1", "14.2", "2.2", "0.5", "1 L", 1000, "6.90", "lactose,acucar_adicionado"),
                food(6L, "Feijao carioca cru", FoodCategory.LEGUMINOSA, MarketSection.MERCEARIA,
                        "329", "20.0", "61.2", "1.3", "18.4", "1 kg", 1000, "7.90", ""),
                food(7L, "Cenoura", FoodCategory.VEGETAL, MarketSection.HORTIFRUTI,
                        "34", "1.3", "7.7", "0.2", "3.2", "1 kg", 1000, "4.99", ""));
    }

    private List<FoodItem> sampleCatalog() {
        return List.of(
                food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "159", "32", "0", "2.5", "0", "1 kg", 1000, "21.90", "carne"),
                food(2L, "Ovo inteiro", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "143", "13", "1.6", "8.9", "0", "cartela 20 un.", 1000, "16.90", "ovo"),
                food(3L, "Leite desnatado", FoodCategory.PROTEINA, MarketSection.LATICINIOS,
                        "34", "3.4", "4.9", "0.1", "0", "1 L", 1000, "5.49", "lactose,leite"),
                food(4L, "Feijao carioca", FoodCategory.LEGUMINOSA, MarketSection.MERCEARIA,
                        "329", "20", "61.2", "1.3", "8.5", "1 kg", 1000, "7.90", ""),
                food(5L, "Arroz branco", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "358", "7.2", "78.8", "0.3", "1.6", "1 kg", 1000, "6.49", ""),
                food(6L, "Cenoura", FoodCategory.VEGETAL, MarketSection.HORTIFRUTI,
                        "34", "1.3", "7.7", "0.2", "3.2", "1 kg", 1000, "4.99", ""),
                food(7L, "Banana prata", FoodCategory.FRUTA, MarketSection.HORTIFRUTI,
                        "98", "1.3", "26.0", "0.1", "2.0", "1 kg", 1000, "6.49", ""));
    }

    private FoodItem food(
            Long id,
            String name,
            FoodCategory category,
            MarketSection section,
            String kcal,
            String protein,
            String carbs,
            String fat,
            String fiber,
            String unitLabel,
            int unitGrams,
            String price,
            String tags) {
        FoodItem item = new FoodItem(
                name,
                category,
                section,
                new BigDecimal(kcal),
                new BigDecimal(protein),
                new BigDecimal(carbs),
                new BigDecimal(fat),
                new BigDecimal(fiber),
                unitLabel,
                unitGrams,
                new BigDecimal(price),
                tags);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
