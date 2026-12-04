package br.com.rendeprato.api.recipe;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.billing.BillingResource;
import br.com.rendeprato.api.billing.BillingService;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.plan.WeeklyPlan;
import br.com.rendeprato.api.plan.WeeklyPlanItem;
import br.com.rendeprato.api.plan.WeeklyPlanItemRepository;
import br.com.rendeprato.api.plan.WeeklyPlanPantryItem;
import br.com.rendeprato.api.plan.WeeklyPlanPantryItemRepository;
import br.com.rendeprato.api.plan.WeeklyPlanRepository;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedIngredient;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import br.com.rendeprato.api.recipe.RecipeGenerationCommand.AllowedPlanFood;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orquestracao, validacao deterministica e cache persistido do Roteiro Culinario com Gemini.
 */
@Service
public class WeeklyRecipeService {

    private static final String EDUCATIONAL_NOTE =
            "Roteiro culinario pratico baseado estritamente nos alimentos do seu Plano Semanal (nao substitui acompanhamento de nutricionista).";

    private final WeeklyPlanRepository weeklyPlanRepository;
    private final WeeklyPlanItemRepository weeklyPlanItemRepository;
    private final WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private final WeeklyPlanRecipeRepository weeklyPlanRecipeRepository;
    private final UserProfileService userProfileService;
    private final RecipeGeneratorClient recipeGeneratorClient;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final BillingService billingService;

    public WeeklyRecipeService(
            WeeklyPlanRepository weeklyPlanRepository,
            WeeklyPlanItemRepository weeklyPlanItemRepository,
            WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository,
            WeeklyPlanRecipeRepository weeklyPlanRecipeRepository,
            UserProfileService userProfileService,
            RecipeGeneratorClient recipeGeneratorClient,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this(
                weeklyPlanRepository,
                weeklyPlanItemRepository,
                weeklyPlanPantryItemRepository,
                weeklyPlanRecipeRepository,
                userProfileService,
                recipeGeneratorClient,
                objectMapper,
                transactionManager,
                null);
    }

    @Autowired
    public WeeklyRecipeService(
            WeeklyPlanRepository weeklyPlanRepository,
            WeeklyPlanItemRepository weeklyPlanItemRepository,
            WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository,
            WeeklyPlanRecipeRepository weeklyPlanRecipeRepository,
            UserProfileService userProfileService,
            RecipeGeneratorClient recipeGeneratorClient,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            BillingService billingService
    ) {
        this.weeklyPlanRepository = weeklyPlanRepository;
        this.weeklyPlanItemRepository = weeklyPlanItemRepository;
        this.weeklyPlanPantryItemRepository = weeklyPlanPantryItemRepository;
        this.weeklyPlanRecipeRepository = weeklyPlanRecipeRepository;
        this.userProfileService = userProfileService;
        this.recipeGeneratorClient = recipeGeneratorClient;
        this.objectMapper = objectMapper;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.billingService = billingService;
    }

    public WeeklyRecipeResponse generateOrGetCached(Jwt jwt, Long planId, GenerateRecipeRequest request) {
        RecipeMode mode = (request != null && request.mode() != null) ? request.mode() : RecipeMode.MARMITAS_LOTE;
        boolean forceRegenerate = request != null && Boolean.TRUE.equals(request.forceRegenerate());

        ReadPreparation preparation = readTransaction.execute(status -> {
            UserAccount user = userProfileService.requireActiveUser(jwt);
            WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

            Optional<WeeklyPlanRecipe> existingRecipe = weeklyPlanRecipeRepository.findByPlanIdAndMode(planId, mode);
            if (existingRecipe.isPresent() && !forceRegenerate) {
                return ReadPreparation.fromCache(toResponse(plan.getId(), existingRecipe.get(), true));
            }

            Map<Long, AllowedPlanFood> allowedFoodsById = collectAllowedPlanFoods(plan.getId());
            if (allowedFoodsById.isEmpty()) {
                throw new BusinessRuleException("O plano semanal nao possui alimentos para gerar roteiro culinario.");
            }

            RecipeGenerationCommand command = new RecipeGenerationCommand(
                    plan.getTitle(),
                    plan.getGoal(),
                    mode,
                    plan.getExcludedTags(),
                    List.copyOf(allowedFoodsById.values()));
            return ReadPreparation.toGenerate(user.getId(), allowedFoodsById, command);
        });

        if (preparation.cachedResponse() != null) {
            return preparation.cachedResponse();
        }

        if (billingService != null) {
            billingService.assertQuotaAvailable(preparation.userId(), BillingResource.RECIPE_GENERATION);
        }

        // Chamada externa ao Gemini e validacao ocorrem fora de transacao de banco para nao reter conexoes.
        GeneratedRecipeDraft draft = recipeGeneratorClient.generate(preparation.command());
        CachedRecipePayload validatedPayload = validateAndEnrichDraft(draft, preparation.allowedFoodsById());
        String serializedJson = serializePayload(validatedPayload);
        String modelName = (draft.modelName() == null || draft.modelName().isBlank())
                ? "gemini"
                : draft.modelName().trim();

        return writeTransaction.execute(status -> persistGeneratedRecipe(
                jwt, planId, preparation.userId(), mode, forceRegenerate, modelName, serializedJson));
    }

