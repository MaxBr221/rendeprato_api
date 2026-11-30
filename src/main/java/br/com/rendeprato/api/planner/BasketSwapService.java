package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.planner.ShoppingBasketOptimizerService.PantryResolution;
import br.com.rendeprato.api.planner.ShoppingBasketOptimizerService.PrincipalPlannerContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sugestao de substitutos compativeis e aplicacao deterministica de Troca Economica na Cesta Semanal.
 */
@Service
public class BasketSwapService {

    private static final int DEFAULT_CURRENT_QUANTITY = 1;

    private final FoodRepository foodRepository;
    private final ShoppingBasketOptimizerService optimizerService;

    public BasketSwapService(FoodRepository foodRepository, ShoppingBasketOptimizerService optimizerService) {
        this.foodRepository = foodRepository;
        this.optimizerService = optimizerService;
    }

    @Transactional(readOnly = true)
    public SubstitutionListResponse listSubstitutions(SubstitutionQueryRequest request) {
        return listSubstitutionsInternal(request, Map.of(), Map.of());
    }

    @Transactional(readOnly = true)
    public SubstitutionListResponse listSubstitutionsForPrincipal(SubstitutionQueryRequest request, Jwt jwt) {
        PrincipalPlannerContext context = optimizerService.resolvePrincipalContext(jwt, request.pantryItems());
        return listSubstitutionsInternal(request, context.savedPricesBrl(), context.savedPantryGrams());
    }

    @Transactional(readOnly = true)
    public PlanSimulationResponse applySwap(BasketSwapRequest request) {
        return applySwapInternal(request, Map.of(), Map.of());
    }

    @Transactional(readOnly = true)
    public PlanSimulationResponse applySwapForPrincipal(BasketSwapRequest request, Jwt jwt) {
        PrincipalPlannerContext context = optimizerService.resolvePrincipalContext(jwt, request.pantryItems());
        return applySwapInternal(request, context.savedPricesBrl(), context.savedPantryGrams());
    }

