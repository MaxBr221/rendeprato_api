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

    @Test
    void shouldCountPantryMacrosAtZeroCostAndRespectWeeklyGramCapWithoutDuplicatePurchase() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(sampleCatalog());

        // Peito de frango (id=1, 32g prot/100g, 159 kcal/100g, unitGrams=1000): 3000g = teto semanal completo (960.0g prot, 4770 kcal)
        // Arroz branco (id=5, 7.2g prot/100g, 358 kcal/100g, unitGrams=1000): 500g = meia embalagem (36.0g prot, 1790 kcal)
        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("60.00"),
                GoalType.HIPERTROFIA,
                140,
                List.of(),
                null,
                List.of(
                        new PantryItemRequest(1L, 3000),
                        new PantryItemRequest(5L, 500)));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .doesNotContain(1L);

        BigDecimal shoppingSumBrl = response.shoppingList().stream()
                .map(ShoppingBasketItemResponse::totalPriceBrl)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(response.estimatedTotalBrl()).isEqualByComparingTo(shoppingSumBrl);
        assertThat(response.remainingBudgetBrl())
                .isEqualByComparingTo(new BigDecimal("60.00").subtract(shoppingSumBrl));

        assertThat(response.pantryItemsUsed()).hasSize(2);
        PantryItemUsedResponse riceUsed = response.pantryItemsUsed().get(0);
        assertThat(riceUsed.foodId()).isEqualTo(5L);
        assertThat(riceUsed.availableGrams()).isEqualTo(500);
        assertThat(riceUsed.totalProteinGrams()).isEqualByComparingTo("36.0");
        assertThat(riceUsed.totalCalories()).isEqualByComparingTo("1790");

        PantryItemUsedResponse chickenUsed = response.pantryItemsUsed().get(1);
        assertThat(chickenUsed.foodId()).isEqualTo(1L);
        assertThat(chickenUsed.availableGrams()).isEqualTo(3000);
        assertThat(chickenUsed.totalProteinGrams()).isEqualByComparingTo("960.0");
        assertThat(chickenUsed.totalCalories()).isEqualByComparingTo("4770");

        BigDecimal purchasedProtein = response.shoppingList().stream()
                .map(ShoppingBasketItemResponse::totalProteinGrams)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // 960.0 + 36.0 = 996.0g vindos da despensa => sozinhos ja entregam > 142g/dia
        assertThat(response.estimatedDailyProteinGrams())
                .isGreaterThan(purchasedProtein.divide(BigDecimal.valueOf(7), 1, java.math.RoundingMode.HALF_UP))
                .isGreaterThanOrEqualTo(new BigDecimal("142.3"));
    }

    @Test
    void shouldIgnorePantryItemMatchingExcludedTagsAndEmitEducationalNote() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(sampleCatalog());

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("90.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                80,
                List.of("lactose"),
                null,
                List.of(new PantryItemRequest(3L, 1000)));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.pantryItemsUsed()).isEmpty();
        assertThat(response.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .doesNotContain(3L);
        assertThat(response.notes())
                .anyMatch(note -> note.contains("despensa") && note.contains("restricoes"));
    }

    @Test
    void shouldAllowEmptyShoppingListWhenPantryAlreadyCoversFoodAndNoItemFitsBudget() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(
                food(1L, "Kit proteico caro", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "200", "30", "10", "5", "0", "pacote 2 kg", 2000, "45.00", "")));

        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("35.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                60,
                List.of(),
                null,
                List.of(new PantryItemRequest(1L, 2000)));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.shoppingList()).isEmpty();
        assertThat(response.estimatedTotalBrl()).isEqualByComparingTo("0.00");
        assertThat(response.remainingBudgetBrl()).isEqualByComparingTo("35.00");
        assertThat(response.pantryItemsUsed()).hasSize(1);
        assertThat(response.estimatedDailyProteinGrams()).isEqualByComparingTo("85.7");
        assertThat(response.estimatedDailyCalories()).isEqualByComparingTo("571");
    }

    @Test
    void shouldSkipInitialPurchaseWhenOneUnitInPantryAndCapPartialReinforcementWithExactDailyMacros() {
        // Frango: 25g prot/100g, 100 kcal/100g, 1000g/un, R$ 20,00 (teto = 3000g)
        // Arroz:  7g prot/100g,  350 kcal/100g, 1000g/un, R$ 10,00 (teto = 3000g)
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(
                food(1L, "Frango peito", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "100", "25", "0", "2", "0", "1 kg", 1000, "20.00", ""),
                food(2L, "Arroz agulhinha", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "350", "7", "78", "1", "1", "1 kg", 1000, "10.00", "")));

        // 1500g de Frango na despensa (>= 1000g dispensa compra inicial; teto restante = 1500g -> max +1 un no reforco)
        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("60.00"),
                GoalType.EMAGRECIMENTO,
                105,
                List.of(),
                null,
                List.of(new PantryItemRequest(1L, 1500)));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.shoppingList()).hasSize(2);
        ShoppingBasketItemResponse boughtChicken = response.shoppingList().stream()
                .filter(i -> i.foodId().equals(1L))
                .findFirst()
                .orElseThrow();
        ShoppingBasketItemResponse boughtRice = response.shoppingList().stream()
                .filter(i -> i.foodId().equals(2L))
                .findFirst()
                .orElseThrow();

        assertThat(boughtChicken.quantity()).isEqualTo(1);
        assertThat(boughtRice.quantity()).isEqualTo(2);
        assertThat(response.estimatedTotalBrl()).isEqualByComparingTo("40.00");
        assertThat(response.remainingBudgetBrl()).isEqualByComparingTo("20.00");
        // Proteina semanal: 375g (despensa) + 250g (1kg frango) + 140g (2kg arroz) = 765g -> 765 / 7 = 109.3g/dia
        assertThat(response.estimatedDailyProteinGrams()).isEqualByComparingTo("109.3");
        // Calorias semanais: 1500 (despensa) + 1000 (1kg frango) + 7000 (2kg arroz) = 9500 -> 9500 / 7 = 1357 kcal/dia
        assertThat(response.estimatedDailyCalories()).isEqualByComparingTo("1357");
    }

    @Test
    void shouldPrioritizePromotionalFoodIdsWithinBudgetWithoutBypassingExcludedTags() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        // Sem promocao, Peito de frango (id=2, R$ 21,90) tem melhor proteina/R$ que Sardinha (id=1, peixe).
        // Com promotionalFoodIds = [1, 4], Arroz integral (id=4, R$ 7,99) deve vencer Arroz branco (id=3, R$ 6,49)
        // enquanto Sardinha (id=1, tag peixe) continua excluida por excludedTags=["peixe"].
        PlanSimulationRequest request = new PlanSimulationRequest(
                new BigDecimal("80.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                90,
                List.of("peixe"),
                null,
                null,
                List.of(1L, 4L));

        PlanSimulationResponse response = service.simulate(request);

        assertThat(response.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("80.00"));
        assertThat(response.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .contains(4L)
                .doesNotContain(1L);
    }

    @Test
    void shouldDefaultToSinglePersonHouseholdMetrics() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        PlanSimulationResponse single = service.simulate(new PlanSimulationRequest(
                new BigDecimal("90.00"), GoalType.HIPERTROFIA, 110, List.of(), null));

        assertThat(single.householdSize()).isEqualTo(1);
        assertThat(single.perPersonDailyProteinGrams()).isEqualByComparingTo(single.estimatedDailyProteinGrams());
        assertThat(single.perPersonWeeklyCostBrl()).isEqualByComparingTo(single.estimatedTotalBrl());
    }

    @Test
    void shouldSumCoupleProfilesAndUnionExcludedTags() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        PlanSimulationResponse couple = service.simulate(new PlanSimulationRequest(
                new BigDecimal("220.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                null,
                List.of(),
                null,
                null,
                null,
                null,
                List.of(
                        new HouseholdMemberProfileRequest("Adulto 1", GoalType.HIPERTROFIA, 110, List.of("peixe")),
                        new HouseholdMemberProfileRequest("Adulto 2", GoalType.EMAGRECIMENTO, 80, List.of("lactose")))));

        assertThat(couple.householdSize()).isEqualTo(2);
        assertThat(couple.targetDailyProteinGrams()).isEqualTo(190);
        assertThat(couple.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("220.00"));
        assertThat(couple.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .doesNotContain(1L, 5L);
    }

    @Test
    void shouldConsolidateWholePackagesForFourPersonFamilyWithinBudget() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        PlanSimulationResponse family = service.simulate(new PlanSimulationRequest(
                new BigDecimal("400.00"),
                GoalType.HIPERTROFIA,
                100,
                List.of("peixe", "lactose"),
                null,
                null,
                null,
                4,
                null));

        assertThat(family.householdSize()).isEqualTo(4);
        assertThat(family.targetDailyProteinGrams()).isEqualTo(400);
        assertThat(family.estimatedTotalBrl()).isLessThanOrEqualTo(new BigDecimal("400.00"));
        assertThat(family.perPersonWeeklyCostBrl())
                .isEqualByComparingTo(family.estimatedTotalBrl().divide(BigDecimal.valueOf(4), 2, java.math.RoundingMode.HALF_UP));
        assertThat(family.perPersonDailyProteinGrams())
                .isEqualByComparingTo(family.estimatedDailyProteinGrams().divide(BigDecimal.valueOf(4), 1, java.math.RoundingMode.HALF_UP));
        assertThat(family.shoppingList())
                .anySatisfy(item -> assertThat(item.quantity()).isGreaterThan(3));
    }

    @Test
    void shouldRejectMismatchedHouseholdSizeAndProfiles() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(nutritionalRestrictionCatalog());

        PlanSimulationRequest invalidMismatch = new PlanSimulationRequest(
                new BigDecimal("150.00"),
                GoalType.ECONOMIA_SAUDAVEL,
                null,
                List.of(),
                null,
                null,
                null,
                3,
                List.of(
                        new HouseholdMemberProfileRequest("Pessoa 1", GoalType.ECONOMIA_SAUDAVEL, 90, List.of()),
                        new HouseholdMemberProfileRequest("Pessoa 2", GoalType.ECONOMIA_SAUDAVEL, 90, List.of())));

        assertThatThrownBy(() -> service.simulate(invalidMismatch))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("householdSize");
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
