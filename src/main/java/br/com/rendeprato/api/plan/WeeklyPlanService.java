package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.billing.BillingResource;
import br.com.rendeprato.api.billing.BillingService;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.UpsertUserFoodPricesRequest;
import br.com.rendeprato.api.food.UserFoodPriceItemRequest;
import br.com.rendeprato.api.food.UserFoodPriceService;
import br.com.rendeprato.api.planner.PantryItemRequest;
import br.com.rendeprato.api.planner.PantryItemUsedResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistencia, historico, duplicacao/reabertura e operacoes de Modo Mercado do Plano Semanal.
 */
@Service
public class WeeklyPlanService {

    private static final BigDecimal DAYS_IN_WEEK = BigDecimal.valueOf(7);

    private final WeeklyPlanRepository weeklyPlanRepository;
    private final WeeklyPlanItemRepository weeklyPlanItemRepository;
    private final WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private final FoodRepository foodRepository;
    private final UserProfileService userProfileService;
    private final UserFoodPriceService userFoodPriceService;
    private final BillingService billingService;

    public WeeklyPlanService(
            WeeklyPlanRepository weeklyPlanRepository,
            WeeklyPlanItemRepository weeklyPlanItemRepository,
            WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository,
            FoodRepository foodRepository,
            UserProfileService userProfileService,
            UserFoodPriceService userFoodPriceService
    ) {
        this(
                weeklyPlanRepository,
                weeklyPlanItemRepository,
                weeklyPlanPantryItemRepository,
                foodRepository,
                userProfileService,
                userFoodPriceService,
                null);
    }

    @Autowired
    public WeeklyPlanService(
            WeeklyPlanRepository weeklyPlanRepository,
            WeeklyPlanItemRepository weeklyPlanItemRepository,
            WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository,
            FoodRepository foodRepository,
            UserProfileService userProfileService,
            UserFoodPriceService userFoodPriceService,
            BillingService billingService
    ) {
        this.weeklyPlanRepository = weeklyPlanRepository;
        this.weeklyPlanItemRepository = weeklyPlanItemRepository;
        this.weeklyPlanPantryItemRepository = weeklyPlanPantryItemRepository;
        this.foodRepository = foodRepository;
        this.userProfileService = userProfileService;
        this.userFoodPriceService = userFoodPriceService;
        this.billingService = billingService;
    }

