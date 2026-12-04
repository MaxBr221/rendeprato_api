package br.com.rendeprato.api.billing;

/**
 * Recursos contabilizados na Cota Mensal do plano FREE.
 */
public enum BillingResource {
    RECIPE_GENERATION("geracao de roteiro culinario"),
    FLYER_EXTRACTION("leitura de encarte promocional"),
    SAVED_PLAN("gravacao de plano semanal");

    private final String label;

    BillingResource(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
