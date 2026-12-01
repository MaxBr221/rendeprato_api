package br.com.rendeprato.api.plan;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import br.com.rendeprato.api.plan.WeeklyPlanService.PlanNutritionSnapshot;
import br.com.rendeprato.api.planner.PantryItemUsedResponse;
import br.com.rendeprato.api.recipe.RecipeIngredientResponse;
import br.com.rendeprato.api.recipe.RecipeSectionResponse;
import br.com.rendeprato.api.recipe.WeeklyRecipeResponse;
import br.com.rendeprato.api.recipe.WeeklyRecipeService;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerencia links publicos compartilhaveis (sem PII) e exportacao WhatsApp/PDF do Plano Semanal.
 */
@Service
public class WeeklyPlanShareAndExportService {

    private static final String EDUCATIONAL_NOTE =
            "Planejamento economico e educativo baseado em valores nutricionais de referencia (nao substitui acompanhamento de nutricionista).";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final WeeklyPlanRepository weeklyPlanRepository;
    private final WeeklyPlanItemRepository weeklyPlanItemRepository;
    private final WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository;
    private final WeeklyPlanShareRepository weeklyPlanShareRepository;
    private final UserProfileService userProfileService;
    private final WeeklyRecipeService weeklyRecipeService;
    private final WeeklyPlanPdfGenerator pdfGenerator;

    public WeeklyPlanShareAndExportService(
            WeeklyPlanRepository weeklyPlanRepository,
            WeeklyPlanItemRepository weeklyPlanItemRepository,
            WeeklyPlanPantryItemRepository weeklyPlanPantryItemRepository,
            WeeklyPlanShareRepository weeklyPlanShareRepository,
            UserProfileService userProfileService,
            WeeklyRecipeService weeklyRecipeService,
            WeeklyPlanPdfGenerator pdfGenerator
    ) {
        this.weeklyPlanRepository = weeklyPlanRepository;
        this.weeklyPlanItemRepository = weeklyPlanItemRepository;
        this.weeklyPlanPantryItemRepository = weeklyPlanPantryItemRepository;
        this.weeklyPlanShareRepository = weeklyPlanShareRepository;
        this.userProfileService = userProfileService;
        this.weeklyRecipeService = weeklyRecipeService;
        this.pdfGenerator = pdfGenerator;
    }

    @Transactional
    public ShareLinkResponse createOrGetShare(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserIdForUpdate(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        WeeklyPlanShare share = weeklyPlanShareRepository.findByPlanId(plan.getId())
                .orElseGet(() -> weeklyPlanShareRepository.saveAndFlush(
                        new WeeklyPlanShare(plan, generateShareToken())));

        PlanSnapshot snapshot = loadPlanSnapshot(plan);
        return new ShareLinkResponse(
                share.getShareToken(),
                buildHeadline(snapshot),
                List.of(EDUCATIONAL_NOTE),
                share.getCreatedAt());
    }

    @Transactional
    public void revokeShare(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserIdForUpdate(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));
        weeklyPlanShareRepository.deleteByPlanId(plan.getId());
    }

    @Transactional(readOnly = true)
    public SharedPlanResponse getSharedPlan(String shareToken) {
        WeeklyPlanShare share = weeklyPlanShareRepository.findByShareToken(shareToken)
                .orElseThrow(() -> new ResourceNotFoundException("Resumo compartilhado nao encontrado."));
        WeeklyPlan plan = share.getPlan();
        PlanSnapshot snapshot = loadPlanSnapshot(plan);

        return new SharedPlanResponse(
                plan.getTitle(),
                plan.getGoal(),
                buildHeadline(snapshot),
                snapshot.estimatedTotalBrl(),
                snapshot.estimatedDailyProteinGrams(),
                snapshot.estimatedDailyCalories(),
                snapshot.items(),
                snapshot.pantryItemsUsed(),
                snapshot.recipe().orElse(null),
                List.of(EDUCATIONAL_NOTE));
    }

    @Transactional(readOnly = true)
    public WhatsAppExportResponse exportWhatsApp(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        PlanSnapshot snapshot = loadPlanSnapshot(plan);
        String headline = buildHeadline(snapshot);
        String text = formatWhatsAppText(plan, snapshot, headline);
        return new WhatsAppExportResponse(headline, text, List.of(EDUCATIONAL_NOTE));
    }

    @Transactional(readOnly = true)
    public byte[] exportPdf(Jwt jwt, Long planId) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        WeeklyPlan plan = weeklyPlanRepository.findByIdAndUserId(planId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Plano semanal nao encontrado: " + planId));

        PlanSnapshot snapshot = loadPlanSnapshot(plan);
        List<String> lines = buildPdfLines(plan, snapshot, buildHeadline(snapshot));
        return pdfGenerator.generate(lines);
    }

    private PlanSnapshot loadPlanSnapshot(WeeklyPlan plan) {
        List<WeeklyPlanItem> planItems = weeklyPlanItemRepository.findAllWithFoodByPlanId(plan.getId());
        List<WeeklyPlanPantryItem> pantryItems = weeklyPlanPantryItemRepository.findAllWithFoodByPlanId(plan.getId());
        PlanNutritionSnapshot aggregated = WeeklyPlanService.aggregatePlanItems(planItems, pantryItems);
        Optional<WeeklyRecipeResponse> recipe = weeklyRecipeService.findLatestForPlan(plan.getId());

        return new PlanSnapshot(
                aggregated.estimatedTotalBrl(),
                aggregated.dailyProtein(),
                aggregated.dailyCalories(),
                aggregated.items(),
                aggregated.pantryItemsUsed(),
                recipe);
    }

