package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.UserFoodPriceService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Motor deterministico que monta a cesta semanal otimizada em custo por nutriente dentro do orcamento em R$.
 */
@Service
public class ShoppingBasketOptimizerService {

    private static final BigDecimal DAYS_IN_WEEK = BigDecimal.valueOf(7);
    private static final BigDecimal MIN_CUSTOM_PRICE_BRL = new BigDecimal("0.01");
    private static final BigDecimal MAX_CUSTOM_PRICE_BRL = new BigDecimal("5000.00");
    private static final int MIN_PANTRY_GRAMS = 1;
    private static final int MAX_PANTRY_GRAMS = 50000;
    private static final int SMALL_PACKAGE_GRAMS = 500;
    private static final int STANDARD_MAX_UNITS = 3;
    private static final int SMALL_PACKAGE_MAX_UNITS = 4;
    private static final int NARROW_POOL_MIN_FOODS = 15;
    private static final int NARROW_POOL_MIN_CATEGORIES = 4;
    private static final int NARROW_POOL_MIN_PROTEIN_SOURCES = 3;

    private final FoodRepository foodRepository;
    private final UserFoodPriceService userFoodPriceService;
    private final UserPantryService userPantryService;

    public ShoppingBasketOptimizerService(FoodRepository foodRepository) {
        this(foodRepository, null, null);
    }

    @Autowired
    public ShoppingBasketOptimizerService(
            FoodRepository foodRepository,
            UserFoodPriceService userFoodPriceService,
            UserPantryService userPantryService) {
        this.foodRepository = foodRepository;
        this.userFoodPriceService = userFoodPriceService;
        this.userPantryService = userPantryService;
    }

    @Transactional(readOnly = true)
    public PlanSimulationResponse simulate(PlanSimulationRequest request) {
        return simulate(request, Map.of(), Map.of());
    }

    @Transactional(readOnly = true)
    public PlanSimulationResponse simulateForPrincipal(PlanSimulationRequest request, Jwt jwt) {
        PrincipalPlannerContext context = resolvePrincipalContext(jwt, request.pantryItems());
        return simulate(request, context.savedPricesBrl(), context.savedPantryGrams());
    }

    PrincipalPlannerContext resolvePrincipalContext(Jwt jwt, List<PantryItemRequest> requestPantryItems) {
        if (jwt == null) {
            return PrincipalPlannerContext.empty();
        }
        Map<Long, BigDecimal> savedPrices = userFoodPriceService != null
                ? userFoodPriceService.loadSavedPriceMap(jwt)
                : Map.of();
        Map<Long, Integer> savedPantry = (requestPantryItems == null && userPantryService != null)
                ? userPantryService.loadSavedPantryMap(jwt)
                : Map.of();
        return new PrincipalPlannerContext(savedPrices, savedPantry);
    }

