package br.com.rendeprato.api.billing;

import java.time.OffsetDateTime;

/**
 * Estado atual da Assinatura e da Cota Mensal do Usuario autenticado.
 */
public record SubscriptionStatusResponse(
        PlanTier tier,
        PlanTier effectiveTier,
        SubscriptionStatus status,
        boolean inGracePeriod,
        OffsetDateTime currentPeriodEnd,
        OffsetDateTime gracePeriodEndsAt,
        String currentYearMonth,
        MonthlyUsageSummary usage
) {
    public record MonthlyUsageSummary(
            int recipesUsed,
            Integer recipesLimit,
            int flyerExtractionsUsed,
            Integer flyerExtractionsLimit,
            int savedPlansUsed,
            Integer savedPlansLimit
    ) {
    }
}
