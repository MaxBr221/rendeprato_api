package br.com.rendeprato.api.planner;

public enum GoalType {
    HIPERTROFIA(130),
    EMAGRECIMENTO(100),
    ECONOMIA_SAUDAVEL(80);

    private final int defaultDailyProteinGrams;

    GoalType(int defaultDailyProteinGrams) {
        this.defaultDailyProteinGrams = defaultDailyProteinGrams;
    }

    public int defaultDailyProteinGrams() {
        return defaultDailyProteinGrams;
    }
}
