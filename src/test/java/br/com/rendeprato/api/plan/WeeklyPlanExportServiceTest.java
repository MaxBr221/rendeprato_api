package br.com.rendeprato.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.auth.UserRole;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.MarketSection;
import br.com.rendeprato.api.planner.GoalType;
import br.com.rendeprato.api.recipe.RecipeIngredientResponse;
import br.com.rendeprato.api.recipe.RecipeMode;
import br.com.rendeprato.api.recipe.RecipeSectionResponse;
import br.com.rendeprato.api.recipe.WeeklyRecipeResponse;
import br.com.rendeprato.api.recipe.WeeklyRecipeService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

class WeeklyPlanExportServiceTest {

    private WeeklyPlanRepository weeklyPlanRepository;
    private WeeklyPlanItemRepository weeklyPlanItemRepository;
    private WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private WeeklyPlanShareRepository weeklyPlanShareRepository;
    private UserProfileService userProfileService;
    private WeeklyRecipeService weeklyRecipeService;
    private WeeklyPlanShareAndExportService service;

    private Jwt jwtUserA;
    private UserAccount userA;
    private WeeklyPlan plan;

    @BeforeEach
    void setUp() {
        weeklyPlanRepository = mock(WeeklyPlanRepository.class);
        weeklyPlanItemRepository = mock(WeeklyPlanItemRepository.class);
        weeklyPlanPantryItemRepository = mock(WeeklyPlanPantryItemRepository.class);
        weeklyPlanShareRepository = mock(WeeklyPlanShareRepository.class);
        userProfileService = mock(UserProfileService.class);
        weeklyRecipeService = mock(WeeklyRecipeService.class);

        service = new WeeklyPlanShareAndExportService(
                weeklyPlanRepository,
                weeklyPlanItemRepository,
                weeklyPlanPantryItemRepository,
                weeklyPlanShareRepository,
                userProfileService,
                weeklyRecipeService,
                new WeeklyPlanPdfGenerator());

        jwtUserA = Jwt.withTokenValue("tok-a").header("alg", "HS256").subject("10").build();
        userA = new UserAccount("Marina", "marina@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(userA, "id", 10L);
        when(userProfileService.requireActiveUser(jwtUserA)).thenReturn(userA);

        plan = new WeeklyPlan(userA, "Semana Economica", GoalType.HIPERTROFIA,
                new BigDecimal("140.00"), 120, Set.of());
        ReflectionTestUtils.setField(plan, "id", 700L);
    }

    @Test
    void shouldFormatWhatsAppWithMarketSectionsRecipeAndEducationalNote() {
        FoodItem chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS, "1 kg", "21.90");
        FoodItem rice = food(2L, "Arroz integral", FoodCategory.CARBOIDRATO, MarketSection.MERCEARIA, "1 kg", "7.50");

        WeeklyPlanItem item1 = new WeeklyPlanItem(plan, chicken, 2, new BigDecimal("21.90"));
        WeeklyPlanItem item2 = new WeeklyPlanItem(plan, rice, 1, new BigDecimal("7.50"));

        when(weeklyPlanRepository.findByIdAndUserId(700L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(700L)).thenReturn(List.of(item1, item2));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(700L)).thenReturn(List.of());
        when(weeklyRecipeService.findLatestForPlan(700L)).thenReturn(Optional.of(new WeeklyRecipeResponse(
                700L,
                RecipeMode.MARMITAS_LOTE,
                "Marmitas de Frango com Arroz",
                "Preparo pratico.",
                "Congele por 30 dias.",
                "gemini-3.8-flash",
                true,
                List.of(new RecipeSectionResponse(
                        "Bloco Principal",
                        "Domingo",
                        50,
                        List.of(new RecipeIngredientResponse(1L, "Peito de frango", "2 kg")),
                        List.of("Grelhar o frango."))),
                List.of("Aviso"),
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC))));

        WhatsAppExportResponse exported = service.exportWhatsApp(jwtUserA, 700L);

        assertThat(exported.headline()).contains("g proteina/dia gastando R$ 51.30");
        assertThat(exported.text())
                .contains("[Acougue e Ovos]")
                .contains("[Mercearia]")
                .contains("Marmitas de Frango com Arroz")
                .contains("nao substitui acompanhamento de nutricionista");
        assertThat(exported.notes()).anyMatch(n -> n.contains("nutricionista"));
    }

    @Test
    void shouldGenerateValidPdfBytesAndReuseShareTokenIdempotently() {
        FoodItem chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, MarketSection.ACOUGUE_OVOS, "1 kg", "21.90");
        WeeklyPlanItem item1 = new WeeklyPlanItem(plan, chicken, 1, new BigDecimal("21.90"));

        when(weeklyPlanRepository.findByIdAndUserId(700L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(700L, 10L)).thenReturn(Optional.of(plan));
        when(weeklyPlanItemRepository.findAllWithFoodByPlanId(700L)).thenReturn(List.of(item1));
        when(weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(700L)).thenReturn(List.of());
        when(weeklyRecipeService.findLatestForPlan(700L)).thenReturn(Optional.empty());

        byte[] pdfBytes = service.exportPdf(jwtUserA, 700L);
        String pdfText = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        assertThat(pdfText).startsWith("%PDF-1.4").contains("%%EOF").contains("Peito de frango").contains("nutricionista");

        when(weeklyPlanShareRepository.findByPlanId(700L)).thenReturn(Optional.empty());
        when(weeklyPlanShareRepository.saveAndFlush(any(WeeklyPlanShare.class))).thenAnswer(inv -> {
            WeeklyPlanShare s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "createdAt", OffsetDateTime.now(ZoneOffset.UTC));
            return s;
        });

        ShareLinkResponse created = service.createOrGetShare(jwtUserA, 700L);
        assertThat(created.shareToken()).isNotBlank();
        assertThat(created.notes()).anyMatch(n -> n.contains("nutricionista"));

        when(weeklyPlanShareRepository.findByPlanId(700L)).thenReturn(
                Optional.of(new WeeklyPlanShare(plan, created.shareToken())));
        ShareLinkResponse reused = service.createOrGetShare(jwtUserA, 700L);
        assertThat(reused.shareToken()).isEqualTo(created.shareToken());

        // PDF com mais de 46 linhas (multi-pagina), quebra de linha (>86 chars) e escape de (), \
        List<String> longLines = new java.util.ArrayList<>();
        longLines.add("Linha com parenteses (100%) e barra \\ invertida e texto muito longo que precisa quebrar automaticamente em multiplas linhas no PDF.");
        for (int i = 0; i < 60; i++) {
            longLines.add("Item de teste numero " + i + " (Setor Mercearia)");
        }
        byte[] multiPagePdf = new WeeklyPlanPdfGenerator().generate(longLines);
        String multiPageText = new String(multiPagePdf, StandardCharsets.ISO_8859_1);
        assertThat(multiPageText)
                .startsWith("%PDF-1.4")
                .contains("/Count 2")
                .contains("\\(100%\\)")
                .contains("\\\\")
                .contains("%%EOF");

        when(weeklyPlanRepository.findByIdAndUserIdForUpdate(999L, 10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createOrGetShare(jwtUserA, 999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private FoodItem food(Long id, String name, FoodCategory category, MarketSection section, String unitLabel, String price) {
        FoodItem item = new FoodItem(
                name, category, section,
                new BigDecimal("120"), new BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                unitLabel, 1000, new BigDecimal(price), "");
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
