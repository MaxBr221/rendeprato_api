package br.com.rendeprato.api.recipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.MarketSection;
import br.com.rendeprato.api.plan.WeeklyPlan;
import br.com.rendeprato.api.plan.WeeklyPlanItem;
import br.com.rendeprato.api.plan.WeeklyPlanItemRepository;
import br.com.rendeprato.api.plan.WeeklyPlanPantryItem;
import br.com.rendeprato.api.plan.WeeklyPlanPantryItemRepository;
import br.com.rendeprato.api.plan.WeeklyPlanRepository;
import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedIngredient;
import br.com.rendeprato.api.recipe.GeneratedRecipeDraft.GeneratedSection;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class WeeklyRecipeServiceTest {

    private WeeklyPlanRepository weeklyPlanRepository;
    private WeeklyPlanItemRepository weeklyPlanItemRepository;
    private WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private WeeklyPlanRecipeRepository weeklyPlanRecipeRepository;
    private UserProfileService userProfileService;
    private RecipeGeneratorClient recipeGeneratorClient;
    private WeeklyRecipeService weeklyRecipeService;

    private Jwt jwtUserA;
    private UserAccount userA;
    private WeeklyPlan plan;
    private FoodItem chicken;
    private FoodItem beans;

    @BeforeEach
    void setUp() {
        weeklyPlanRepository = mock(WeeklyPlanRepository.class);
        weeklyPlanItemRepository = mock(WeeklyPlanItemRepository.class);
        weeklyPlanPantryItemRepository = mock(WeeklyPlanPantryItemRepository.class);
        weeklyPlanRecipeRepository = mock(WeeklyPlanRecipeRepository.class);
        userProfileService = mock(UserProfileService.class);
        recipeGeneratorClient = mock(RecipeGeneratorClient.class);

        weeklyRecipeService = new WeeklyRecipeService(
                weeklyPlanRepository,
                weeklyPlanItemRepository,
                weeklyPlanPantryItemRepository,
                weeklyPlanRecipeRepository,
                userProfileService,
                recipeGeneratorClient,
                new ObjectMapper().findAndRegisterModules(),
                mock(PlatformTransactionManager.class));

        jwtUserA = Jwt.withTokenValue("tok-a").header("alg", "HS256").subject("10").build();
        userA = new UserAccount("Marina", "marina@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(userA, "id", 10L);

        plan = new WeeklyPlan(userA, "Semana Marmita", GoalType.HIPERTROFIA,
                new BigDecimal("120.00"), 110, Set.of("lactose"));
        ReflectionTestUtils.setField(plan, "id", 500L);

        chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, "1 kg", 1000, "21.90");
        beans = food(2L, "Feijao carioca", FoodCategory.LEGUMINOSA, "1 kg", 1000, "7.90");

        when(userProfileService.requireActiveUser(jwtUserA)).thenReturn(userA);
        when(userProfileService.requireActiveUserForUpdate(jwtUserA)).thenReturn(userA);
    }

    @Test
    void shouldGeneratePersistAndReuseCachedRecipeIncludingPantryFoods() {
        WeeklyPlanItem item = new WeeklyPlanItem(plan, chicken, 2, new BigDecimal("21.90"));
        WeeklyPlanPantryItem pantryItem = new WeeklyPlanPantryItem(plan, beans, 500);

        when(weeklyPlanRepository.findByIdAndUserId(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of(item));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of(pantryItem));

        GeneratedRecipeDraft draft = new GeneratedRecipeDraft(
                "Marmitas Praticas de Frango e Feijao",
                "Preparo em lote para 5 dias usando frango comprado e feijao da despensa.",
                "Congele por ate 30 dias em potes hermeticos.",
                List.of(new GeneratedSection(
                        "Base de Proteina e Leguminosa",
                        "Domingo (1h)",
                        60,
                        List.of(
                                new GeneratedIngredient(1L, "2 kg em cubos"),
                                new GeneratedIngredient(2L, "500 g cozidos")),
                        List.of("Tempere e grelhe o frango.", "Cozinhe o feijao e porcione."))),
                "gemini-3.8-flash");

        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.MARMITAS_LOTE))
                .thenReturn(Optional.empty());
        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class))).thenReturn(draft);
        when(weeklyPlanRecipeRepository.saveAndFlush(any(WeeklyPlanRecipe.class))).thenAnswer(inv -> {
            WeeklyPlanRecipe entity = inv.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 900L);
            return entity;
        });

        WeeklyRecipeResponse generated = weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(null, false));

        assertThat(generated.cached()).isFalse();
        assertThat(generated.mode()).isEqualTo(RecipeMode.MARMITAS_LOTE);
        assertThat(generated.modelName()).isEqualTo("gemini-3.8-flash");
        assertThat(generated.sections()).hasSize(1);
        assertThat(generated.sections().get(0).ingredients())
                .extracting(RecipeIngredientResponse::foodName)
                .containsExactly("Peito de frango", "Feijao carioca");
        assertThat(generated.notes()).anyMatch(n -> n.contains("nutricionista"));

        // Segunda chamada sem forceRegenerate retorna cache sem chamar Gemini
        WeeklyPlanRecipe cachedEntity = new WeeklyPlanRecipe(
                plan, RecipeMode.MARMITAS_LOTE, "gemini-3.8-flash",
                serializeCachedContent(draft));
        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.MARMITAS_LOTE))
                .thenReturn(Optional.of(cachedEntity));

        WeeklyRecipeResponse cached = weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(RecipeMode.MARMITAS_LOTE, false));

        assertThat(cached.cached()).isTrue();
        assertThat(cached.title()).isEqualTo("Marmitas Praticas de Frango e Feijao");
        verify(recipeGeneratorClient).generate(any(RecipeGenerationCommand.class));
    }

    @Test
    void shouldOverwriteExistingCacheWhenForceRegenerateIsTrue() {
        WeeklyPlanItem item = new WeeklyPlanItem(plan, chicken, 2, new BigDecimal("21.90"));
        when(weeklyPlanRepository.findByIdAndUserId(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of(item));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of());

        GeneratedRecipeDraft oldDraft = new GeneratedRecipeDraft(
                "Roteiro Antigo",
                "Resumo antigo.",
                "Conservar refrigerado.",
                List.of(new GeneratedSection(
                        "Bloco Unico",
                        "Domingo",
                        40,
                        List.of(new GeneratedIngredient(1L, "1 kg")),
                        List.of("Grelhar o frango."))),
                "gemini-3.8-flash");
        WeeklyPlanRecipe existingEntity = new WeeklyPlanRecipe(
                plan, RecipeMode.MARMITAS_LOTE, "gemini-3.8-flash", serializeCachedContent(oldDraft));
        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.MARMITAS_LOTE))
                .thenReturn(Optional.of(existingEntity));

        GeneratedRecipeDraft updatedDraft = new GeneratedRecipeDraft(
                "Roteiro Atualizado em Lote",
                "Novo resumo com preparo otimizado.",
                "Congelar por ate 30 dias.",
                List.of(new GeneratedSection(
                        "Preparo Principal",
                        "Domingo (50 min)",
                        50,
                        List.of(new GeneratedIngredient(1L, "2 kg em tiras")),
                        List.of("Temperar e assar em duas assadeiras."))),
                "gemini-3.8-flash");
        when(recipeGeneratorClient.generate(any(RecipeGenerationCommand.class))).thenReturn(updatedDraft);
        when(weeklyPlanRecipeRepository.saveAndFlush(existingEntity)).thenReturn(existingEntity);

        WeeklyRecipeResponse regenerated = weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(RecipeMode.MARMITAS_LOTE, true));

        assertThat(regenerated.cached()).isFalse();
        assertThat(regenerated.title()).isEqualTo("Roteiro Atualizado em Lote");
        assertThat(regenerated.summary()).isEqualTo("Novo resumo com preparo otimizado.");
        verify(weeklyPlanRecipeRepository).saveAndFlush(existingEntity);
    }

    @Test
    void shouldRejectEmptyPlanWithBusinessRuleException() {
        when(weeklyPlanRepository.findByIdAndUserId(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.MARMITAS_LOTE))
                .thenReturn(Optional.empty());
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of());
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of());

        assertThatThrownBy(() -> weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(RecipeMode.MARMITAS_LOTE, false)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nao possui alimentos");

        verify(recipeGeneratorClient, never()).generate(any());
    }

    @Test
    void shouldRejectHallucinatedIngredientOutsidePlanWithServiceUnavailableAndNotPersist() {
        WeeklyPlanItem item = new WeeklyPlanItem(plan, chicken, 1, new BigDecimal("21.90"));
        when(weeklyPlanRepository.findByIdAndUserId(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of(item));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of());
        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.CARDAPIO_7_DIAS))
                .thenReturn(Optional.empty());

        // foodId 999 nao faz parte do Plano Semanal!
        GeneratedRecipeDraft hallucinated = new GeneratedRecipeDraft(
                "Cardapio Invalido",
                "Inclui ingrediente fora da cesta.",
                "Conservar refrigerado.",
                List.of(new GeneratedSection(
                        "Segunda-feira",
                        "Almoco",
                        25,
                        List.of(new GeneratedIngredient(999L, "200g de salmao")),
                        List.of("Grelhar salmao."))),
                "gemini-3.8-flash");
        when(recipeGeneratorClient.generate(any())).thenReturn(hallucinated);

        assertThatThrownBy(() -> weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(RecipeMode.CARDAPIO_7_DIAS, false)))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("fora do plano");

        verify(weeklyPlanRecipeRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldPropagateServiceUnavailableOnProviderFailureAndNotFoundOnForeignPlan() {
        when(weeklyPlanRepository.findByIdAndUserId(999L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> weeklyRecipeService.getCached(jwtUserA, 999L, RecipeMode.MARMITAS_LOTE))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> weeklyRecipeService.generateOrGetCached(
                jwtUserA, 999L, new GenerateRecipeRequest(RecipeMode.MARMITAS_LOTE, false)))
                .isInstanceOf(ResourceNotFoundException.class);

        WeeklyPlanItem item = new WeeklyPlanItem(plan, chicken, 1, new BigDecimal("21.90"));
        when(weeklyPlanRepository.findByIdAndUserId(500L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of(item));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(500L)).thenReturn(List.of());
        when(weeklyPlanRecipeRepository.findByPlanIdAndMode(500L, RecipeMode.MARMITAS_LOTE))
                .thenReturn(Optional.empty());
        when(recipeGeneratorClient.generate(any()))
                .thenThrow(new ServiceUnavailableException("Chave GEMINI_API_KEY nao configurada."));

        assertThatThrownBy(() -> weeklyRecipeService.generateOrGetCached(
                jwtUserA, 500L, new GenerateRecipeRequest(RecipeMode.MARMITAS_LOTE, false)))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    private String serializeCachedContent(GeneratedRecipeDraft draft) {
        try {
            return new ObjectMapper().writeValueAsString(new CachedPayload(
                    draft.title(),
                    draft.summary(),
                    draft.storageTip(),
                    List.of(new RecipeSectionResponse(
                            draft.sections().get(0).title(),
                            draft.sections().get(0).scheduleLabel(),
                            draft.sections().get(0).prepMinutes(),
                            List.of(
                                    new RecipeIngredientResponse(1L, "Peito de frango", "2 kg em cubos"),
                                    new RecipeIngredientResponse(2L, "Feijao carioca", "500 g cozidos")),
                            draft.sections().get(0).steps()))));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record CachedPayload(
            String title,
            String summary,
            String storageTip,
            List<RecipeSectionResponse> sections
    ) {
    }

    private FoodItem food(Long id, String name, FoodCategory category, String unitLabel, int unitGrams, String price) {
        FoodItem item = new FoodItem(
                name, category, MarketSection.MERCEARIA,
                new BigDecimal("120"), new BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                unitLabel, unitGrams, new BigDecimal(price), "");
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
