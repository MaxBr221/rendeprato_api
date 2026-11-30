package br.com.rendeprato.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.MarketSection;
import br.com.rendeprato.api.food.UpsertUserFoodPricesRequest;
import br.com.rendeprato.api.food.UserFoodPriceService;
import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.planner.PantryItemRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

class WeeklyPlanServiceTest {

    private WeeklyPlanRepository weeklyPlanRepository;
    private WeeklyPlanItemRepository weeklyPlanItemRepository;
    private WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private FoodRepository foodRepository;
    private UserProfileService userProfileService;
    private UserFoodPriceService userFoodPriceService;
    private WeeklyPlanService weeklyPlanService;

    private Jwt jwtUserA;
    private UserAccount userA;

    @BeforeEach
    void setUp() {
        weeklyPlanRepository = mock(WeeklyPlanRepository.class);
        weeklyPlanItemRepository = mock(WeeklyPlanItemRepository.class);
        weeklyPlanPantryItemRepository = mock(WeeklyPlanPantryItemRepository.class);
        foodRepository = mock(FoodRepository.class);
        userProfileService = mock(UserProfileService.class);
        userFoodPriceService = mock(UserFoodPriceService.class);

        weeklyPlanService = new WeeklyPlanService(
                weeklyPlanRepository,
                weeklyPlanItemRepository,
                weeklyPlanPantryItemRepository,
                foodRepository,
                userProfileService,
                userFoodPriceService);

        jwtUserA = Jwt.withTokenValue("tok-a")
                .header("alg", "HS256")
                .subject("10")
                .build();
        userA = new UserAccount("Marina", "marina@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(userA, "id", 10L);

        when(userProfileService.requireActiveUser(jwtUserA)).thenReturn(userA);
        when(userProfileService.requireActiveUserForUpdate(jwtUserA)).thenReturn(userA);
    }

    @Test
    void shouldCreateWeeklyPlanResolvingSavedAndReferencePricesAndCountingPantryAtZeroCost() {
        FoodItem chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                "120", "25.0", "1 kg", 1000, "21.90");
        FoodItem rice = food(2L, "Arroz branco", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                "350", "7.0", "1 kg", 1000, "6.50");
        FoodItem beans = food(3L, "Feijao carioca", FoodCategory.LEGUMINOSA, MarketSection.MERCEARIA,
                "330", "20.0", "1 kg", 1000, "7.90");
        FoodItem banana = food(4L, "Banana prata", FoodCategory.FRUTA, MarketSection.HORTIFRUTI,
                "100", "1.3", "1 kg", 1000, "6.00");

        when(foodRepository.requireDistinctActiveByIds(anyList(), any()))
                .thenAnswer(inv -> {
                    List<Long> ids = inv.getArgument(0);
                    return ids.contains(3L)
                            ? Map.of(3L, beans)
                            : Map.of(1L, chicken, 2L, rice, 4L, banana);
                });
        when(userFoodPriceService.loadSavedPriceMap(jwtUserA))
                .thenReturn(Map.of(1L, new BigDecimal("19.50")));

        when(weeklyPlanRepository.saveAndFlush(any(WeeklyPlan.class))).thenAnswer(inv -> {
            WeeklyPlan plan = inv.getArgument(0);
            ReflectionTestUtils.setField(plan, "id", 100L);
            return plan;
        });

        AtomicLong itemSeq = new AtomicLong(1);
        when(weeklyPlanItemRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> {
            List<WeeklyPlanItem> items = inv.getArgument(0);
            for (WeeklyPlanItem item : items) {
                ReflectionTestUtils.setField(item, "id", itemSeq.getAndIncrement());
            }
            return items;
        });
        when(weeklyPlanPantryItemRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        // Frango usa preco salvo R$ 19,50 (2 un = R$ 39,00; 500g prot; 2400 kcal)
        // Arroz usa preco explicito R$ 6,10 (1 un = R$ 6,10; 70g prot; 3500 kcal)
        // Banana sem preco salvo nem explicito -> cai no defaultPriceBrl R$ 6,00 (1 un = R$ 6,00; 13g prot; 1000 kcal)
        // Despensa: 500g Feijao (R$ 0,00; 100g prot; 1650 kcal)
        CreateWeeklyPlanRequest request = new CreateWeeklyPlanRequest(
                "  Semana Economica  ",
                GoalType.HIPERTROFIA,
                new BigDecimal("80.00"),
                90,
                Set.of("Lactose"),
                List.of(
                        new CreatePlanItemRequest(1L, 2, null),
                        new CreatePlanItemRequest(2L, 1, new BigDecimal("6.10")),
                        new CreatePlanItemRequest(4L, 1, null)),
                List.of(new PantryItemRequest(3L, 500)));

        WeeklyPlanDetailResponse created = weeklyPlanService.createPlan(jwtUserA, request);

        assertThat(created.id()).isEqualTo(100L);
        assertThat(created.title()).isEqualTo("Semana Economica");
        assertThat(created.status()).isEqualTo(WeeklyPlanStatus.ACTIVE);
        assertThat(created.estimatedTotalBrl()).isEqualByComparingTo("51.10");
        assertThat(created.checkedItemsTotalBrl()).isEqualByComparingTo("0.00");
        assertThat(created.remainingBudgetBrl()).isEqualByComparingTo("28.90");
        assertThat(created.overBudget()).isFalse();
        assertThat(created.totalItemsCount()).isEqualTo(3);
        assertThat(created.checkedItemsCount()).isEqualTo(0);
        // Proteina semanal: 500 + 70 + 13 + 100 = 683g -> /7 = 97.6g/dia
        assertThat(created.estimatedDailyProteinGrams()).isEqualByComparingTo("97.6");
        // Calorias semanais: 2400 + 3500 + 1000 + 1650 = 8550 -> /7 = 1221 kcal/dia
        assertThat(created.estimatedDailyCalories()).isEqualByComparingTo("1221");
        assertThat(created.pantryItemsUsed()).hasSize(1);
    }

    @Test
    void shouldUpdateMarketChecklistAndShelfPriceSignalingOverBudgetAndSyncingUserFoodPrice() {
        FoodItem chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                "120", "25.0", "1 kg", 1000, "21.90");
        FoodItem rice = food(2L, "Arroz branco", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA,
                "350", "7.0", "1 kg", 1000, "6.50");

        WeeklyPlan plan = new WeeklyPlan(userA, "Ida ao Mercado", GoalType.ECONOMIA_SAUDAVEL,
                new BigDecimal("50.00"), 70, Set.of());
        ReflectionTestUtils.setField(plan, "id", 200L);

        WeeklyPlanItem itemChicken = new WeeklyPlanItem(plan, chicken, 2, new BigDecimal("20.00"));
        ReflectionTestUtils.setField(itemChicken, "id", 11L);
        WeeklyPlanItem itemRice = new WeeklyPlanItem(plan, rice, 1, new BigDecimal("6.50"));
        ReflectionTestUtils.setField(itemRice, "id", 12L);

        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(200L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(200L)).thenReturn(List.of(itemChicken, itemRice));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(200L)).thenReturn(List.of());

