package br.com.rendeprato.api.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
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

class BasketSwapServiceTest {

    private FoodRepository foodRepository;
    private BasketSwapService basketSwapService;

    @BeforeEach
    void setUp() {
        foodRepository = mock(FoodRepository.class);
        ShoppingBasketOptimizerService optimizerService = new ShoppingBasketOptimizerService(foodRepository);
        basketSwapService = new BasketSwapService(foodRepository, optimizerService);
    }

    @Test
    void shouldListCheaperAndEqualAlternativesInSameCategoryRespectingRestrictionsAndDeltas() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(swapCatalog());

        // Patinho (id=1): 1 kg, R$ 39,90, 35.9g/100g -> 359.0g prot, 1330 kcal
        // Excluindo lactose/ovo: sobra Figado de frango (id=2, R$ 9,90, 175.9g prot, 1065 kcal -> 2 un = R$ 19,80, 351.8g prot, 2130 kcal)
        // e Peito de frango (id=3, R$ 21,90, 215.0g prot, 1190 kcal -> 2 un custaria R$ 43,80 > 39,90, reduz para 1 un = R$ 21,90)
        // File mignon (id=6, R$ 69,90) > 39,90 e Queijo minas (id=4, lactose) e Arroz (id=7, CARBOIDRATO) nao entram!
        SubstitutionQueryRequest query = new SubstitutionQueryRequest(
                1L,
                1,
                List.of(),
                List.of("lactose", "ovo"),
                null,
                null,
                10);

        SubstitutionListResponse response = basketSwapService.listSubstitutions(query);

        assertThat(response.targetFoodId()).isEqualTo(1L);
        assertThat(response.currentTotalPriceBrl()).isEqualByComparingTo("39.90");
        assertThat(response.alternatives()).hasSize(2);

        SubstitutionOptionResponse first = response.alternatives().get(0);
        assertThat(first.foodId()).isEqualTo(2L);
        assertThat(first.suggestedQuantity()).isEqualTo(2);
        assertThat(first.totalPriceBrl()).isEqualByComparingTo("19.80");
        assertThat(first.priceDeltaBrl()).isEqualByComparingTo("-20.10");
        assertThat(first.totalProteinGrams()).isEqualByComparingTo("351.8");
        assertThat(first.proteinDeltaGrams()).isEqualByComparingTo("-7.2");
        assertThat(first.totalCalories()).isEqualByComparingTo("2130");
        assertThat(first.calorieDelta()).isEqualByComparingTo("800");
        assertThat(first.cheaper()).isTrue();