    @Transactional
    public WeeklyPlanDetailResponse createPlan(Jwt jwt, CreateWeeklyPlanRequest request) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);

        List<Long> itemFoodIds = request.items().stream()
                .map(CreatePlanItemRequest::foodId)
                .toList();
        Map<Long, FoodItem> activeFoodsById = foodRepository.requireDistinctActiveByIds(
                itemFoodIds,
                "Alimento duplicado no plano semanal: ");

        Map<Long, FoodItem> pantryFoodsById = Map.of();
        if (request.pantryItems() != null && !request.pantryItems().isEmpty()) {
            List<Long> pantryFoodIds = request.pantryItems().stream()
                    .map(PantryItemRequest::foodId)
                    .toList();
            pantryFoodsById = foodRepository.requireDistinctActiveByIds(
                    pantryFoodIds,
                    "Alimento duplicado na despensa do plano: ");
        }

        boolean needsSavedPrices = request.items().stream().anyMatch(item -> item.unitPriceBrl() == null);
        Map<Long, BigDecimal> savedPrices = needsSavedPrices
                ? userFoodPriceService.loadSavedPriceMap(jwt)
                : Map.of();

        if (billingService != null) {
            billingService.consumeQuota(user.getId(), BillingResource.SAVED_PLAN);
        }

        WeeklyPlan plan = new WeeklyPlan(
                user,
                request.title(),
                request.goal(),
                request.weeklyBudgetBrl(),
                request.targetDailyProteinGrams(),
                request.excludedTags());
        WeeklyPlan savedPlan = weeklyPlanRepository.saveAndFlush(plan);

        List<WeeklyPlanItem> planItems = new ArrayList<>(request.items().size());
        for (CreatePlanItemRequest itemReq : request.items()) {
            FoodItem food = activeFoodsById.get(itemReq.foodId());
            BigDecimal resolvedPrice = itemReq.unitPriceBrl() != null
                    ? itemReq.unitPriceBrl()
                    : savedPrices.getOrDefault(food.getId(), food.getDefaultPriceBrl());
            planItems.add(new WeeklyPlanItem(savedPlan, food, itemReq.quantity(), resolvedPrice));
        }
        List<WeeklyPlanItem> savedItems = weeklyPlanItemRepository.saveAllAndFlush(planItems);

        List<WeeklyPlanPantryItem> savedPantry = List.of();
        if (request.pantryItems() != null && !request.pantryItems().isEmpty()) {
            List<WeeklyPlanPantryItem> pantryItems = new ArrayList<>(request.pantryItems().size());
            for (PantryItemRequest pantryReq : request.pantryItems()) {
                FoodItem food = pantryFoodsById.get(pantryReq.foodId());
                pantryItems.add(new WeeklyPlanPantryItem(savedPlan, food, pantryReq.availableGrams()));
            }
            savedPantry = weeklyPlanPantryItemRepository.saveAllAndFlush(pantryItems);
        }

        return buildDetailResponse(savedPlan, savedItems, savedPantry);
    }

    @Transactional(readOnly = true)
    public List<WeeklyPlanSummaryResponse> listHistory(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        List<WeeklyPlan> plans = weeklyPlanRepository.findByUserIdOrderByRecent(user.getId());
        if (plans.isEmpty()) {
            return List.of();
        }

        List<Long> planIds = plans.stream().map(WeeklyPlan::getId).toList();
        Map<Long, List<WeeklyPlanItem>> itemsByPlanId = weeklyPlanItemRepository.findAllWithFoodByPlanIdIn(planIds)
                .stream()
                .collect(Collectors.groupingBy(item -> item.getPlan().getId()));

        List<WeeklyPlanSummaryResponse> summaries = new ArrayList<>(plans.size());
        for (WeeklyPlan plan : plans) {
            List<WeeklyPlanItem> items = itemsByPlanId.getOrDefault(plan.getId(), List.of());
            PlanFinancialTotals totals = computeFinancialTotals(plan, items);
            summaries.add(new WeeklyPlanSummaryResponse(
                    plan.getId(),
                    plan.getTitle(),
                    plan.getStatus(),
                    plan.getGoal(),
                    plan.getWeeklyBudgetBrl(),
                    totals.estimatedTotalBrl(),
                    totals.checkedItemsTotalBrl(),
                    totals.remainingBudgetBrl(),
                    totals.overBudget(),
                    items.size(),
                    totals.checkedItemsCount(),
                    plan.getCreatedAt(),
                    plan.getUpdatedAt()));
        }
        return summaries;
    }

    @Transactional(readOnly = true)
    public WeeklyPlanDetailResponse getPlanDetail(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));
        List<WeeklyPlanItem> items = weeklyPlanItemRepository.findAllWithFoodByPlanId(plan.getId());
        return loadPantryAndBuildDetail(plan, items);
    }

    @Transactional
    public WeeklyPlanDetailResponse updateMarketItem(
            Jwt jwt,
            Long planId,
            Long itemId,
            UpdatePlanItemMarketRequest request
    ) {
        if (request.checked() == null && request.unitPriceBrl() == null && request.quantity() == null) {
            throw new BusinessRuleException("Informe ao menos um campo para atualizar o item no Modo Mercado.");
        }

        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserIdForUpdate(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        if (plan.getStatus() == WeeklyPlanStatus.COMPLETED) {
            throw new BusinessRuleException(
                    "Plano semanal concluido nao pode ser editado no Modo Mercado. Reabra o plano para alterar itens.");
        }

        List<WeeklyPlanItem> items = weeklyPlanItemRepository.findAllWithFoodByPlanId(plan.getId());
        WeeklyPlanItem targetItem = items.stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Item do plano semanal nao encontrado: " + itemId));

        targetItem.applyMarketUpdate(request.checked(), request.unitPriceBrl(), request.quantity());
        plan.touchUpdatedAt();

        if (request.unitPriceBrl() != null
                && !Boolean.FALSE.equals(request.saveAsCustomPrice())
                && targetItem.getFood().isActive()) {
            userFoodPriceService.upsertPrices(
                    jwt,
                    new UpsertUserFoodPricesRequest(List.of(
                            new UserFoodPriceItemRequest(targetItem.getFood().getId(), request.unitPriceBrl()))));
        }

        return loadPantryAndBuildDetail(plan, items);
    }

    @Transactional
    public WeeklyPlanDetailResponse updateStatus(Jwt jwt, Long planId, UpdateWeeklyPlanStatusRequest request) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserIdForUpdate(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        plan.changeStatus(request.status());
        plan.touchUpdatedAt();

        List<WeeklyPlanItem> items = weeklyPlanItemRepository.findAllWithFoodByPlanId(plan.getId());
        return loadPantryAndBuildDetail(plan, items);
    }

    @Transactional
    public WeeklyPlanDetailResponse duplicatePlan(Jwt jwt, Long planId, DuplicateWeeklyPlanRequest request) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        WeeklyPlan source = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        List<WeeklyPlanItem> sourceItems = weeklyPlanItemRepository.findAllWithFoodByPlanId(source.getId());
        List<WeeklyPlanPantryItem> sourcePantry = weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(source.getId());

        if (billingService != null) {
            billingService.consumeQuota(user.getId(), BillingResource.SAVED_PLAN);
        }

        String copyTitle = (request != null && request.title() != null && !request.title().isBlank())
                ? request.title()
                : source.getTitle();

        WeeklyPlan copy = new WeeklyPlan(
                user,
                copyTitle,
                source.getGoal(),
                source.getWeeklyBudgetBrl(),
                source.getTargetDailyProteinGrams(),
                source.getExcludedTags());
        WeeklyPlan savedCopy = weeklyPlanRepository.saveAndFlush(copy);

        List<WeeklyPlanItem> copiedItems = sourceItems.stream()
                .map(item -> new WeeklyPlanItem(savedCopy, item.getFood(), item.getQuantity(), item.getUnitPriceBrl()))
                .toList();
        List<WeeklyPlanItem> savedCopiedItems = copiedItems.isEmpty()
                ? List.of()
                : weeklyPlanItemRepository.saveAllAndFlush(copiedItems);

        List<WeeklyPlanPantryItem> copiedPantry = sourcePantry.stream()
                .map(pi -> new WeeklyPlanPantryItem(savedCopy, pi.getFood(), pi.getAvailableGrams()))
                .toList();
        List<WeeklyPlanPantryItem> savedCopiedPantry = copiedPantry.isEmpty()
                ? List.of()
                : weeklyPlanPantryItemRepository.saveAllAndFlush(copiedPantry);

        return buildDetailResponse(savedCopy, savedCopiedItems, savedCopiedPantry);
    }

    @Transactional
    public void deletePlan(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        int deleted = weeklyPlanRepository.deleteByIdAndUserId(planId, user.getId());
        if (deleted == 0) {
            throw new ResourceNotFoundException("Plano semanal nao encontrado: " + planId);
        }
    }

    private WeeklyPlanDetailResponse loadPantryAndBuildDetail(WeeklyPlan plan, List<WeeklyPlanItem> items) {
        List<WeeklyPlanPantryItem> pantryItems = weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(plan.getId());
        return buildDetailResponse(plan, items, pantryItems);
    }

    private WeeklyPlanDetailResponse buildDetailResponse(
            WeeklyPlan plan,
            List<WeeklyPlanItem> items,
            List<WeeklyPlanPantryItem> pantryItems
    ) {
        PlanFinancialTotals totals = computeFinancialTotals(plan, items);
        PlanNutritionSnapshot snapshot = aggregatePlanItems(items, pantryItems);

        List<String> notes = buildNotes(plan, totals, snapshot.dailyProtein());

        return new WeeklyPlanDetailResponse(
                plan.getId(),
                plan.getTitle(),
                plan.getStatus(),
                plan.getGoal(),
                plan.getWeeklyBudgetBrl(),
                totals.estimatedTotalBrl(),
                totals.checkedItemsTotalBrl(),
                totals.remainingBudgetBrl(),
                totals.overBudget(),
                items.size(),
                totals.checkedItemsCount(),
                plan.getTargetDailyProteinGrams(),
                snapshot.dailyProtein(),
                snapshot.dailyCalories(),
                plan.getExcludedTags(),
                snapshot.items(),
                snapshot.pantryItemsUsed(),
                notes,
                plan.getCreatedAt(),
                plan.getUpdatedAt());
    }

    static PlanNutritionSnapshot aggregatePlanItems(
            List<WeeklyPlanItem> items,
            List<WeeklyPlanPantryItem> pantryItems
    ) {
        BigDecimal totalBrl = BigDecimal.ZERO;
        BigDecimal weeklyProtein = BigDecimal.ZERO;
        BigDecimal weeklyCalories = BigDecimal.ZERO;

        List<WeeklyPlanItemResponse> itemResponses = new ArrayList<>(items.size());
        for (WeeklyPlanItem item : items) {
            FoodItem food = item.getFood();
            BigDecimal itemProtein = food.proteinInUnit().multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal itemKcal = food.kcalInUnit().multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal itemTotalBrl = item.totalPriceBrl();
            totalBrl = totalBrl.add(itemTotalBrl);
            weeklyProtein = weeklyProtein.add(itemProtein);
            weeklyCalories = weeklyCalories.add(itemKcal);

            itemResponses.add(new WeeklyPlanItemResponse(
                    item.getId(),
                    food.getId(),
                    food.getName(),
                    food.getCategory(),
                    food.getMarketSection().displayName(),
                    item.getQuantity(),
                    food.getUnitLabel(),
                    item.getUnitPriceBrl(),
                    itemTotalBrl,
                    itemProtein.setScale(1, RoundingMode.HALF_UP),
                    itemKcal.setScale(0, RoundingMode.HALF_UP),
                    item.isChecked()));
        }
        itemResponses.sort(Comparator.comparing(WeeklyPlanItemResponse::marketSection)
                .thenComparing(WeeklyPlanItemResponse::name));

        List<PantryItemUsedResponse> pantryResponses = new ArrayList<>(pantryItems.size());
        for (WeeklyPlanPantryItem pi : pantryItems) {
            FoodItem food = pi.getFood();
            BigDecimal itemProtein = food.proteinForGrams(pi.getAvailableGrams());
            BigDecimal itemKcal = food.kcalForGrams(pi.getAvailableGrams());
            weeklyProtein = weeklyProtein.add(itemProtein);
            weeklyCalories = weeklyCalories.add(itemKcal);

            pantryResponses.add(new PantryItemUsedResponse(
                    food.getId(),
                    food.getName(),
                    food.getCategory(),
                    pi.getAvailableGrams(),
                    itemProtein.setScale(1, RoundingMode.HALF_UP),
                    itemKcal.setScale(0, RoundingMode.HALF_UP)));
        }
        pantryResponses.sort(Comparator.comparing(PantryItemUsedResponse::name));

        BigDecimal dailyProtein = weeklyProtein.divide(DAYS_IN_WEEK, 1, RoundingMode.HALF_UP);
        BigDecimal dailyCalories = weeklyCalories.divide(DAYS_IN_WEEK, 0, RoundingMode.HALF_UP);

        return new PlanNutritionSnapshot(
                totalBrl.setScale(2, RoundingMode.HALF_UP),
                dailyProtein,
                dailyCalories,
                List.copyOf(itemResponses),
                List.copyOf(pantryResponses));
    }

    record PlanNutritionSnapshot(
            BigDecimal estimatedTotalBrl,
            BigDecimal dailyProtein,
            BigDecimal dailyCalories,
            List<WeeklyPlanItemResponse> items,
            List<PantryItemUsedResponse> pantryItemsUsed
    ) {
    }

    private PlanFinancialTotals computeFinancialTotals(WeeklyPlan plan, List<WeeklyPlanItem> items) {
        BigDecimal estimatedTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal checkedTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int checkedCount = 0;

        for (WeeklyPlanItem item : items) {
            BigDecimal itemTotal = item.totalPriceBrl();
            estimatedTotal = estimatedTotal.add(itemTotal);
            if (item.isChecked()) {
                checkedTotal = checkedTotal.add(itemTotal);
                checkedCount++;
            }
        }

        BigDecimal remaining = plan.getWeeklyBudgetBrl().subtract(estimatedTotal).setScale(2, RoundingMode.HALF_UP);
        boolean overBudget = estimatedTotal.compareTo(plan.getWeeklyBudgetBrl()) > 0;
        return new PlanFinancialTotals(estimatedTotal, checkedTotal, remaining, overBudget, checkedCount);
    }

    private List<String> buildNotes(WeeklyPlan plan, PlanFinancialTotals totals, BigDecimal dailyProtein) {
        List<String> notes = new ArrayList<>();
        notes.add("Planejamento economico e educativo baseado em valores nutricionais de referencia (nao substitui acompanhamento de nutricionista).");
        if (totals.overBudget()) {
            notes.add("O total estimado (R$ " + totals.estimatedTotalBrl()
                    + ") ultrapassou o orcamento planejado de R$ " + plan.getWeeklyBudgetBrl() + ".");
        }
        if (dailyProtein.compareTo(BigDecimal.valueOf(plan.getTargetDailyProteinGrams())) < 0) {
            notes.add("Com o orcamento de R$ " + plan.getWeeklyBudgetBrl()
                    + ", a estimativa diaria chegou a " + dailyProtein + "g de proteina (abaixo da meta de "
                    + plan.getTargetDailyProteinGrams() + "g/dia).");
        }
        return notes;
    }

    private record PlanFinancialTotals(
            BigDecimal estimatedTotalBrl,
            BigDecimal checkedItemsTotalBrl,
            BigDecimal remainingBudgetBrl,
            boolean overBudget,
            int checkedItemsCount
    ) {
    }
}