    private WeeklyRecipeResponse persistGeneratedRecipe(
            Jwt jwt,
            Long planId,
            Long userId,
            RecipeMode mode,
            boolean forceRegenerate,
            String modelName,
            String serializedJson
    ) {
        // Mantem estritamente a ordem de lock users -> weekly_plans -> weekly_plan_recipes para evitar deadlocks.
        userProfileService.requireActiveUserForUpdate(jwt);
        WeeklyPlan lockedPlan = weeklyPlanRepository.findByIdAndUserIdForUpdate(planId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        Optional<WeeklyPlanRecipe> existingRecipe = weeklyPlanRecipeRepository.findByPlanIdAndMode(lockedPlan.getId(), mode);
        if (existingRecipe.isPresent() && !forceRegenerate) {
            return toResponse(lockedPlan.getId(), existingRecipe.get(), true);
        }

        if (billingService != null) {
            billingService.consumeQuota(userId, BillingResource.RECIPE_GENERATION);
        }

        if (existingRecipe.isPresent()) {
            WeeklyPlanRecipe entity = existingRecipe.get();
            entity.updateRecipe(modelName, serializedJson);
            WeeklyPlanRecipe savedEntity = weeklyPlanRecipeRepository.saveAndFlush(entity);
            return toResponse(lockedPlan.getId(), savedEntity, false);
        }

        WeeklyPlanRecipe savedEntity = weeklyPlanRecipeRepository.saveAndFlush(
                new WeeklyPlanRecipe(lockedPlan, mode, modelName, serializedJson));
        return toResponse(lockedPlan.getId(), savedEntity, false);
    }

    private record ReadPreparation(
            WeeklyRecipeResponse cachedResponse,
            Long userId,
            Map<Long, AllowedPlanFood> allowedFoodsById,
            RecipeGenerationCommand command
    ) {
        private static ReadPreparation fromCache(WeeklyRecipeResponse response) {
            return new ReadPreparation(response, null, Map.of(), null);
        }

        private static ReadPreparation toGenerate(
                Long userId,
                Map<Long, AllowedPlanFood> allowedFoodsById,
                RecipeGenerationCommand command
        ) {
            return new ReadPreparation(null, userId, allowedFoodsById, command);
        }
    }

    @Transactional(readOnly = true)
    public WeeklyRecipeResponse getCached(Jwt jwt, Long planId, RecipeMode mode) {
        RecipeMode resolvedMode = mode != null ? mode : RecipeMode.MARMITAS_LOTE;
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        WeeklyPlanRecipe entity = weeklyPlanRecipeRepository.findByPlanIdAndMode(plan.getId(), resolvedMode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Roteiro culinario ainda nao gerado para o plano " + planId + " no modo " + resolvedMode));
        return toResponse(plan.getId(), entity, true);
    }

    @Transactional(readOnly = true)
    public Optional<WeeklyRecipeResponse> findLatestForPlan(Long planId) {
        return weeklyPlanRecipeRepository.findFirstByPlanIdOrderByUpdatedAtDesc(planId)
                .map(entity -> toResponse(planId, entity, true));
    }

    private Map<Long, AllowedPlanFood> collectAllowedPlanFoods(Long planId) {
        Map<Long, Integer> gramsByFoodId = new LinkedHashMap<>();
        Map<Long, FoodItem> foodsById = new LinkedHashMap<>();

        for (WeeklyPlanItem item : weeklyPlanItemRepository.findAllWithFoodByPlanId(planId)) {
            FoodItem food = item.getFood();
            foodsById.put(food.getId(), food);
            gramsByFoodId.merge(food.getId(), item.getQuantity() * food.getUnitGrams(), Integer::sum);
        }

        for (WeeklyPlanPantryItem pantryItem : weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(planId)) {
            FoodItem food = pantryItem.getFood();
            foodsById.put(food.getId(), food);
            gramsByFoodId.merge(food.getId(), pantryItem.getAvailableGrams(), Integer::sum);
        }

        Map<Long, AllowedPlanFood> result = new LinkedHashMap<>();
        for (Map.Entry<Long, FoodItem> entry : foodsById.entrySet()) {
            FoodItem food = entry.getValue();
            result.put(food.getId(), new AllowedPlanFood(
                    food.getId(),
                    food.getName(),
                    food.getCategory().name(),
                    gramsByFoodId.get(food.getId()),
                    food.getUnitLabel()));
        }
        return result;
    }

    private CachedRecipePayload validateAndEnrichDraft(
            GeneratedRecipeDraft draft,
            Map<Long, AllowedPlanFood> allowedFoodsById
    ) {
        if (draft == null
                || isBlank(draft.title())
                || isBlank(draft.summary())
                || isBlank(draft.storageTip())
                || draft.sections() == null
                || draft.sections().isEmpty()) {
            throw new ServiceUnavailableException("Resposta do provedor de IA incompleta para o roteiro culinario.");
        }

        List<RecipeSectionResponse> enrichedSections = draft.sections().stream()
                .map(section -> validateAndEnrichSection(section, allowedFoodsById))
                .toList();

        return new CachedRecipePayload(
                draft.title().trim(),
                draft.summary().trim(),
                draft.storageTip().trim(),
                enrichedSections);
    }

    private RecipeSectionResponse validateAndEnrichSection(
            GeneratedSection section,
            Map<Long, AllowedPlanFood> allowedFoodsById
    ) {
        if (section == null
                || isBlank(section.title())
                || section.ingredients() == null
                || section.ingredients().isEmpty()
                || section.steps() == null
                || section.steps().isEmpty()) {
            throw new ServiceUnavailableException(
                    "Resposta do provedor de IA contem etapa invalida no roteiro culinario.");
        }

        List<RecipeIngredientResponse> enrichedIngredients = enrichIngredients(section.ingredients(), allowedFoodsById);
        List<String> cleanSteps = section.steps().stream()
                .filter(s -> !isBlank(s))
                .map(String::trim)
                .toList();
        if (cleanSteps.isEmpty()) {
            throw new ServiceUnavailableException(
                    "Resposta do provedor de IA nao trouxe instrucoes de preparo validas.");
        }

        Integer prepMinutes = (section.prepMinutes() != null && section.prepMinutes() > 0)
                ? section.prepMinutes()
                : 20;
        String scheduleLabel = isBlank(section.scheduleLabel()) ? "Semana" : section.scheduleLabel().trim();

        return new RecipeSectionResponse(
                section.title().trim(),
                scheduleLabel,
                prepMinutes,
                enrichedIngredients,
                cleanSteps);
    }

    private List<RecipeIngredientResponse> enrichIngredients(
            List<GeneratedIngredient> ingredients,
            Map<Long, AllowedPlanFood> allowedFoodsById
    ) {
        List<RecipeIngredientResponse> enriched = new ArrayList<>(ingredients.size());
        for (GeneratedIngredient ing : ingredients) {
            if (ing == null || ing.foodId() == null || !allowedFoodsById.containsKey(ing.foodId())) {
                throw new ServiceUnavailableException(
                        "O provedor de IA sugeriu ingrediente fora do plano semanal. Tente gerar novamente.");
            }
            AllowedPlanFood allowed = allowedFoodsById.get(ing.foodId());
            String portionNote = isBlank(ing.portionNote())
                    ? allowed.totalGrams() + "g disponiveis"
                    : ing.portionNote().trim();
            enriched.add(new RecipeIngredientResponse(allowed.foodId(), allowed.name(), portionNote));
        }
        return List.copyOf(enriched);
    }

    private String serializePayload(CachedRecipePayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao serializar roteiro culinario.", ex);
        }
    }

    private WeeklyRecipeResponse toResponse(Long planId, WeeklyPlanRecipe entity, boolean cached) {
        CachedRecipePayload payload;
        try {
            payload = objectMapper.readValue(entity.getContentJson(), CachedRecipePayload.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao ler roteiro culinario salvo.", ex);
        }
        return new WeeklyRecipeResponse(
                planId,
                entity.getMode(),
                payload.title(),
                payload.summary(),
                payload.storageTip(),
                entity.getModelName(),
                cached,
                payload.sections(),
                List.of(EDUCATIONAL_NOTE),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record CachedRecipePayload(
            String title,
            String summary,
            String storageTip,
            List<RecipeSectionResponse> sections
    ) {
    }
}