    @Transactional(readOnly = true)
    public PlanSimulationResponse simulate(
            PlanSimulationRequest request,
            Map<Long, BigDecimal> savedUserPricesBrl,
            Map<Long, Integer> savedUserPantryGrams) {
        List<FoodItem> allActiveFoods = foodRepository.findByActiveTrueOrderByNameAsc();
        Map<Long, FoodItem> activeFoodsById = allActiveFoods.stream()
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        HouseholdResolution household = resolveHousehold(request);
        Set<String> normalizedExclusions = household.combinedExcludedTags();
        PantryResolution pantry = resolveEffectivePantry(
                request.pantryItems(),
                savedUserPantryGrams,
                activeFoodsById,
                normalizedExclusions);

        List<FoodItem> eligibleFoods = FoodItem.excludeRestricted(allActiveFoods, List.copyOf(normalizedExclusions));
        Map<Long, BigDecimal> customPrices = resolveEffectivePrices(
                savedUserPricesBrl,
                request.customPricesBrl());

        if (eligibleFoods.isEmpty()) {
            throw new BusinessRuleException("Nenhum alimento ativo atende aos filtros informados.");
        }

        Set<Long> promotionalFoodIds = normalizePromotionalIds(request.promotionalFoodIds(), activeFoodsById);

        int targetDailyProtein = household.targetDailyProteinGrams();

        Map<FoodCategory, List<FoodItem>> byCategory = groupAndRankByCategory(eligibleFoods, customPrices, promotionalFoodIds);
        List<FoodItem> baseCandidates = pickBalancedCandidates(byCategory);

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        BigDecimal totalSpent = addInitialEssentials(
                baseCandidates,
                quantities,
                pantry.effectiveGramsByFoodId(),
                customPrices,
                request.weeklyBudgetBrl());

        if (quantities.isEmpty() && pantry.effectiveGramsByFoodId().isEmpty()) {
            throw new BusinessRuleException(
                    "Orcamento insuficiente para incluir ao menos um alimento essencial com os precos atuais.");
        }

        totalSpent = reinforceBasketForGoal(
                eligibleFoods,
                activeFoodsById,
                quantities,
                pantry,
                customPrices,
                totalSpent,
                request.weeklyBudgetBrl(),
                targetDailyProtein,
                request.goal(),
                household.householdSize());

        return buildBasketResponse(
                request.goal(),
                request.weeklyBudgetBrl(),
                targetDailyProtein,
                !normalizedExclusions.isEmpty(),
                quantities,
                pantry,
                customPrices,
                totalSpent,
                eligibleFoods,
                activeFoodsById,
                household.householdSize());
    }

    private HouseholdResolution resolveHousehold(PlanSimulationRequest request) {
        List<HouseholdMemberProfileRequest> profiles = request.householdProfiles();
        boolean hasProfiles = profiles != null && !profiles.isEmpty();

        if (request.householdSize() != null && hasProfiles && request.householdSize() != profiles.size()) {
            throw new BusinessRuleException(
                    "householdSize (" + request.householdSize() + ") deve corresponder a quantidade de perfis em householdProfiles ("
                            + profiles.size() + ").");
        }

        int householdSize = hasProfiles
                ? profiles.size()
                : (request.householdSize() != null ? request.householdSize() : 1);

        Set<String> combinedTags = new HashSet<>(FoodItem.normalizeTags(request.excludedTags()));
        int totalDailyProtein;
        if (hasProfiles) {
            int sum = 0;
            for (HouseholdMemberProfileRequest profile : profiles) {
                GoalType memberGoal = profile.goal() != null ? profile.goal() : request.goal();
                sum += resolveTargetDailyProtein(profile.dailyProteinTargetGrams(), memberGoal);
                combinedTags.addAll(FoodItem.normalizeTags(profile.excludedTags()));
            }
            totalDailyProtein = sum;
        } else {
            totalDailyProtein = resolveTargetDailyProtein(request.dailyProteinTargetGrams(), request.goal()) * householdSize;
        }

        return new HouseholdResolution(householdSize, totalDailyProtein, Set.copyOf(combinedTags));
    }

    private record HouseholdResolution(
            int householdSize,
            int targetDailyProteinGrams,
            Set<String> combinedExcludedTags
    ) {
    }

    int resolveTargetDailyProtein(Integer requestedTarget, GoalType goal) {
        return requestedTarget != null ? requestedTarget : goal.defaultDailyProteinGrams();
    }

    Map<Long, BigDecimal> resolveEffectivePrices(
            Map<Long, BigDecimal> savedUserPricesBrl,
            Map<Long, BigDecimal> requestCustomPricesBrl) {
        return mergeEffectiveCustomPrices(
                validateCustomPrices(savedUserPricesBrl),
                validateCustomPrices(requestCustomPricesBrl));
    }