    private String buildHeadline(PlanSnapshot snapshot) {
        return "Minha semana com " + snapshot.estimatedDailyProteinGrams().toPlainString()
                + "g proteina/dia gastando R$ " + snapshot.estimatedTotalBrl().toPlainString();
    }

    private String formatWhatsAppText(WeeklyPlan plan, PlanSnapshot snapshot, String headline) {
        StringBuilder sb = new StringBuilder();
        sb.append("*RendePrato — ").append(plan.getTitle()).append("*\n");
        sb.append(headline).append(" (~").append(snapshot.estimatedDailyCalories().toPlainString()).append(" kcal/dia)\n\n");

        sb.append("*Lista de Compras por Setor*\n");
        Map<String, List<WeeklyPlanItemResponse>> bySection = groupBySection(snapshot.items());
        for (Map.Entry<String, List<WeeklyPlanItemResponse>> entry : bySection.entrySet()) {
            sb.append("\n[").append(entry.getKey()).append("]\n");
            for (WeeklyPlanItemResponse item : entry.getValue()) {
                sb.append("- ").append(item.quantity()).append("x ").append(item.name())
                        .append(" (").append(item.unitLabel()).append(") - R$ ")
                        .append(item.totalPriceBrl().toPlainString()).append("\n");
            }
        }

        if (!snapshot.pantryItemsUsed().isEmpty()) {
            sb.append("\n*Ja na Despensa (custo R$ 0,00)*\n");
            for (PantryItemUsedResponse p : snapshot.pantryItemsUsed()) {
                sb.append("- ").append(p.name()).append(": ").append(p.availableGrams()).append("g\n");
            }
        }

        snapshot.recipe().ifPresent(recipe -> {
            sb.append("\n*Roteiro Culinario: ").append(recipe.title()).append("*\n");
            for (RecipeSectionResponse section : recipe.sections()) {
                sb.append("- ").append(section.title()).append(" (").append(section.scheduleLabel()).append(")\n");
            }
        });

        sb.append("\n_").append(EDUCATIONAL_NOTE).append("_");
        return sb.toString();
    }

    private List<String> buildPdfLines(WeeklyPlan plan, PlanSnapshot snapshot, String headline) {
        List<String> lines = new ArrayList<>();
        lines.add("RendePrato - Plano Semanal: " + plan.getTitle());
        lines.add(headline + " | ~" + snapshot.estimatedDailyCalories().toPlainString() + " kcal/dia");
        lines.add("Objetivo: " + plan.getGoal().name());
        lines.add("");
        lines.add("LISTA DE COMPRAS POR SETOR DE MERCADO");
        Map<String, List<WeeklyPlanItemResponse>> bySection = groupBySection(snapshot.items());
        for (Map.Entry<String, List<WeeklyPlanItemResponse>> entry : bySection.entrySet()) {
            lines.add("[" + entry.getKey() + "]");
            for (WeeklyPlanItemResponse item : entry.getValue()) {
                lines.add("  - " + item.quantity() + "x " + item.name()
                        + " (" + item.unitLabel() + ") - R$ " + item.totalPriceBrl().toPlainString());
            }
        }

        if (!snapshot.pantryItemsUsed().isEmpty()) {
            lines.add("");
            lines.add("ITENS DA DESPENSA");
            for (PantryItemUsedResponse p : snapshot.pantryItemsUsed()) {
                lines.add("  - " + p.name() + ": " + p.availableGrams() + "g");
            }
        }

        snapshot.recipe().ifPresent(recipe -> {
            lines.add("");
            lines.add("ROTEIRO CULINARIO: " + recipe.title());
            lines.add(recipe.summary());
            for (RecipeSectionResponse section : recipe.sections()) {
                lines.add("* " + section.title() + " (" + section.scheduleLabel() + ", " + section.prepMinutes() + " min)");
                for (RecipeIngredientResponse ing : section.ingredients()) {
                    lines.add("   - " + ing.foodName() + ": " + ing.portionNote());
                }
                for (String step : section.steps()) {
                    lines.add("   > " + step);
                }
            }
            lines.add("Conservacao: " + recipe.storageTip());
        });

        lines.add("");
        lines.add("Aviso educativo: " + EDUCATIONAL_NOTE);
        return lines;
    }

    private Map<String, List<WeeklyPlanItemResponse>> groupBySection(List<WeeklyPlanItemResponse> items) {
        Map<String, List<WeeklyPlanItemResponse>> grouped = new LinkedHashMap<>();
        for (WeeklyPlanItemResponse item : items) {
            grouped.computeIfAbsent(item.marketSection(), ignored -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    private String generateShareToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record PlanSnapshot(
            BigDecimal estimatedTotalBrl,
            BigDecimal estimatedDailyProteinGrams,
            BigDecimal estimatedDailyCalories,
            List<WeeklyPlanItemResponse> items,
            List<PantryItemUsedResponse> pantryItemsUsed,
            Optional<WeeklyRecipeResponse> recipe
    ) {
    }
}
