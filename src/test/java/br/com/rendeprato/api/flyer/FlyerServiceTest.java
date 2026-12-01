package br.com.rendeprato.api.flyer;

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
import br.com.rendeprato.api.common.ServiceUnavailableException;
import br.com.rendeprato.api.flyer.ExtractedFlyerDraft.ExtractedFlyerLine;
import br.com.rendeprato.api.food.FoodCategory;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import br.com.rendeprato.api.food.MarketSection;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

class FlyerServiceTest {

    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x00};

    private FlyerExtractorClient flyerExtractorClient;
    private FoodRepository foodRepository;
    private UserProfileService userProfileService;
    private FlyerService flyerService;

    private Jwt jwtUser;
    private FoodItem chicken;
    private FoodItem rice;
    private FoodItem eggs;

    @BeforeEach
    void setUp() {
        flyerExtractorClient = mock(FlyerExtractorClient.class);
        foodRepository = mock(FoodRepository.class);
        userProfileService = mock(UserProfileService.class);

        flyerService = new FlyerService(
                new FlyerImageValidator(),
                new FlyerCatalogMatcher(),
                flyerExtractorClient,
                foodRepository,
                userProfileService);

        jwtUser = Jwt.withTokenValue("tok").header("alg", "HS256").subject("1").build();
        UserAccount user = new UserAccount("Carlos", "carlos@example.com", "hash", UserRole.USER);
        ReflectionTestUtils.setField(user, "id", 1L);
        when(userProfileService.requireActiveUser(jwtUser)).thenReturn(user);

        chicken = food(1L, "Peito de frango", FoodCategory.PROTEINA, "1 kg", "21.90");
        rice = food(2L, "Arroz integral", FoodCategory.CARBOIDRATO, "1 kg", "8.50");
        eggs = food(3L, "Ovo de galinha", FoodCategory.PROTEINA, "12 un.", "11.90");
    }

    @Test
    void shouldRejectInvalidEmptyOversizedAndSpoofedFilesBeforeCallingGemini() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "encarte.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> flyerService.extractOffers(jwtUser, emptyFile))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nao vazia");

        MockMultipartFile textFile = new MockMultipartFile(
                "file", "encarte.txt", "text/plain", "promocao".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> flyerService.extractOffers(jwtUser, textFile))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Formato de imagem");

        MockMultipartFile spoofedJpeg = new MockMultipartFile(
                "file", "fake.jpg", "image/jpeg", "NOT_A_JPEG".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> flyerService.extractOffers(jwtUser, spoofedJpeg))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nao corresponde");

        byte[] oversized = new byte[(int) FlyerImageValidator.MAX_FILE_SIZE_BYTES + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile hugeJpeg = new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversized);
        assertThatThrownBy(() -> flyerService.extractOffers(jwtUser, hugeJpeg))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("5 MB");

        verify(flyerExtractorClient, never()).extract(any());
    }

    @Test
    void shouldMatchCatalogDeterministicallyRejectHallucinatedIdsAndBuildPromotionalPrices() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(chicken, rice, eggs));

        ExtractedFlyerDraft draft = new ExtractedFlyerDraft(
                List.of(
                        new ExtractedFlyerLine("Peito de Frango Resfriado", new BigDecimal("16.90"), "kg", 1L),
                        new ExtractedFlyerLine("Arroz Integral Tipo 1", new BigDecimal("6.49"), "pct 1kg", 999L),
                        new ExtractedFlyerLine("Detergente Liquido Neutro", new BigDecimal("2.99"), "500ml", 3L)
                ),
                "gemini-3.8-flash");
        when(flyerExtractorClient.extract(any())).thenReturn(draft);

        MockMultipartFile pngFile = new MockMultipartFile("file", "encarte.png", "image/png", VALID_PNG);
        FlyerExtractionResponse response = flyerService.extractOffers(jwtUser, pngFile);

        assertThat(response.modelName()).isEqualTo("gemini-3.8-flash");
        assertThat(response.items()).hasSize(3);

        FlyerExtractedItemResponse frango = response.items().get(0);
        assertThat(frango.suggestedFoodId()).isEqualTo(1L);
        assertThat(frango.suggestedFoodName()).isEqualTo("Peito de frango");
        assertThat(frango.confidence()).isEqualTo(FlyerMatchConfidence.HIGH);

        FlyerExtractedItemResponse arroz = response.items().get(1);
        assertThat(arroz.suggestedFoodId()).isEqualTo(2L);
        assertThat(arroz.confidence()).isIn(FlyerMatchConfidence.HIGH, FlyerMatchConfidence.MEDIUM);

        FlyerExtractedItemResponse detergente = response.items().get(2);
        assertThat(detergente.suggestedFoodId()).isNull();
        assertThat(detergente.confidence()).isEqualTo(FlyerMatchConfidence.NONE);

        assertThat(response.suggestedCustomPricesBrl())
                .containsEntry(1L, new BigDecimal("16.90"))
                .containsEntry(2L, new BigDecimal("6.49"))
                .doesNotContainKey(3L);
        assertThat(response.suggestedPromotionalFoodIds()).containsExactly(1L, 2L);
    }

    @Test
    void shouldAcceptWebpAndImageJpgMergeDuplicateLowestPriceAndSupportLowConfidence() {
        FoodItem feijao = food(4L, "Feijao carioca selecionado", FoodCategory.LEGUMINOSA, "1 kg", "7.90");
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(chicken, rice, feijao));

        ExtractedFlyerDraft draft = new ExtractedFlyerDraft(
                List.of(
                        new ExtractedFlyerLine("Peito de Frango Oferta Especial Dia", new BigDecimal("18.50"), "1 kg", null),
                        new ExtractedFlyerLine("Peito de Frango Oferta Relampago", new BigDecimal("15.90"), "1 kg", 1L),
                        new ExtractedFlyerLine("Feijao Preto Extra", new BigDecimal("10.50"), "1 kg", null),
                        new ExtractedFlyerLine("", new BigDecimal("5.00"), "1 kg", null),
                        new ExtractedFlyerLine("Arroz branco", BigDecimal.ZERO, "1 kg", null)
                ),
                "gemini-3.8-flash");
        when(flyerExtractorClient.extract(any())).thenReturn(draft);

        byte[] validWebp = new byte[]{'R', 'I', 'F', 'F', 0x00, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};
        MockMultipartFile webpFile = new MockMultipartFile("file", "encarte.webp", "image/webp", validWebp);
        FlyerExtractionResponse webpResponse = flyerService.extractOffers(jwtUser, webpFile);

        assertThat(webpResponse.items()).hasSize(3);
        assertThat(webpResponse.suggestedCustomPricesBrl()).containsEntry(1L, new BigDecimal("15.90"));
        assertThat(webpResponse.items().get(2).confidence()).isEqualTo(FlyerMatchConfidence.LOW);

        MockMultipartFile jpgFile = new MockMultipartFile("file", "encarte.jpg", "image/jpg", VALID_JPEG);
        FlyerExtractionResponse jpgResponse = flyerService.extractOffers(jwtUser, jpgFile);
        assertThat(jpgResponse.items()).hasSize(3);
    }

    @Test
    void shouldPropagateServiceUnavailableWhenGeminiFails() {
        when(foodRepository.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(chicken));
        when(flyerExtractorClient.extract(any()))
                .thenThrow(new ServiceUnavailableException("GEMINI_API_KEY ausente."));

        MockMultipartFile jpegFile = new MockMultipartFile("file", "encarte.jpg", "image/jpeg", VALID_JPEG);
        assertThatThrownBy(() -> flyerService.extractOffers(jwtUser, jpegFile))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    private FoodItem food(Long id, String name, FoodCategory category, String unitLabel, String price) {
        FoodItem item = new FoodItem(
                name, category, MarketSection.MERCEARIA,
                new BigDecimal("120"), new BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                unitLabel, 1000, new BigDecimal(price), "");
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
