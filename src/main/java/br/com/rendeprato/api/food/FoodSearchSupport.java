package br.com.rendeprato.api.food;

import java.util.Locale;

final class FoodSearchSupport {

    private FoodSearchSupport() {
    }

    static String toContainsLikePattern(String query) {
        if (query == null || query.isBlank()) {
            return "%";
        }
        String escaped = query.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
