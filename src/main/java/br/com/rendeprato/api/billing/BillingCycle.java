package br.com.rendeprato.api.billing;

import java.math.BigDecimal;

/**
 * Ciclos comerciais do plano PRO B2C com preco autoritativo no servidor.
 */
public enum BillingCycle {
    MONTHLY(new BigDecimal("19.90"), 30, "MONTHLY"),
    ANNUAL(new BigDecimal("149.00"), 365, "YEARLY");

    private final BigDecimal amountBrl;
    private final int cycleDays;
    private final String gatewayCycle;

    BillingCycle(BigDecimal amountBrl, int cycleDays, String gatewayCycle) {
        this.amountBrl = amountBrl;
        this.cycleDays = cycleDays;
        this.gatewayCycle = gatewayCycle;
    }

    public BigDecimal amountBrl() {
        return amountBrl;
    }

    public int cycleDays() {
        return cycleDays;
    }

    public String gatewayCycle() {
        return gatewayCycle;
    }
}