    private SubstitutionListResponse listSubstitutionsInternal(
            SubstitutionQueryRequest request,
            Map<Long, BigDecimal> savedUserPricesBrl,
            Map<Long, Integer> savedUserPantryGrams) {
        List<FoodItem> allActiveFoods = foodRepository.findByActiveTrueOrderByNameAsc();
        Map<Long, FoodItem> activeFoodsById = allActiveFoods.stream()
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        FoodItem targetFood = requireActiveFood(activeFoodsById, request.targetFoodId());
        int currentQty = request.currentQuantity() != null ? request.currentQuantity() : DEFAULT_CURRENT_QUANTITY;

        Set<String> normalizedExclusions = FoodItem.normalizeTags(request.excludedTags());
        PantryResolution pantry = optimizerService.resolveEffectivePantry(
                request.pantryItems(),
                savedUserPantryGrams,
                activeFoodsById,
                normalizedExclusions);
        Map<Long, BigDecimal> customPrices = optimizerService.resolveEffectivePrices(
                savedUserPricesBrl,
                request.customPricesBrl());

        Set<Long> excludedFoodIds = request.excludeFoodIds() == null
                ? Set.of()
                : Set.copyOf(request.excludeFoodIds());

        BigDecimal currentUnitPrice = optimizerService.effectivePrice(targetFood, customPrices);
        BigDecimal currentTotalPrice = currentUnitPrice
                .multiply(BigDecimal.valueOf(currentQty))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentTotalProtein = targetFood.proteinInUnit()
                .multiply(BigDecimal.valueOf(currentQty));
        BigDecimal currentTotalCalories = targetFood.kcalInUnit()
                .multiply(BigDecimal.valueOf(currentQty));
        int currentTotalGrams = targetFood.getUnitGrams() * currentQty;

        List<CandidateMatch> matches = new ArrayList<>();
        for (FoodItem candidate : allActiveFoods) {
            if (candidate.getId().equals(targetFood.getId())
                    || excludedFoodIds.contains(candidate.getId())
                    || candidate.getCategory() != targetFood.getCategory()
                    || candidate.matchesAnyExclusion(normalizedExclusions)) {
                continue;
            }

            int maxUnits = optimizerService.maxAdditionalPurchasableUnits(
                    candidate,
                    0,
                    pantry.effectiveGramsByFoodId());
            if (maxUnits < 1) {
                continue;
            }

            int idealQty = Math.min(
                    maxUnits,
                    computeEquivalentUnits(
                            targetFood.getCategory(),
                            currentTotalProtein,
                            currentTotalCalories,
                            currentTotalGrams,
                            candidate));

            BigDecimal candidateUnitPrice = optimizerService.effectivePrice(candidate, customPrices);
            int affordableQty = findMaxQuantityWithinSpend(candidateUnitPrice, idealQty, currentTotalPrice);
            if (affordableQty < 1) {
                continue;
            }

            BigDecimal totalPrice = candidateUnitPrice
                    .multiply(BigDecimal.valueOf(affordableQty))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal priceDelta = totalPrice.subtract(currentTotalPrice).setScale(2, RoundingMode.HALF_UP);

            BigDecimal totalProtein = candidate.proteinInUnit()
                    .multiply(BigDecimal.valueOf(affordableQty))
                    .setScale(1, RoundingMode.HALF_UP);
            BigDecimal proteinDelta = totalProtein
                    .subtract(currentTotalProtein.setScale(1, RoundingMode.HALF_UP))
                    .setScale(1, RoundingMode.HALF_UP);

            BigDecimal totalCalories = candidate.kcalInUnit()
                    .multiply(BigDecimal.valueOf(affordableQty))
                    .setScale(0, RoundingMode.HALF_UP);
            BigDecimal calorieDelta = totalCalories
                    .subtract(currentTotalCalories.setScale(0, RoundingMode.HALF_UP))
                    .setScale(0, RoundingMode.HALF_UP);

            SubstitutionOptionResponse option = new SubstitutionOptionResponse(
                    candidate.getId(),
                    candidate.getName(),
                    candidate.getCategory(),
                    candidate.getMarketSection().displayName(),
                    affordableQty,
                    candidate.getUnitLabel(),
                    candidateUnitPrice.setScale(2, RoundingMode.HALF_UP),
                    totalPrice,
                    priceDelta,
                    totalProtein,
                    proteinDelta,
                    totalCalories,
                    calorieDelta,
                    priceDelta.signum() < 0);
            matches.add(new CandidateMatch(candidate, option));
        }

        matches.sort(buildCandidateComparator(targetFood.getCategory(), customPrices));

        Stream<SubstitutionOptionResponse> optionStream = matches.stream().map(CandidateMatch::option);
        if (request.limit() != null) {
            optionStream = optionStream.limit(request.limit());
        }
        List<SubstitutionOptionResponse> alternatives = optionStream.toList();

        String message = alternatives.isEmpty()
                ? "Nao ha substituto compativel de menor ou igual custo disponivel nesta categoria para os filtros atuais."
                : alternatives.size() + " alternativa(s) de troca economica encontrada(s).";

        return new SubstitutionListResponse(
                targetFood.getId(),
                targetFood.getName(),
                targetFood.getCategory(),
                currentQty,
                currentTotalPrice,
                alternatives,
                message);
    }