        // Marca frango no carrinho com preco real de gondola R$ 23,50 e quantity = 3 (3 x 23,50 = R$ 70,50 + R$ 6,50 arroz = R$ 77,00 > R$ 50,00!)
        WeeklyPlanDetailResponse updated = weeklyPlanService.updateMarketItem(
                jwtUserA,
                200L,
                11L,
                new UpdatePlanItemMarketRequest(true, new BigDecimal("23.50"), 3, null));

        assertThat(updated.checkedItemsCount()).isEqualTo(1);
        assertThat(updated.checkedItemsTotalBrl()).isEqualByComparingTo("70.50");
        assertThat(updated.estimatedTotalBrl()).isEqualByComparingTo("77.00");
        assertThat(updated.remainingBudgetBrl()).isEqualByComparingTo("-27.00");
        assertThat(updated.overBudget()).isTrue();
        assertThat(updated.notes()).anyMatch(n -> n.contains("ultrapassou"));

        verify(userFoodPriceService).upsertPrices(any(Jwt.class), any(UpsertUserFoodPricesRequest.class));
    }

    @Test
    void shouldBlockMarketEditWhenCompletedAllowReopeningAndDuplicateResettingCheckedState() {
        FoodItem chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS,
                "120", "25.0", "1 kg", 1000, "21.90");
        WeeklyPlan plan = new WeeklyPlan(userA, "Semana 1", GoalType.HIPERTROFIA,
                new BigDecimal("60.00"), 80, Set.of());
        ReflectionTestUtils.setField(plan, "id", 300L);

        WeeklyPlanItem itemChicken = new WeeklyPlanItem(plan, chicken, 1, new BigDecimal("21.90"));
        ReflectionTestUtils.setField(itemChicken, "id", 21L);
        itemChicken.applyMarketUpdate(true, null, null);

        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(300L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanRepository.findByIdAndUserId(300L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(300L)).thenReturn(List.of(itemChicken));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(300L)).thenReturn(List.of());

        // Conclui semana
        WeeklyPlanDetailResponse completed = weeklyPlanService.updateStatus(
                jwtUserA, 300L, new UpdateWeeklyPlanStatusRequest(WeeklyPlanStatus.COMPLETED));
        assertThat(completed.status()).isEqualTo(WeeklyPlanStatus.COMPLETED);

        // Bloqueia edicao no Modo Mercado enquanto COMPLETED
        assertThatThrownBy(() -> weeklyPlanService.updateMarketItem(
                jwtUserA, 300L, 21L, new UpdatePlanItemMarketRequest(false, null, null, false)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Reabra");

        // Duplicar plano cria novo plano ACTIVE com checked = false
        when(weeklyPlanRepository.saveAndFlush(any(WeeklyPlan.class))).thenAnswer(inv -> {
            WeeklyPlan copy = inv.getArgument(0);
            ReflectionTestUtils.setField(copy, "id", 301L);
            return copy;
        });
        when(weeklyPlanItemRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> {
            List<WeeklyPlanItem> items = inv.getArgument(0);
            ReflectionTestUtils.setField(items.get(0), "id", 22L);
            return items;
        });
        when(weeklyPlanPantryItemRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

        WeeklyPlanDetailResponse duplicated = weeklyPlanService.duplicatePlan(jwtUserA, 300L, null);
        assertThat(duplicated.id()).isEqualTo(301L);
        assertThat(duplicated.status()).isEqualTo(WeeklyPlanStatus.ACTIVE);
        assertThat(duplicated.checkedItemsCount()).isEqualTo(0);
        assertThat(duplicated.items().get(0).checked()).isFalse();

        // Reabrir plano original volta a ACTIVE
        WeeklyPlanDetailResponse reopened = weeklyPlanService.updateStatus(
                jwtUserA, 300L, new UpdateWeeklyPlanStatusRequest(WeeklyPlanStatus.ACTIVE));
        assertThat(reopened.status()).isEqualTo(WeeklyPlanStatus.ACTIVE);
    }

    @Test
    void shouldReturnNotFoundForForeignPlanAndRejectEmptyMarketPatch() {
        when(weeklyPlanRepository.findByIdAndUserId(999L, 10L)).thenReturn(Optional.empty());
        when(weeklyPlanRepository.deleteByIdAndUserId(999L, 10L)).thenReturn(0);

        assertThatThrownBy(() -> weeklyPlanService.getPlanDetail(jwtUserA, 999L))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> weeklyPlanService.deletePlan(jwtUserA, 999L))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThatThrownBy(() -> weeklyPlanService.updateMarketItem(
                jwtUserA, 200L, 11L, new UpdatePlanItemMarketRequest(null, null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(userFoodPriceService, never()).upsertPrices(any(), any());
    }

    private FoodItem food(
            Long id,
            String name,
            FoodCategory category,
            MarketSection section,
            String kcal,
            String protein,
            String unitLabel,
            int unitGrams,
            String price) {
        FoodItem item = new FoodItem(
                name,
                category,
                section,
                new BigDecimal(kcal),
                new BigDecimal(protein),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                unitLabel,
                unitGrams,
                new BigDecimal(price),
                "");
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
