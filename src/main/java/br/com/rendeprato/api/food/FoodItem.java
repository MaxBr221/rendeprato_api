package br.com.rendeprato.api.food;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Alimento catalogado com valores nutricionais por 100g e preco de referencia por unidade de compra.
 */
@Entity
@Table(name = "foods")
public class FoodItem {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FoodCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "market_section", nullable = false, length = 40)
    private MarketSection marketSection;

    @Column(name = "kcal_per_100g", nullable = false, precision = 8, scale = 2)
    private BigDecimal kcalPer100g;

    @Column(name = "protein_per_100g", nullable = false, precision = 8, scale = 2)
    private BigDecimal proteinPer100g;

    @Column(name = "carbs_per_100g", nullable = false, precision = 8, scale = 2)
    private BigDecimal carbsPer100g;

    @Column(name = "fat_per_100g", nullable = false, precision = 8, scale = 2)
    private BigDecimal fatPer100g;

    @Column(name = "fiber_per_100g", nullable = false, precision = 8, scale = 2)
    private BigDecimal fiberPer100g;

    @Column(name = "unit_label", nullable = false, length = 40)
    private String unitLabel;

    @Column(name = "unit_grams", nullable = false)
    private Integer unitGrams;

    @Column(name = "default_price_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal defaultPriceBrl;

    @Column(name = "restriction_tags", nullable = false, length = 255)
    private String restrictionTags = "";

    @Column(name = "taco_code")
    private Integer tacoCode;

    @Column(nullable = false)
    private boolean active = true;

    protected FoodItem() {
    }

    public FoodItem(
            String name,
            FoodCategory category,
            MarketSection marketSection,
            BigDecimal kcalPer100g,
            BigDecimal proteinPer100g,
            BigDecimal carbsPer100g,
            BigDecimal fatPer100g,
            BigDecimal fiberPer100g,
            String unitLabel,
            Integer unitGrams,
            BigDecimal defaultPriceBrl,
            String restrictionTags) {
        this.name = name;
        this.category = category;
        this.marketSection = marketSection;
        this.kcalPer100g = kcalPer100g;
        this.proteinPer100g = proteinPer100g;
        this.carbsPer100g = carbsPer100g;
        this.fatPer100g = fatPer100g;
        this.fiberPer100g = fiberPer100g;
        this.unitLabel = unitLabel;
        this.unitGrams = unitGrams;
        this.defaultPriceBrl = defaultPriceBrl;
        this.restrictionTags = restrictionTags == null ? "" : restrictionTags;
    }

    public BigDecimal proteinInUnit() {
        return proteinPer100g
                .multiply(BigDecimal.valueOf(unitGrams))
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal kcalInUnit() {
        return kcalPer100g
                .multiply(BigDecimal.valueOf(unitGrams))
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal proteinPerReal() {
        if (defaultPriceBrl == null || defaultPriceBrl.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return proteinInUnit().divide(defaultPriceBrl, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal kcalPerReal() {
        if (defaultPriceBrl == null || defaultPriceBrl.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return kcalInUnit().divide(defaultPriceBrl, 2, RoundingMode.HALF_UP);
    }

    public static Set<String> normalizeTags(Collection<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return Set.of();
        }
        return rawTags.stream()
                .flatMap(FoodItem::parseTagStream)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static List<FoodItem> excludeRestricted(List<FoodItem> items, Collection<String> excludedTags) {
        Set<String> normalizedExclusions = normalizeTags(excludedTags);
        if (normalizedExclusions.isEmpty()) {
            return items;
        }
        return items.stream()
                .filter(item -> !item.matchesAnyExclusion(normalizedExclusions))
                .toList();
    }

    public boolean matchesAnyExclusion(Set<String> excludedTags) {
        if (excludedTags == null || excludedTags.isEmpty()) {
            return false;
        }
        return parseTagStream(restrictionTags).anyMatch(excludedTags::contains);
    }

    private static Stream<String> parseTagStream(String raw) {
        if (raw == null || raw.isBlank()) {
            return Stream.empty();
        }
        return Arrays.stream(raw.split(","))
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                .filter(tag -> !tag.isEmpty());
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public FoodCategory getCategory() {
        return category;
    }

    public MarketSection getMarketSection() {
        return marketSection;
    }

    public BigDecimal getKcalPer100g() {
        return kcalPer100g;
    }

    public BigDecimal getProteinPer100g() {
        return proteinPer100g;
    }

    public BigDecimal getCarbsPer100g() {
        return carbsPer100g;
    }

    public BigDecimal getFatPer100g() {
        return fatPer100g;
    }

    public BigDecimal getFiberPer100g() {
        return fiberPer100g;
    }

    public String getUnitLabel() {
        return unitLabel;
    }

    public Integer getUnitGrams() {
        return unitGrams;
    }

    public BigDecimal getDefaultPriceBrl() {
        return defaultPriceBrl;
    }

    public String getRestrictionTags() {
        return restrictionTags;
    }

    public Integer getTacoCode() {
        return tacoCode;
    }

    public boolean isActive() {
        return active;
    }
}