    private PlanSimulationResponse applySwapInternal(
            BasketSwapRequest request,
            Map<Long, BigDecimal> savedUserPricesBrl,
            Map<Long, Integer> savedUserPantryGrams) {
        if (request.fromFoodId().equals(request.toFoodId())) {
            throw new BusinessRuleException("O alimento substituto deve ser diferente do alimento de origem.");
        }

        BigDecimal weeklyBudget = request.weeklyBudgetBrl().setScale(2, RoundingMode.HALF_UP);

        List<FoodItem> allActiveFoods = foodRepository.findByActiveTrueOrderByNameAsc();
        Map<Long, FoodItem> activeFoodsById = allActiveFoods.stream()
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        Map<Long, Integer> basketQuantities = parseAndValidateCurrentBasket(request.currentBasket(), activeFoodsById);
        if (!basketQuantities.containsKey(request.fromFoodId())) {
            throw new BusinessRuleException(
                    "O alimento de origem nao esta presente na cesta atual: " + request.fromFoodId());
        }

        FoodItem fromFood = activeFoodsById.get(request.fromFoodId());
        FoodItem toFood = requireActiveFood(activeFoodsById, request.toFoodId());

        Set<String> normalizedExclusions = FoodItem.normalizeTags(request.excludedTags());
        if (toFood.matchesAnyExclusion(normalizedExclusions)) {
            throw new BusinessRuleException(
                    "O alimento substituto conflita com as restricoes alimentares informadas.");
        }
        if (toFood.getCategory() != fromFood.getCategory()) {
            throw new BusinessRuleException(
                    "O alimento substituto deve pertencer a mesma categoria nutricional (" + fromFood.getCategory() + ").");
        }

        PantryResolution pantry = optimizerService.resolveEffectivePantry(
                request.pantryItems(),
                savedUserPantryGrams,
                activeFoodsById,
                normalizedExclusions);
        Map<Long, BigDecimal> customPrices = optimizerService.resolveEffectivePrices(
                savedUserPricesBrl,
                request.customPricesBrl());

        // Valida todos os itens da cesta atual (incluindo fromFoodId) contra restricoes e teto semanal antes de remover
        for (Map.Entry<Long, Integer> entry : basketQuantities.entrySet()) {
            FoodItem item = activeFoodsById.get(entry.getKey());
            int qty = entry.getValue();
            if (item.matchesAnyExclusion(normalizedExclusions)) {
                throw new BusinessRuleException(
                        "A cesta atual contem alimento incompativel com as restricoes informadas: " + item.getName());
            }
            int maxAllowed = optimizerService.maxAdditionalPurchasableUnits(item, 0, pantry.effectiveGramsByFoodId());
            if (qty > maxAllowed) {
                throw new BusinessRuleException(
                        "A quantidade atual na cesta excede o teto semanal para o alimento: " + item.getName());
            }
        }

        int removedFromQty = basketQuantities.remove(request.fromFoodId());

        BigDecimal otherItemsSpent = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : basketQuantities.entrySet()) {
            FoodItem item = activeFoodsById.get(entry.getKey());
            BigDecimal itemCost = optimizerService.effectivePrice(item, customPrices)
                    .multiply(BigDecimal.valueOf(entry.getValue()))
                    .setScale(2, RoundingMode.HALF_UP);
            otherItemsSpent = otherItemsSpent.add(itemCost);
        }

        int existingToQty = basketQuantities.getOrDefault(toFood.getId(), 0);
        int maxAdditionalUnits = optimizerService.maxAdditionalPurchasableUnits(
                toFood,
                existingToQty,
                pantry.effectiveGramsByFoodId());
        if (maxAdditionalUnits < 1) {
            throw new BusinessRuleException(
                    "O alimento substituto ja atingiu o teto semanal somado a cesta ou despensa.");
        }

        BigDecimal toUnitPrice = optimizerService.effectivePrice(toFood, customPrices);
        BigDecimal remainingBudgetBeforeSwap = weeklyBudget.subtract(otherItemsSpent);

        int additionalUnitsToBuy;
        if (request.targetQuantity() != null) {
            if (request.targetQuantity() > maxAdditionalUnits) {
                throw new BusinessRuleException(
                        "A quantidade solicitada excede o teto semanal do alimento substituto.");
            }
            BigDecimal swapCost = toUnitPrice
                    .multiply(BigDecimal.valueOf(request.targetQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            if (swapCost.compareTo(remainingBudgetBeforeSwap) > 0) {
                throw new BusinessRuleException(
                        "Orcamento semanal insuficiente para aplicar a troca sem ultrapassar R$ " + weeklyBudget);
            }
            additionalUnitsToBuy = request.targetQuantity();
        } else {
            BigDecimal fromTotalProtein = fromFood.proteinInUnit().multiply(BigDecimal.valueOf(removedFromQty));
            BigDecimal fromTotalCalories = fromFood.kcalInUnit().multiply(BigDecimal.valueOf(removedFromQty));
            int fromTotalGrams = fromFood.getUnitGrams() * removedFromQty;

            int idealQty = Math.min(
                    maxAdditionalUnits,
                    computeEquivalentUnits(
                            fromFood.getCategory(),
                            fromTotalProtein,
                            fromTotalCalories,
                            fromTotalGrams,
                            toFood));
            additionalUnitsToBuy = findMaxQuantityWithinSpend(toUnitPrice, idealQty, remainingBudgetBeforeSwap);
            if (additionalUnitsToBuy < 1) {
                throw new BusinessRuleException(
                        "Orcamento semanal insuficiente para aplicar a troca sem ultrapassar R$ " + weeklyBudget);
            }
        }

        basketQuantities.merge(toFood.getId(), additionalUnitsToBuy, Integer::sum);
        BigDecimal totalSpent = otherItemsSpent.add(
                toUnitPrice.multiply(BigDecimal.valueOf(additionalUnitsToBuy)).setScale(2, RoundingMode.HALF_UP));

        List<FoodItem> eligibleFoods = FoodItem.excludeRestricted(allActiveFoods, request.excludedTags());
        int targetDailyProtein = optimizerService.resolveTargetDailyProtein(
                request.dailyProteinTargetGrams(),
                request.goal());

        return optimizerService.buildBasketResponse(
                request.goal(),
                weeklyBudget,
                targetDailyProtein,
                !normalizedExclusions.isEmpty(),
                basketQuantities,
                pantry,
                customPrices,
                totalSpent,
                eligibleFoods,
                activeFoodsById);
    }

    private Map<Long, Integer> parseAndValidateCurrentBasket(
            List<BasketItemInput> currentBasket,
            Map<Long, FoodItem> activeFoodsById) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        Set<Long> seenIds = new HashSet<>();
        for (BasketItemInput item : currentBasket) {
            if (!seenIds.add(item.foodId())) {
                throw new BusinessRuleException("Alimento duplicado na cesta atual: " + item.foodId());
            }
            requireActiveFood(activeFoodsById, item.foodId());
            quantities.put(item.foodId(), item.quantity());
        }
        return quantities;
    }