        SubstitutionOptionResponse second = response.alternatives().get(1);
        assertThat(second.foodId()).isEqualTo(3L);
        assertThat(second.suggestedQuantity()).isEqualTo(1);
        assertThat(second.totalPriceBrl()).isEqualByComparingTo("21.90");
        assertThat(second.priceDeltaBrl()).isEqualByComparingTo("-18.00");
        assertThat(second.proteinDeltaGrams()).isEqualByComparingTo("-144.0");
    }

    @Test
    void shouldReturnEmptyAlternativesAndClearMessageWhenTargetIsAlreadyCheapestInCategory() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(swapCatalog());

        // Figado de frango (id=2, R$ 9,90) ja e a proteina mais barata do catalogo de teste
        SubstitutionQueryRequest query = new SubstitutionQueryRequest(
                2L,
                1,
                null,
                null,
                null,
                null,
                10);

        SubstitutionListResponse response = basketSwapService.listSubstitutions(query);

        assertThat(response.alternatives()).isEmpty();
        assertThat(response.message()).contains("menor ou igual custo");
    }

    @Test
    void shouldRespectPantryCapEqualPriceOrderingCarbFruitEquivalenceMergeExistingAndNotFound() {
        List<FoodItem> extendedCatalog = List.of(
                food(1L, "Patinho", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "133", "30.0", "0", "4", "0", "1 kg", 1000, "20.00", ""),
                food(2L, "Frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "120", "25.0", "0", "3", "0", "1 kg", 1000, "20.00", ""),
                food(3L, "Ovo", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "143", "15.0", "1", "9", "0", "cartela", 1000, "15.00", ""),
                food(4L, "Arroz integral", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "360", "7.3", "77", "2", "4", "1 kg", 1000, "9.00", ""),
                food(5L, "Macarrao", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "360", "10.0", "75", "1", "3", "pacote 500g", 500, "4.00", ""),
                food(6L, "Maca nacional", FoodCategory.FRUTA, MarketSection.HORTIFRUTI,
                        "56", "0.3", "15", "0", "1", "1 kg", 1000, "8.90", ""),
                food(7L, "Banana prata", FoodCategory.FRUTA, MarketSection.HORTIFRUTI,
                        "98", "1.3", "26", "0", "2", "penca 500g", 500, "3.50", ""));
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(extendedCatalog);

        // 1. Ovo (3000g na despensa = teto cheio) e descartado; Frango tem mesmo preco R$ 20,00 (cheaper = false)
        SubstitutionListResponse proteinSubs = basketSwapService.listSubstitutions(new SubstitutionQueryRequest(
                1L, 1, null, null, Map.of(3L, new BigDecimal("10.00")),
                List.of(new PantryItemRequest(3L, 3000)), null));
        assertThat(proteinSubs.alternatives()).hasSize(1);
        assertThat(proteinSubs.alternatives().get(0).foodId()).isEqualTo(2L);
        assertThat(proteinSubs.alternatives().get(0).priceDeltaBrl()).isEqualByComparingTo("0.00");
        assertThat(proteinSubs.alternatives().get(0).cheaper()).isFalse();

        // 2. Equivalencia por calorias em CARBOIDRATO: 1kg Arroz (3600 kcal, R$ 9,00) -> 2 pacotes 500g Macarrao (3600 kcal, R$ 8,00)
        SubstitutionListResponse carbSubs = basketSwapService.listSubstitutions(
                new SubstitutionQueryRequest(4L, 1, null, null, null, null, null));
        assertThat(carbSubs.alternatives()).hasSize(1);
        assertThat(carbSubs.alternatives().get(0).suggestedQuantity()).isEqualTo(2);
        assertThat(carbSubs.alternatives().get(0).totalPriceBrl()).isEqualByComparingTo("8.00");

        // 3. Equivalencia por peso em FRUTA: 1kg Maca (1000g, R$ 8,90) -> 2 pencas 500g Banana (1000g, R$ 7,00)
        SubstitutionListResponse fruitSubs = basketSwapService.listSubstitutions(
                new SubstitutionQueryRequest(6L, 1, null, null, null, null, null));
        assertThat(fruitSubs.alternatives()).hasSize(1);
        assertThat(fruitSubs.alternatives().get(0).suggestedQuantity()).isEqualTo(2);
        assertThat(fruitSubs.alternatives().get(0).totalPriceBrl()).isEqualByComparingTo("7.00");

        // 4. Mesclagem quando toFoodId ja esta na cesta + validacao de teto de fromFoodId + 404 para inexistente
        PlanSimulationResponse merged = basketSwapService.applySwap(new BasketSwapRequest(
                new BigDecimal("80.00"),
                GoalType.HIPERTROFIA,
                80,
                List.of(),
                null,
                null,
                List.of(new BasketItemInput(1L, 1), new BasketItemInput(3L, 1)),
                1L,
                3L,
                2));
        assertThat(merged.shoppingList()).hasSize(1);
        assertThat(merged.shoppingList().get(0).foodId()).isEqualTo(3L);
        assertThat(merged.shoppingList().get(0).quantity()).isEqualTo(3);

        assertThatThrownBy(() -> basketSwapService.applySwap(new BasketSwapRequest(
                new BigDecimal("100.00"), GoalType.HIPERTROFIA, 80, List.of(), null, null,
                List.of(new BasketItemInput(1L, 5)), 1L, 3L, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("teto semanal");

        assertThatThrownBy(() -> basketSwapService.listSubstitutions(
                new SubstitutionQueryRequest(999L, 1, null, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldApplySwapPreservingOtherBasketItemsAndRecalculatingExactBigDecimalTotals() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(swapCatalog());

        // Cesta inicial: 1x Patinho (R$ 39,90) + 1x Arroz (R$ 6,49) + 1x Feijao (R$ 7,90) = R$ 54,29
        // Troca Patinho (id=1) -> Figado de frango (id=2): equivalencia = 2 un x R$ 9,90 = R$ 19,80
        // Novo total esperado: 19,80 + 6,49 + 7,90 = R$ 34,19; saldo restante de R$ 100,00 = R$ 65,81
        BasketSwapRequest swapRequest = new BasketSwapRequest(
                new BigDecimal("100.00"),
                GoalType.HIPERTROFIA,
                90,
                List.of(),
                null,
                null,
                List.of(
                        new BasketItemInput(1L, 1),
                        new BasketItemInput(7L, 1),
                        new BasketItemInput(8L, 1)),
                1L,
                2L,
                null);

        PlanSimulationResponse updated = basketSwapService.applySwap(swapRequest);

        assertThat(updated.shoppingList())
                .extracting(ShoppingBasketItemResponse::foodId)
                .containsExactlyInAnyOrder(2L, 7L, 8L)
                .doesNotContain(1L);

        ShoppingBasketItemResponse swappedItem = updated.shoppingList().stream()
                .filter(i -> i.foodId().equals(2L))
                .findFirst()
                .orElseThrow();
        assertThat(swappedItem.quantity()).isEqualTo(2);
        assertThat(swappedItem.totalPriceBrl()).isEqualByComparingTo("19.80");

        assertThat(updated.estimatedTotalBrl()).isEqualByComparingTo("34.19");
        assertThat(updated.remainingBudgetBrl()).isEqualByComparingTo("65.81");
        // Proteina semanal: 351.8g (2kg figado) + 72.0g (1kg arroz) + 200.0g (1kg feijao) = 623.8g -> /7 = 89.1g/dia
        assertThat(updated.estimatedDailyProteinGrams()).isEqualByComparingTo("89.1");
        // Calorias semanais: 2130 + 3580 + 3290 = 9000 -> /7 = 1286 kcal/dia
        assertThat(updated.estimatedDailyCalories()).isEqualByComparingTo("1286");
    }

    @Test
    void shouldRejectSwapOnBudgetOverflowRestrictedTargetIncompatibleCategoryOrMissingOrigin() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(swapCatalog());

        // 1. Estouro de orcamento: trocar Figado (R$ 9,90) por File mignon (R$ 69,90) com orcamento de R$ 50,00
        BasketSwapRequest overBudget = new BasketSwapRequest(
                new BigDecimal("50.00"),
                GoalType.HIPERTROFIA,
                90,
                List.of(),
                null,
                null,
                List.of(new BasketItemInput(2L, 1), new BasketItemInput(7L, 1)),
                2L,
                6L,
                1);
        assertThatThrownBy(() -> basketSwapService.applySwap(overBudget))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Orcamento semanal insuficiente");

        // 2. Substituto bloqueado por excludedTags (Queijo minas tem lactose)
        BasketSwapRequest restrictedTarget = new BasketSwapRequest(
                new BigDecimal("100.00"),
                GoalType.HIPERTROFIA,
                90,
                List.of("lactose"),
                null,
                null,
                List.of(new BasketItemInput(1L, 1)),
                1L,
                4L,
                1);
        assertThatThrownBy(() -> basketSwapService.applySwap(restrictedTarget))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("restricoes");

        // 3. Categoria incompativel (Patinho PROTEINA -> Arroz CARBOIDRATO)
        BasketSwapRequest wrongCategory = new BasketSwapRequest(
                new BigDecimal("100.00"),
                GoalType.HIPERTROFIA,
                90,
                List.of(),
                null,
                null,
                List.of(new BasketItemInput(1L, 1)),
                1L,
                7L,
                1);
        assertThatThrownBy(() -> basketSwapService.applySwap(wrongCategory))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("categoria");

        // 4. Alimento de origem nao esta na cesta atual
        BasketSwapRequest missingOrigin = new BasketSwapRequest(
                new BigDecimal("100.00"),
                GoalType.HIPERTROFIA,
                90,
                List.of(),
                null,
                null,
                List.of(new BasketItemInput(7L, 1)),
                1L,
                2L,
                1);
        assertThatThrownBy(() -> basketSwapService.applySwap(missingOrigin))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cesta atual");
    }

    private List<FoodItem> swapCatalog() {
        return List.of(
                food(1L, "Patinho bovino cru", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "133", "35.9", "0", "4.5", "0", "1 kg", 1000, "39.90", "carne"),
                food(2L, "Figado de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "106.5", "17.59", "0", "3.5", "0", "bandeja 1 kg", 1000, "9.90", "carne"),
                food(3L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "119", "21.5", "0", "3.0", "0", "1 kg", 1000, "21.90", "carne"),
                food(4L, "Queijo minas frescal", FoodCategory.PROTEINA, MarketSection.LATICINIOS,
                        "264", "17.4", "3.2", "20.2", "0", "peca 500g", 500, "18.90", "lactose,leite"),
                food(5L, "Ovo de galinha", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "143", "13.0", "1.6", "8.9", "0", "cartela 20 un.", 1000, "16.90", "ovo"),
                food(6L, "File mignon", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                        "143", "32.8", "0", "5.6", "0", "1 kg", 1000, "69.90", "carne"),
                food(7L, "Arroz branco", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                        "358", "7.2", "78.8", "0.3", "1.6", "1 kg", 1000, "6.49", ""),
                food(8L, "Feijao carioca", FoodCategory.LEGUMINOSA, MarketSection.MERCEARIA,
                        "329", "20.0", "61.2", "1.3", "8.5", "1 kg", 1000, "7.90", ""));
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
