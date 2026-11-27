package br.com.rendeprato.api.food;

public enum MarketSection {
    ACOUGUE_OVOS("Acougue e Ovos"),
    HORTIFRUTI("Hortifruti"),
    MERCEARIA("Mercearia"),
    LATICINIOS("Laticinios");

    private final String displayName;

    MarketSection(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
