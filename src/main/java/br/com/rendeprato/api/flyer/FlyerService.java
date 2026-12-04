package br.com.rendeprato.api.flyer;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.billing.BillingResource;
import br.com.rendeprato.api.billing.BillingService;
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import br.com.rendeprato.api.flyer.FlyerCatalogMatcher.MatchResult;
import br.com.rendeprato.api.flyer.FlyerExtractionCommand.CatalogHint;
import br.com.rendeprato.api.flyer.FlyerImageValidator.ValidatedFlyerImage;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orquestra validacao de imagem de encarte, extracao multimodal e vinculo deterministico com o catalogo.
 */
@Service
public class FlyerService {

    private static final String REVIEW_NOTE =
            "Revise os vinculos sugeridos e os precos antes de aplicar em customPricesBrl e promotionalFoodIds na simulacao semanal.";

    private final FlyerImageValidator imageValidator;
    private final FlyerCatalogMatcher catalogMatcher;
    private final FlyerExtractorClient flyerExtractorClient;
    private final FoodRepository foodRepository;
    private final UserProfileService userProfileService;
    private final BillingService billingService;

    public FlyerService(
            FlyerImageValidator imageValidator,
            FlyerCatalogMatcher catalogMatcher,
            FlyerExtractorClient flyerExtractorClient,
            FoodRepository foodRepository,
            UserProfileService userProfileService
    ) {
        this(imageValidator, catalogMatcher, flyerExtractorClient, foodRepository, userProfileService, null);
    }

    @Autowired
    public FlyerService(
            FlyerImageValidator imageValidator,
            FlyerCatalogMatcher catalogMatcher,
            FlyerExtractorClient flyerExtractorClient,
            FoodRepository foodRepository,
            UserProfileService userProfileService,
            BillingService billingService
    ) {
        this.imageValidator = imageValidator;
        this.catalogMatcher = catalogMatcher;
        this.flyerExtractorClient = flyerExtractorClient;
        this.foodRepository = foodRepository;
        this.userProfileService = userProfileService;
        this.billingService = billingService;
    }

    public FlyerExtractionResponse extractOffers(Jwt jwt, MultipartFile file) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        ValidatedFlyerImage validatedImage = imageValidator.validate(file);

        if (billingService != null) {
            billingService.assertQuotaAvailable(user.getId(), BillingResource.FLYER_EXTRACTION);
        }

        List<FoodItem> activeFoods = foodRepository.findByActiveTrueOrderByNameAsc();
        List<CatalogHint> hints = activeFoods.stream()
                .map(f -> new CatalogHint(f.getId(), f.getName(), f.getUnitLabel()))
                .toList();

        FlyerExtractionCommand command = new FlyerExtractionCommand(
                validatedImage.bytes(),
                validatedImage.mimeType(),
                hints);

        // Chamada externa multimodal ocorre fora de transacao de banco.
        ExtractedFlyerDraft draft = flyerExtractorClient.extract(command);
        if (draft == null || draft.items() == null) {
            throw new ServiceUnavailableException("Resposta do provedor de IA invalida para o encarte.");
        }

        FlyerExtractionResponse response = buildExtractionResponse(draft, activeFoods);

        if (billingService != null) {
            billingService.consumeQuota(user.getId(), BillingResource.FLYER_EXTRACTION);
        }

        return response;
    }

    private FlyerExtractionResponse buildExtractionResponse(
            ExtractedFlyerDraft draft,
            List<FoodItem> activeFoods
    ) {
        Map<Long, FoodItem> activeFoodsById = activeFoods.stream()
                .collect(Collectors.toMap(
                        FoodItem::getId,
                        Function.identity(),
                        (a, b) -> a,
                        LinkedHashMap::new));

        List<FlyerExtractedItemResponse> items = new ArrayList<>();
        Map<Long, BigDecimal> suggestedCustomPricesBrl = new LinkedHashMap<>();
        Set<Long> suggestedPromotionalFoodIds = new LinkedHashSet<>();

        for (ExtractedFlyerLine line : draft.items()) {
            if (line == null || line.productName() == null || line.productName().isBlank()
                    || line.priceBrl() == null || line.priceBrl().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal normalizedPrice = line.priceBrl().setScale(2, RoundingMode.HALF_UP);
            String unit = (line.unitLabel() == null || line.unitLabel().isBlank())
                    ? "unidade"
                    : line.unitLabel().trim();

            MatchResult match = catalogMatcher.match(
                    line.productName(), line.suggestedFoodId(), activeFoodsById);

            Long foodId = match.food() != null ? match.food().getId() : null;
            String foodName = match.food() != null ? match.food().getName() : null;
            String catalogUnit = match.food() != null ? match.food().getUnitLabel() : null;

            items.add(new FlyerExtractedItemResponse(
                    line.productName().trim(),
                    normalizedPrice,
                    unit,
                    foodId,
                    foodName,
                    catalogUnit,
                    match.confidence()));

            if (foodId != null) {
                suggestedCustomPricesBrl.merge(foodId, normalizedPrice, BigDecimal::min);
                suggestedPromotionalFoodIds.add(foodId);
            }
        }

        String modelName = (draft.modelName() == null || draft.modelName().isBlank())
                ? "gemini"
                : draft.modelName().trim();

        return new FlyerExtractionResponse(
                modelName,
                List.copyOf(items),
                Map.copyOf(suggestedCustomPricesBrl),
                List.copyOf(suggestedPromotionalFoodIds),
                List.of(REVIEW_NOTE));
    }
}