    PantryResolution resolveEffectivePantry(
            List<PantryItemRequest> requestPantryItems,
            Map<Long, Integer> savedUserPantryGrams,
            Map<Long, FoodItem> activeFoodsById,
            Set<String> normalizedExclusions) {
        Map<Long, Integer> candidateGrams = new LinkedHashMap<>();

        if (requestPantryItems != null) {
            Set<Long> seenFoodIds = new HashSet<>();
            for (PantryItemRequest item : requestPantryItems) {
                if (item == null || item.foodId() == null || item.availableGrams() == null
                        || item.availableGrams() < MIN_PANTRY_GRAMS
                        || item.availableGrams() > MAX_PANTRY_GRAMS) {
                    throw new BusinessRuleException("Item da despensa invalido na simulacao.");
                }
                if (!seenFoodIds.add(item.foodId())) {
                    throw new BusinessRuleException("Alimento duplicado na despensa da simulacao: " + item.foodId());
                }
                if (!activeFoodsById.containsKey(item.foodId())) {
                    throw new ResourceNotFoundException(
                            "Alimento compravel nao encontrado ou inativo na despensa: " + item.foodId());
                }
                candidateGrams.put(item.foodId(), item.availableGrams());
            }
        } else if (savedUserPantryGrams != null && !savedUserPantryGrams.isEmpty()) {
            savedUserPantryGrams.forEach((foodId, grams) -> {
                if (foodId != null && grams != null && grams >= MIN_PANTRY_GRAMS && activeFoodsById.containsKey(foodId)) {
                    candidateGrams.put(foodId, grams);
                }
            });
        }

        if (candidateGrams.isEmpty()) {
            return PantryResolution.empty();
        }

        Map<Long, Integer> effectiveGrams = new LinkedHashMap<>();
        List<PantryItemUsedResponse> usedResponses = new ArrayList<>();
        BigDecimal weeklyProtein = BigDecimal.ZERO;
        BigDecimal weeklyCalories = BigDecimal.ZERO;
        int ignoredRestrictedCount = 0;

        for (Map.Entry<Long, Integer> entry : candidateGrams.entrySet()) {
            FoodItem food = activeFoodsById.get(entry.getKey());
            int grams = entry.getValue();
            if (food.matchesAnyExclusion(normalizedExclusions)) {
                ignoredRestrictedCount++;
                continue;
            }
            effectiveGrams.put(food.getId(), grams);
            BigDecimal itemProtein = food.proteinForGrams(grams);
            BigDecimal itemCalories = food.kcalForGrams(grams);
            weeklyProtein = weeklyProtein.add(itemProtein);
            weeklyCalories = weeklyCalories.add(itemCalories);
            usedResponses.add(new PantryItemUsedResponse(
                    food.getId(),
                    food.getName(),
                    food.getCategory(),
                    grams,
                    itemProtein.setScale(1, RoundingMode.HALF_UP),
                    itemCalories.setScale(0, RoundingMode.HALF_UP)));
        }

        usedResponses.sort(Comparator.comparing(PantryItemUsedResponse::name));

        return new PantryResolution(
                Map.copyOf(effectiveGrams),
                List.copyOf(usedResponses),
                weeklyProtein,
                weeklyCalories,
                ignoredRestrictedCount);
    }

    private Map<Long, BigDecimal> mergeEffectiveCustomPrices(
            Map<Long, BigDecimal> savedUserPrices,
            Map<Long, BigDecimal> requestCustomPrices) {
        if (savedUserPrices.isEmpty()) {
            return requestCustomPrices;
        }
        if (requestCustomPrices.isEmpty()) {
            return savedUserPrices;
        }
        Map<Long, BigDecimal> merged = new LinkedHashMap<>(savedUserPrices);
        merged.putAll(requestCustomPrices);
        return Map.copyOf(merged);
    }

