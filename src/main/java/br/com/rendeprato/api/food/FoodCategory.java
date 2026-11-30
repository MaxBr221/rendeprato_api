package br.com.rendeprato.api.food;

public enum FoodCategory {
    PROTEINA,
    LEGUMINOSA,
    CARBOIDRATO,
    VEGETAL,
    FRUTA,
    GORDURA_BOA;

    public boolean isProteinFocused() {
        return this == PROTEINA || this == LEGUMINOSA || this == GORDURA_BOA;
    }
}
