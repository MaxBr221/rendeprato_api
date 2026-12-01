package br.com.rendeprato.api.flyer;

import br.com.rendeprato.api.food.FoodItem;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Realiza matching deterministico entre produtos extraidos do encarte e o catalogo ativo de Alimento Compravel.
 */
@Component
public class FlyerCatalogMatcher {

    private static final Set<String> STOPWORDS = Set.of(
            "de", "da", "do", "das", "dos", "em", "com", "sem", "para", "por",
            "tipo", "pct", "pacote", "cx", "caixa", "un", "unidade", "kg", "g", "ml", "l"
    );

    public MatchResult match(
            String extractedProduct,
            Long aiSuggestedFoodId,
            Map<Long, FoodItem> activeFoodsById
    ) {
        if (extractedProduct == null || extractedProduct.isBlank() || activeFoodsById.isEmpty()) {
            return MatchResult.none();
        }

        String normalizedExtracted = normalize(extractedProduct);
        Set<String> extractedTokens = tokenize(normalizedExtracted);
        if (extractedTokens.isEmpty()) {
            return MatchResult.none();
        }

        if (aiSuggestedFoodId != null && activeFoodsById.containsKey(aiSuggestedFoodId)) {
            FoodItem aiFood = activeFoodsById.get(aiSuggestedFoodId);
            double aiScore = computeSimilarity(normalizedExtracted, extractedTokens, aiFood.getName());
            if (aiScore >= 0.55) {
                return new MatchResult(aiFood, FlyerMatchConfidence.HIGH);
            }
            if (aiScore >= 0.25) {
                return new MatchResult(aiFood, FlyerMatchConfidence.MEDIUM);
            }
        }

        FoodItem bestFood = null;
        double bestScore = 0.0;
        for (FoodItem candidate : activeFoodsById.values()) {
            double score = computeSimilarity(normalizedExtracted, extractedTokens, candidate.getName());
            if (score > bestScore) {
                bestScore = score;
                bestFood = candidate;
            }
        }

        if (bestFood == null || bestScore < 0.25) {
            return MatchResult.none();
        }
        if (bestScore >= 0.70) {
            return new MatchResult(bestFood, FlyerMatchConfidence.HIGH);
        }
        if (bestScore >= 0.40) {
            return new MatchResult(bestFood, FlyerMatchConfidence.MEDIUM);
        }
        return new MatchResult(bestFood, FlyerMatchConfidence.LOW);
    }

    private double computeSimilarity(String normalizedExtracted, Set<String> extractedTokens, String catalogName) {
        String normalizedCatalog = normalize(catalogName);
        if (normalizedExtracted.equals(normalizedCatalog)) {
            return 1.0;
        }
        Set<String> catalogTokens = tokenize(normalizedCatalog);
        if (catalogTokens.isEmpty()) {
            return 0.0;
        }

        if (normalizedExtracted.contains(normalizedCatalog) || normalizedCatalog.contains(normalizedExtracted)) {
            return 0.85;
        }

        long intersection = extractedTokens.stream()
                .filter(catalogTokens::contains)
                .count();
        if (intersection == 0) {
            return 0.0;
        }

        long union = extractedTokens.size() + catalogTokens.size() - intersection;
        double jaccard = (double) intersection / union;
        double catalogCoverage = (double) intersection / catalogTokens.size();
        return Math.max(jaccard, catalogCoverage * 0.85);
    }

    private String normalize(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private Set<String> tokenize(String normalized) {
        return Arrays.stream(normalized.split(" "))
                .filter(token -> token.length() >= 2 && !STOPWORDS.contains(token))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public record MatchResult(FoodItem food, FlyerMatchConfidence confidence) {
        public static MatchResult none() {
            return new MatchResult(null, FlyerMatchConfidence.NONE);
        }
    }
}