    private FoodItem requireActiveFood(Map<Long, FoodItem> activeFoodsById, Long foodId) {
        FoodItem food = activeFoodsById.get(foodId);
        if (food == null) {
            throw new ResourceNotFoundException("Alimento compravel nao encontrado ou inativo: " + foodId);
        }
        return food;
    }

    private int computeEquivalentUnits(
            FoodCategory category,
            BigDecimal referenceProteinGrams,
            BigDecimal referenceCalories,
            int referenceGrams,
            FoodItem candidate) {
        if (category.isProteinFocused()
                && candidate.proteinInUnit().signum() > 0
                && referenceProteinGrams.signum() > 0) {
            int units = referenceProteinGrams
                    .divide(candidate.proteinInUnit(), 0, RoundingMode.HALF_UP)
                    .intValue();
            return Math.max(1, units);
        }

        if (category == FoodCategory.CARBOIDRATO
                && candidate.kcalInUnit().signum() > 0
                && referenceCalories.signum() > 0) {
            int units = referenceCalories
                    .divide(candidate.kcalInUnit(), 0, RoundingMode.HALF_UP)
                    .intValue();
            return Math.max(1, units);
        }

        int unitsByWeight = BigDecimal.valueOf(referenceGrams)
                .divide(BigDecimal.valueOf(candidate.getUnitGrams()), 0, RoundingMode.HALF_UP)
                .intValue();
        return Math.max(1, unitsByWeight);
    }

    private int findMaxQuantityWithinSpend(BigDecimal unitPrice, int maxDesiredQty, BigDecimal maxAllowedSpend) {
        if (maxAllowedSpend.signum() < 0) {
            return 0;
        }
        for (int qty = maxDesiredQty; qty >= 1; qty--) {
            BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            if (total.compareTo(maxAllowedSpend) <= 0) {
                return qty;
            }
        }
        return 0;
    }

    private Comparator<CandidateMatch> buildCandidateComparator(
            FoodCategory category,
            Map<Long, BigDecimal> customPrices) {
        Comparator<CandidateMatch> cheaperFirst = Comparator.comparing(
                (CandidateMatch m) -> !m.option().cheaper());

        Comparator<CandidateMatch> valueRank;
        if (category.isProteinFocused()) {
            valueRank = Comparator.comparing(
                    (CandidateMatch m) -> optimizerService.effectiveProteinPerReal(m.food(), customPrices))
                    .reversed();
        } else if (category == FoodCategory.CARBOIDRATO) {
            valueRank = Comparator.comparing(
                    (CandidateMatch m) -> optimizerService.effectiveKcalPerReal(m.food(), customPrices))
                    .reversed();
        } else {
            valueRank = Comparator.comparing((CandidateMatch m) -> m.option().totalPriceBrl());
        }

        return cheaperFirst
                .thenComparing(valueRank)
                .thenComparing(m -> m.option().name());
    }

    private record CandidateMatch(FoodItem food, SubstitutionOptionResponse option) {
    }
}