    private Map<Long, BigDecimal> validateCustomPrices(Map<Long, BigDecimal> customPrices) {
        if (customPrices == null || customPrices.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> normalized = new LinkedHashMap<>(customPrices.size());
        customPrices.forEach((foodId, price) -> {
            if (foodId == null
                    || price == null
                    || price.compareTo(MIN_CUSTOM_PRICE_BRL) < 0
                    || price.compareTo(MAX_CUSTOM_PRICE_BRL) > 0
                    || price.stripTrailingZeros().scale() > 2) {
                throw new BusinessRuleException(
                        "Preco customizado deve ser maior que zero (entre R$ 0,01 e R$ 5000,00 com ate 2 casas decimais) para o alimento "
                                + foodId);
            }
            normalized.put(foodId, price.setScale(2, RoundingMode.HALF_UP));
        });
        return Map.copyOf(normalized);
    }

    BigDecimal effectivePrice(FoodItem item, Map<Long, BigDecimal> customPrices) {
        if (item.getId() != null && customPrices.containsKey(item.getId())) {
            return customPrices.get(item.getId());
        }
        return item.getDefaultPriceBrl();
    }

    BigDecimal effectiveProteinPerReal(FoodItem item, Map<Long, BigDecimal> customPrices) {
        BigDecimal price = effectivePrice(item, customPrices);
        return item.proteinInUnit().divide(price, 2, RoundingMode.HALF_UP);
    }

    BigDecimal effectiveKcalPerReal(FoodItem item, Map<Long, BigDecimal> customPrices) {
        BigDecimal price = effectivePrice(item, customPrices);
        return item.kcalInUnit().divide(price, 2, RoundingMode.HALF_UP);
    }

    private Set<Long> normalizePromotionalIds(List<Long> promotionalFoodIds, Map<Long, FoodItem> activeFoodsById) {
        if (promotionalFoodIds == null || promotionalFoodIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> valid = new HashSet<>();
        for (Long foodId : promotionalFoodIds) {
            if (foodId != null && activeFoodsById.containsKey(foodId)) {
                valid.add(foodId);
            }
        }
        return Set.copyOf(valid);
    }

    private Map<FoodCategory, List<FoodItem>> groupAndRankByCategory(
            List<FoodItem> eligibleFoods,
            Map<Long, BigDecimal> customPrices,
            Set<Long> promotionalFoodIds) {
        Map<FoodCategory, List<FoodItem>> grouped = new EnumMap<>(FoodCategory.class);
        for (FoodCategory category : FoodCategory.values()) {
            grouped.put(category, new ArrayList<>());
        }
        eligibleFoods.forEach(food -> grouped.get(food.getCategory()).add(food));

        Comparator<FoodItem> promoFirst = Comparator
                .comparing((FoodItem f) -> promotionalFoodIds.contains(f.getId()))
                .reversed();

        Comparator<FoodItem> proteinRank = promoFirst
                .thenComparing(Comparator.comparing((FoodItem f) -> effectiveProteinPerReal(f, customPrices)).reversed())
                .thenComparing(FoodItem::getName);

        Comparator<FoodItem> energyRank = promoFirst
                .thenComparing(Comparator.comparing((FoodItem f) -> effectiveKcalPerReal(f, customPrices)).reversed())
                .thenComparing(FoodItem::getName);

        Comparator<FoodItem> priceRank = promoFirst
                .thenComparing(f -> effectivePrice(f, customPrices))
                .thenComparing(FoodItem::getName);

        grouped.get(FoodCategory.PROTEINA).sort(proteinRank);
        grouped.get(FoodCategory.LEGUMINOSA).sort(proteinRank);
        grouped.get(FoodCategory.GORDURA_BOA).sort(proteinRank);
        grouped.get(FoodCategory.CARBOIDRATO).sort(energyRank);
        grouped.get(FoodCategory.VEGETAL).sort(priceRank);
        grouped.get(FoodCategory.FRUTA).sort(priceRank);

        return grouped;
    }

    private List<FoodItem> pickBalancedCandidates(Map<FoodCategory, List<FoodItem>> byCategory) {
        List<FoodItem> ordered = new ArrayList<>();
        // Intercala categorias essenciais para evitar gastar todo o orcamento em um unico grupo alimentar.
        addIfPresent(ordered, byCategory.get(FoodCategory.PROTEINA), 0);
        addIfPresent(ordered, byCategory.get(FoodCategory.CARBOIDRATO), 0);
        addIfPresent(ordered, byCategory.get(FoodCategory.LEGUMINOSA), 0);
        addIfPresent(ordered, byCategory.get(FoodCategory.VEGETAL), 0);
        addIfPresent(ordered, byCategory.get(FoodCategory.FRUTA), 0);
        addIfPresent(ordered, byCategory.get(FoodCategory.PROTEINA), 1);
        addIfPresent(ordered, byCategory.get(FoodCategory.CARBOIDRATO), 1);
        addIfPresent(ordered, byCategory.get(FoodCategory.VEGETAL), 1);
        addIfPresent(ordered, byCategory.get(FoodCategory.GORDURA_BOA), 0);
        return ordered;
    }

    private void addIfPresent(List<FoodItem> target, List<FoodItem> source, int index) {
        if (index < source.size()) {
            target.add(source.get(index));
        }
    }

    private BigDecimal addInitialEssentials(
            List<FoodItem> baseCandidates,
            Map<Long, Integer> quantities,
            Map<Long, Integer> effectivePantryGrams,
            Map<Long, BigDecimal> customPrices,
            BigDecimal weeklyBudget) {
        BigDecimal totalSpent = BigDecimal.ZERO;
        for (FoodItem item : baseCandidates) {
            int pantryGrams = effectivePantryGrams.getOrDefault(item.getId(), 0);
            if (pantryGrams >= item.getUnitGrams()) {
                continue;
            }
            BigDecimal price = effectivePrice(item, customPrices);
            if (canPurchaseAdditionalUnit(item, 0, effectivePantryGrams)
                    && totalSpent.add(price).compareTo(weeklyBudget) <= 0) {
                quantities.put(item.getId(), 1);
                totalSpent = totalSpent.add(price);
            }
        }
        return totalSpent;
    }

    private BigDecimal reinforceBasketForGoal(
            List<FoodItem> eligibleFoods,
            Map<Long, FoodItem> byId,
            Map<Long, Integer> quantities,
            PantryResolution pantry,
            Map<Long, BigDecimal> customPrices,
            BigDecimal initialSpent,
            BigDecimal weeklyBudget,
            int targetDailyProtein,
            GoalType goal,
            int householdSize) {
        BigDecimal totalSpent = initialSpent;

        List<FoodItem> proteinReinforcement = eligibleFoods.stream()
                .filter(f -> f.getCategory() == FoodCategory.PROTEINA || f.getCategory() == FoodCategory.LEGUMINOSA)
                .sorted(Comparator.comparing((FoodItem f) -> effectiveProteinPerReal(f, customPrices)).reversed())
                .toList();

        List<FoodItem> generalReinforcement = eligibleFoods.stream()
                .filter(f -> f.getCategory() == FoodCategory.CARBOIDRATO
                        || f.getCategory() == FoodCategory.FRUTA
                        || f.getCategory() == FoodCategory.VEGETAL)
                .sorted(Comparator.comparing((FoodItem f) -> effectiveKcalPerReal(f, customPrices)).reversed())
                .toList();

        while (shouldKeepReinforcing(quantities, byId, pantry, targetDailyProtein, goal, householdSize)) {
            BigDecimal dailyProtein = calculateDailyProtein(quantities, byId, pantry.weeklyProteinGrams());
            List<FoodItem> priorityPool = (dailyProtein.compareTo(BigDecimal.valueOf(targetDailyProtein)) < 0
                    || goal == GoalType.HIPERTROFIA)
                    ? proteinReinforcement
                    : generalReinforcement;

            FoodItem chosen = findFirstAffordableReinforcement(
                    priorityPool,
                    quantities,
                    pantry.effectiveGramsByFoodId(),
                    customPrices,
                    totalSpent,
                    weeklyBudget,
                    householdSize);
            if (chosen == null && priorityPool != generalReinforcement) {
                chosen = findFirstAffordableReinforcement(
                        generalReinforcement,
                        quantities,
                        pantry.effectiveGramsByFoodId(),
                        customPrices,
                        totalSpent,
                        weeklyBudget,
                        householdSize);
            }

            if (chosen == null) {
                break;
            }
            quantities.merge(chosen.getId(), 1, Integer::sum);
            totalSpent = totalSpent.add(effectivePrice(chosen, customPrices));
        }

        return totalSpent;
    }

    private boolean shouldKeepReinforcing(
            Map<Long, Integer> quantities,
            Map<Long, FoodItem> byId,
            PantryResolution pantry,
            int targetDailyProtein,
            GoalType goal,
            int householdSize) {
        BigDecimal dailyProtein = calculateDailyProtein(quantities, byId, pantry.weeklyProteinGrams());
        if (dailyProtein.compareTo(BigDecimal.valueOf(targetDailyProtein)) < 0) {
            return true;
        }
        return goal != GoalType.EMAGRECIMENTO
                && calculateDailyCalories(quantities, byId, pantry.weeklyCalories())
                        .compareTo(BigDecimal.valueOf(2200L * householdSize)) < 0;
    }

    private FoodItem findFirstAffordableReinforcement(
            List<FoodItem> pool,
            Map<Long, Integer> quantities,
            Map<Long, Integer> effectivePantryGrams,
            Map<Long, BigDecimal> customPrices,
            BigDecimal totalSpent,
            BigDecimal weeklyBudget,
            int householdSize) {
        for (FoodItem candidate : pool) {
            int currentQty = quantities.getOrDefault(candidate.getId(), 0);
            BigDecimal price = effectivePrice(candidate, customPrices);
            if (canPurchaseAdditionalUnit(candidate, currentQty, effectivePantryGrams, householdSize)
                    && totalSpent.add(price).compareTo(weeklyBudget) <= 0) {
                return candidate;
            }
        }
        return null;
    }

    int maxAdditionalPurchasableUnits(
            FoodItem candidate,
            int currentPurchasedQty,
            Map<Long, Integer> effectivePantryGrams) {
        return maxAdditionalPurchasableUnits(candidate, currentPurchasedQty, effectivePantryGrams, 1);
    }

    int maxAdditionalPurchasableUnits(
            FoodItem candidate,
            int currentPurchasedQty,
            Map<Long, Integer> effectivePantryGrams,
            int householdSize) {
        int capUnits = (candidate.getUnitGrams() <= SMALL_PACKAGE_GRAMS
                ? SMALL_PACKAGE_MAX_UNITS
                : STANDARD_MAX_UNITS) * Math.max(1, householdSize);
        int maxWeeklyGrams = capUnits * candidate.getUnitGrams();
        int currentTotalGrams = effectivePantryGrams.getOrDefault(candidate.getId(), 0)
                + (currentPurchasedQty * candidate.getUnitGrams());
        int remainingGrams = maxWeeklyGrams - currentTotalGrams;
        return remainingGrams <= 0 ? 0 : remainingGrams / candidate.getUnitGrams();
    }

    private boolean canPurchaseAdditionalUnit(
            FoodItem candidate,
            int currentPurchasedQty,
            Map<Long, Integer> effectivePantryGrams) {
        return canPurchaseAdditionalUnit(candidate, currentPurchasedQty, effectivePantryGrams, 1);
    }

    private boolean canPurchaseAdditionalUnit(
            FoodItem candidate,
            int currentPurchasedQty,
            Map<Long, Integer> effectivePantryGrams,
            int householdSize) {
        return maxAdditionalPurchasableUnits(candidate, currentPurchasedQty, effectivePantryGrams, householdSize) >= 1;
    }

    private BigDecimal calculateDailyProtein(
            Map<Long, Integer> quantities,
            Map<Long, FoodItem> byId,
            BigDecimal pantryWeeklyProtein) {
        BigDecimal purchasedWeeklyProtein = quantities.entrySet().stream()
                .map(entry -> byId.get(entry.getKey()).proteinInUnit()
                        .multiply(BigDecimal.valueOf(entry.getValue())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return purchasedWeeklyProtein.add(pantryWeeklyProtein)
                .divide(DAYS_IN_WEEK, 1, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateDailyCalories(
            Map<Long, Integer> quantities,
            Map<Long, FoodItem> byId,
            BigDecimal pantryWeeklyCalories) {
        BigDecimal purchasedWeeklyKcal = quantities.entrySet().stream()
                .map(entry -> byId.get(entry.getKey()).kcalInUnit()
                        .multiply(BigDecimal.valueOf(entry.getValue())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return purchasedWeeklyKcal.add(pantryWeeklyCalories)
                .divide(DAYS_IN_WEEK, 0, RoundingMode.HALF_UP);
    }

    PlanSimulationResponse buildBasketResponse(
            GoalType goal,
            BigDecimal weeklyBudgetBrl,
            int targetDailyProtein,
            boolean hasRestrictions,
            Map<Long, Integer> quantities,
            PantryResolution pantry,
            Map<Long, BigDecimal> customPrices,
            BigDecimal totalSpent,
            List<FoodItem> eligibleFoods,
            Map<Long, FoodItem> byId) {
        return buildBasketResponse(
                goal,
                weeklyBudgetBrl,
                targetDailyProtein,
                hasRestrictions,
                quantities,
                pantry,
                customPrices,
                totalSpent,
                eligibleFoods,
                byId,
                1);
    }

    PlanSimulationResponse buildBasketResponse(
            GoalType goal,
            BigDecimal weeklyBudgetBrl,
            int targetDailyProtein,
            boolean hasRestrictions,
            Map<Long, Integer> quantities,
            PantryResolution pantry,
            Map<Long, BigDecimal> customPrices,
            BigDecimal totalSpent,
            List<FoodItem> eligibleFoods,
            Map<Long, FoodItem> byId,
            int householdSize) {
        Optional<String> narrowPoolWarning = buildNarrowPoolWarning(eligibleFoods, hasRestrictions);

        List<ShoppingBasketItemResponse> shoppingList = quantities.entrySet().stream()
                .map(entry -> {
                    FoodItem item = byId.get(entry.getKey());
                    int qty = entry.getValue();
                    BigDecimal unitPrice = effectivePrice(item, customPrices);
                    return new ShoppingBasketItemResponse(
                            item.getId(),
                            item.getName(),
                            item.getCategory(),
                            item.getMarketSection().displayName(),
                            qty,
                            item.getUnitLabel(),
                            unitPrice.setScale(2, RoundingMode.HALF_UP),
                            unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP),
                            item.proteinInUnit().multiply(BigDecimal.valueOf(qty)).setScale(1, RoundingMode.HALF_UP),
                            item.kcalInUnit().multiply(BigDecimal.valueOf(qty)).setScale(0, RoundingMode.HALF_UP));
                })
                .sorted(Comparator.comparing(ShoppingBasketItemResponse::marketSection)
                        .thenComparing(ShoppingBasketItemResponse::name))
                .toList();

        BigDecimal dailyProtein = calculateDailyProtein(quantities, byId, pantry.weeklyProteinGrams());
        BigDecimal dailyCalories = calculateDailyCalories(quantities, byId, pantry.weeklyCalories());
        BigDecimal remaining = weeklyBudgetBrl.subtract(totalSpent).setScale(2, RoundingMode.HALF_UP);

        List<String> notes = buildSimulationNotes(
                weeklyBudgetBrl,
                targetDailyProtein,
                dailyProtein,
                pantry.ignoredRestrictedCount(),
                narrowPoolWarning);

        BigDecimal normalizedTotalSpent = totalSpent.setScale(2, RoundingMode.HALF_UP);
        BigDecimal divisor = BigDecimal.valueOf(Math.max(1, householdSize));
        BigDecimal perPersonDailyProtein = dailyProtein.divide(divisor, 1, RoundingMode.HALF_UP);
        BigDecimal perPersonWeeklyCost = normalizedTotalSpent.divide(divisor, 2, RoundingMode.HALF_UP);

        return new PlanSimulationResponse(
                goal,
                weeklyBudgetBrl.setScale(2, RoundingMode.HALF_UP),
                normalizedTotalSpent,
                remaining,
                targetDailyProtein,
                dailyProtein,
                dailyCalories,
                shoppingList,
                pantry.pantryItemsUsed(),
                notes,
                householdSize,
                perPersonDailyProtein,
                perPersonWeeklyCost);
    }

    private Optional<String> buildNarrowPoolWarning(List<FoodItem> eligibleFoods, boolean hasRestrictions) {
        if (!hasRestrictions) {
            return Optional.empty();
        }
        long distinctCategories = eligibleFoods.stream().map(FoodItem::getCategory).distinct().count();
        long proteinSources = eligibleFoods.stream()
                .filter(item -> item.getCategory() == FoodCategory.PROTEINA)
                .count();
        if (eligibleFoods.size() < NARROW_POOL_MIN_FOODS
                || distinctCategories < NARROW_POOL_MIN_CATEGORIES
                || proteinSources < NARROW_POOL_MIN_PROTEIN_SOURCES) {
            return Optional.of("As restricoes combinadas reduziram o catalogo elegivel para "
                    + eligibleFoods.size() + " alimentos em " + distinctCategories
                    + " categorias (" + proteinSources
                    + " fontes de proteina). Considere revisar os filtros ou consultar um nutricionista para manter variedade nutricional.");
        }
        return Optional.empty();
    }

    private List<String> buildSimulationNotes(
            BigDecimal weeklyBudgetBrl,
            int targetDailyProtein,
            BigDecimal dailyProtein,
            int ignoredRestrictedPantryCount,
            Optional<String> narrowPoolWarning) {
        List<String> notes = new ArrayList<>();
        notes.add("Planejamento economico e educativo baseado em valores nutricionais de referencia (nao substitui acompanhamento de nutricionista).");
        if (ignoredRestrictedPantryCount > 0) {
            notes.add(ignoredRestrictedPantryCount
                    + " item(ns) da despensa foram desconsiderados por conflito com as restricoes alimentares informadas.");
        }
        narrowPoolWarning.ifPresent(notes::add);

        if (dailyProtein.compareTo(BigDecimal.valueOf(targetDailyProtein)) < 0) {
            notes.add("Com o orcamento de R$ " + weeklyBudgetBrl.setScale(2, RoundingMode.HALF_UP)
                    + ", a estimativa diaria chegou a " + dailyProtein + "g de proteina (abaixo da meta de "
                    + targetDailyProtein + "g/dia).");
        }
        return notes;
    }

    record PrincipalPlannerContext(
            Map<Long, BigDecimal> savedPricesBrl,
            Map<Long, Integer> savedPantryGrams
    ) {
        static PrincipalPlannerContext empty() {
            return new PrincipalPlannerContext(Map.of(), Map.of());
        }
    }

    record PantryResolution(
            Map<Long, Integer> effectiveGramsByFoodId,
            List<PantryItemUsedResponse> pantryItemsUsed,
            BigDecimal weeklyProteinGrams,
            BigDecimal weeklyCalories,
            int ignoredRestrictedCount
    ) {
        static PantryResolution empty() {
            return new PantryResolution(Map.of(), List.of(), BigDecimal.ZERO, BigDecimal.ZERO, 0);
        }
    }
}
